package com.jianzhang.purchase;

import static com.jianzhang.purchase.SpecChecks.Result.MISMATCH;
import static com.jianzhang.purchase.SpecChecks.Result.PASS;
import static com.jianzhang.purchase.SpecChecks.Result.REVIEW;

import com.jianzhang.purchase.PurchaseService.Conflict;
import com.jianzhang.purchase.PurchaseService.Missing;
import com.jianzhang.purchase.Purchases.Header;
import com.jianzhang.purchase.Purchases.Scope;
import com.jianzhang.purchase.SpecChecks.Alias;
import com.jianzhang.purchase.SpecChecks.CheckedItem;
import com.jianzhang.purchase.SpecChecks.Context;
import com.jianzhang.purchase.SpecChecks.Entry;
import com.jianzhang.purchase.SpecChecks.Field;
import com.jianzhang.purchase.SpecChecks.History;
import com.jianzhang.purchase.SpecChecks.Input;
import com.jianzhang.purchase.SpecChecks.Sale;
import com.jianzhang.purchase.SpecChecks.Snapshot;
import com.jianzhang.purchase.SpecChecks.Source;
import com.jianzhang.purchase.SpecChecks.Verification;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Service
class SpecCheckService {
  private final PurchaseMapper purchases;
  private final SpecCheckMapper checks;
  private final JsonMapper json;

  SpecCheckService(PurchaseMapper purchases, SpecCheckMapper checks, JsonMapper json) {
    this.purchases = purchases;
    this.checks = checks;
    this.json = json;
  }

  private Sale sale(Header header, long line) {
    if (header == null || header.salesOrderId() == null) {
      throw new Missing();
    }
    Sale sale = checks.sale(header.salesOrderId(), line);
    if (sale == null) {
      throw new Missing();
    }
    return sale;
  }

  private List<Source> sources(Header header, Sale sale) {
    return header.platformId() == null || sale.skuId() == null
        ? List.of()
        : checks.sources(sale.skuId(), header.platformId());
  }

  private History history(Entry row) {
    return new History(
        row.id(),
        row.purchaseVersion(),
        row.orderVersion(),
        row.actor(),
        row.checkedAt(),
        json.readValue(row.snapshot(), Snapshot.class));
  }

  @Transactional(isolation = Isolation.REPEATABLE_READ)
  public Context context(Scope scope, long id, long line) {
    Header header = purchases.find(scope, id);
    Sale sale = sale(header, line);
    return new Context(
        sources(header, sale),
        checks.history(id, header.salesOrderId(), line).stream().map(this::history).toList());
  }

  @Transactional
  public History check(Scope scope, long id, long line, Input input) {
    Header header = purchases.lock(scope, id);
    if (header == null
        || header.salesOrderId() == null
        || purchases.target(scope, header.storeId(), header.salesOrderId()) == null) {
      throw new Missing();
    }
    Sale sale = sale(header, line);
    if (input.orderVersion() != sale.orderVersion()
        || input.purchaseVersion() != header.version()) {
      throw new Conflict("销售或采购已变化，请刷新后重新核对");
    }
    var requirements = requirements(sale);
    for (String key : input.tolerances().keySet()) {
      if (!scope.admin() || !requirements.containsKey(key) || SpecComparison.unit(key).isEmpty()) {
        throw new Conflict("仅管理员可以为必核计量属性设置容差");
      }
    }
    var options = sources(header, sale);
    var verified = new HashMap<Long, Verification>();
    for (var item : input.items()) {
      if (verified.put(item.itemId(), item) != null) {
        throw new Conflict("实购行重复");
      }
    }
    var rows = new ArrayList<CheckedItem>();
    for (var item : purchases.items(id)) {
      if (!Long.valueOf(line).equals(item.salesItemId())) {
        continue;
      }
      var selection = verified.remove(item.id());
      if (selection == null) {
        throw new Conflict("请逐一核实对应的实购行");
      }
      rows.add(compare(item, selection, options, requirements, sale, input));
    }
    if (!verified.isEmpty()) {
      throw new Conflict("包含非当前销售行的采购明细");
    }
    var snapshot = summarize(sale, requirements, rows, input);
    checks.append(
        header, sale, snapshot.result(), json.writeValueAsString(snapshot), scope.actor());
    return history(checks.history(id, header.salesOrderId(), line).getFirst());
  }

  private Map<String, String> requirements(Sale sale) {
    var attributes = json.readValue(sale.attributes(), new TypeReference<Map<String, String>>() {});
    var required = json.readValue(sale.requiredAttributes(), new TypeReference<List<String>>() {});
    var values = new LinkedHashMap<String, String>();
    required.forEach(key -> values.put(key, attributes.get(key)));
    return values;
  }

  private CheckedItem compare(
      Purchases.Line item,
      Verification selection,
      List<Source> options,
      Map<String, String> requirements,
      Sale sale,
      Input input) {
    Source source = null;
    List<Alias> aliases = List.of();
    if (selection.sourceId() != null) {
      source =
          options.stream()
              .filter(
                  s ->
                      selection.sourceId() == s.id()
                          && Integer.valueOf(s.version()).equals(selection.sourceVersion()))
              .findFirst()
              .orElseThrow(() -> new Conflict("采购来源已变化或不属于当前平台和 SKU，请重新选择"));
      aliases = json.readValue(source.aliases(), new TypeReference<List<Alias>>() {});
    }
    var fields =
        SpecComparison.compare(
            requirements,
            item.actualSpec(),
            source,
            aliases,
            sale.salePieces(),
            selection.packPieces(),
            input.tolerances());
    return new CheckedItem(
        item.id(),
        item.name(),
        item.actualSpec(),
        item.quantity(),
        selection.packPieces(),
        selection.verified(),
        source,
        fields);
  }

  private Snapshot summarize(
      Sale sale, Map<String, String> requirements, List<CheckedItem> rows, Input input) {
    BigInteger expected = BigInteger.valueOf((long) sale.quantity() * sale.salePieces());
    BigInteger actual = BigInteger.ZERO;
    var result = PASS;
    for (CheckedItem row : rows) {
      actual = actual.add(BigInteger.valueOf((long) row.packs() * row.packPieces()));
      if (!row.verified()) {
        result = SpecComparison.combine(result, REVIEW);
      }
      for (Field field : row.fields()) {
        result = SpecComparison.combine(result, field.result());
      }
    }
    var quantity =
        new Field(
            "实际件数",
            expected + " 件",
            actual + " 件",
            expected.equals(actual) ? PASS : MISMATCH,
            rows.isEmpty() ? "未关联实购行" : "同一销售行合计");
    return new Snapshot(
        sale.name(),
        requirements,
        sale.quantity(),
        sale.salePieces(),
        input.tolerances(),
        rows,
        quantity,
        SpecComparison.combine(result, quantity.result()));
  }
}
