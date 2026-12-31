package com.jianzhang.sales;

import com.jianzhang.api.PageQuery;
import com.jianzhang.api.PageResult;
import com.jianzhang.auth.Profile;
import com.jianzhang.sales.OrderRecords.Detail;
import com.jianzhang.sales.OrderRecords.Edit;
import com.jianzhang.sales.OrderRecords.Filter;
import com.jianzhang.sales.OrderRecords.Header;
import com.jianzhang.sales.OrderRecords.ItemRow;
import com.jianzhang.sales.OrderRecords.Revision;
import com.jianzhang.sales.Sales.Exchange;
import com.jianzhang.sales.Sales.Input;
import com.jianzhang.sales.Sales.Line;
import com.jianzhang.sales.Sales.Mode;
import com.jianzhang.sales.Sales.Snapshot;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Service
class OrderRecordService {
  static class Missing extends RuntimeException {}

  static class Stale extends RuntimeException {}

  private final OrderRecordMapper records;
  private final SalesMapper mapper;
  private final SalesService sales;
  private final JsonMapper json;

  OrderRecordService(
      OrderRecordMapper records, SalesMapper mapper, SalesService sales, JsonMapper json) {
    this.records = records;
    this.mapper = mapper;
    this.sales = sales;
    this.json = json;
  }

  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public PageResult<Header> list(Filter filter, PageQuery page) {
    if (filter.start() != null && filter.end() != null && filter.start().isAfter(filter.end())) {
      throw new SalesService.Conflict("开始日期不能晚于结束日期");
    }
    return PageResult.of(
        records.list(filter, page.size(), page.offset()), records.count(filter), page);
  }

  private Filter scope(Profile user) {
    return new Filter(
        user.id(), "ADMIN".equals(user.roleCode()), null, null, null, null, null, null, "");
  }

  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public Detail detail(long id, Profile user) {
    Header header = records.header(scope(user), id);
    if (header == null) {
      throw new Missing();
    }
    var history =
        records.events(id).stream()
            .map(
                event ->
                    new Revision(
                        event.actor(),
                        event.time(),
                        event.changes() == null
                            ? List.of("创建订单")
                            : json.readValue(
                                event.changes(), new TypeReference<List<String>>() {})))
            .toList();
    return new Detail(header, records.items(id).stream().map(this::line).toList(), history);
  }

  private Line line(ItemRow row) {
    return new Line(
        row.id(),
        row.skuId(),
        row.sku(),
        row.name(),
        row.quantity(),
        row.lineTotal(),
        Mode.valueOf(row.mode()),
        json.readValue(row.attributes(), new TypeReference<Map<String, String>>() {}),
        json.readValue(row.requiredAttributes(), new TypeReference<List<String>>() {}),
        row.salePieces(),
        row.packPieces());
  }

  @Transactional
  public Detail edit(long id, Edit edit, Profile user) {
    Filter scope = scope(user);
    Header old = records.lock(scope, id);
    if (old == null) {
      throw new Missing();
    }
    if (old.version() != edit.version()) {
      throw new Stale();
    }
    Input input = edit.order();
    if (input.storeId() != old.storeId() || input.marketplaceId() != old.marketplaceId()) {
      throw new SalesService.Conflict("订单不能更换店铺或站点");
    }
    Exchange rate = new Exchange(old.currency(), old.rateEffectiveOn(), old.rateToCny());
    if (!input.orderedOn().equals(old.orderedOn()) || old.rateToCny() == null) {
      rate = sales.exchange(old.storeId(), old.marketplaceId(), input.orderedOn(), user);
      if (!rate.currency().equals(old.currency())) {
        throw new SalesService.Conflict("站点币种已变化，请核对原单");
      }
    }
    String number = input.orderNo().toUpperCase(Locale.ROOT);
    var total = sales.total(input);
    if (records.update(id, edit.version(), input, number, rate, total, user.id()) != 1) {
      throw new Stale();
    }
    var before = records.items(id);
    saveLines(id, input, before, scope.admin());
    var after = records.items(id);
    var changes = OrderChanges.between(old, records.header(scope, id), before, after);
    if (changes.isEmpty()) {
      throw new SalesService.Conflict("订单没有变化");
    }
    records.audit(
        user.id(),
        old.storeId(),
        id,
        json.writeValueAsString(
            Map.of("summary", changes, "previous", old, "previousItems", before)));
    return detail(id, user);
  }

  private void saveLines(long id, Input input, List<ItemRow> before, boolean admin) {
    var remaining = new LinkedHashMap<Long, ItemRow>();
    before.forEach(row -> remaining.put(row.id(), row));
    int next = before.stream().mapToInt(ItemRow::position).max().orElse(0);
    for (Line line : input.items()) {
      if (line.lineId() == null) {
        var snapshot = sales.resolve(input, line);
        mapper.add(
            id,
            ++next,
            line,
            snapshot,
            json.writeValueAsString(snapshot.attributes()),
            json.writeValueAsString(snapshot.requiredAttributes()));
        continue;
      }
      ItemRow row = remaining.remove(line.lineId());
      if (row == null) {
        throw new SalesService.Conflict("销售行重复或不属于此订单");
      }
      var snapshot = resolveExisting(input, row, line);
      records.updateItem(
          id,
          line,
          snapshot,
          json.writeValueAsString(snapshot.attributes()),
          json.writeValueAsString(snapshot.requiredAttributes()));
    }
    for (ItemRow row : remaining.values()) {
      if (!admin && row.skuId() != null) {
        throw new SalesService.Conflict("已锁定的档案行需由管理员移除");
      }
      records.remove(id, row.id());
    }
  }

  // A quantity or price correction must not adopt today's catalog, packaging or rules.
  private Snapshot resolveExisting(Input input, ItemRow row, Line next) {
    Line saved = line(row);
    if (Objects.equals(saved.skuId(), next.skuId())
        && Objects.equals(saved.sku(), next.sku())
        && saved.name().equals(next.name())
        && saved.mode() == next.mode()
        && saved.attributes().equals(next.attributes())
        && saved.requiredAttributes().equals(next.requiredAttributes())
        && saved.salePieces() == next.salePieces()
        && saved.packPieces() == next.packPieces()) {
      return new Snapshot(
          saved.skuId(),
          saved.sku(),
          saved.name(),
          saved.mode(),
          saved.attributes(),
          saved.requiredAttributes(),
          row.mappingId(),
          saved.salePieces(),
          saved.packPieces());
    }
    if (saved.skuId() != null) {
      throw new SalesService.Conflict("已匹配档案的销售行不能改写商品或核对规则");
    }
    return sales.resolve(input, next);
  }
}
