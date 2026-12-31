package com.jianzhang.sales;

import com.jianzhang.auth.Profile;
import com.jianzhang.rates.RateService;
import com.jianzhang.sales.Sales.CatalogRow;
import com.jianzhang.sales.Sales.Exchange;
import com.jianzhang.sales.Sales.Input;
import com.jianzhang.sales.Sales.Line;
import com.jianzhang.sales.Sales.Mode;
import com.jianzhang.sales.Sales.Saved;
import com.jianzhang.sales.Sales.Snapshot;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Service
class SalesService {
  static class Conflict extends RuntimeException {
    Conflict(String message) {
      super(message);
    }
  }

  static class Forbidden extends RuntimeException {}

  private final SalesMapper mapper;
  private final RateService rates;
  private final JsonMapper json;

  SalesService(SalesMapper mapper, RateService rates, JsonMapper json) {
    this.mapper = mapper;
    this.rates = rates;
    this.json = json;
  }

  private String currency(long store, long site, Profile user) {
    String currency = mapper.currency(store, site, user.id(), "ADMIN".equals(user.roleCode()));
    if (currency == null) {
      throw new Forbidden();
    }
    return currency;
  }

  @Transactional
  public Exchange exchange(long store, long site, LocalDate day, Profile user) {
    String currency = currency(store, site, user);
    return rates
        .resolve(currency, day)
        .map(rate -> new Exchange(currency, rate.effectiveOn(), rate.rateToCny()))
        .orElseGet(() -> new Exchange(currency, null, null));
  }

  @Transactional
  public Optional<Snapshot> lookup(long store, long site, String sku, Profile user) {
    currency(store, site, user);
    return Optional.ofNullable(mapper.catalog(store, site, sku.strip())).map(this::snapshot);
  }

  private Snapshot snapshot(CatalogRow row) {
    if (!row.enabled() || "UNSET".equals(row.mode())) {
      throw new Conflict("销售 SKU 不可用或尚未设置核对规则，请联系管理员");
    }
    return new Snapshot(
        row.id(),
        row.sku(),
        row.name(),
        Mode.valueOf(row.mode()),
        json.readValue(row.attributes(), new TypeReference<Map<String, String>>() {}),
        json.readValue(row.requiredAttributes(), new TypeReference<List<String>>() {}),
        row.mappingId(),
        row.salePieces(),
        row.packPieces());
  }

  @Transactional
  public Saved create(Input input, Profile user) {
    Exchange rate = exchange(input.storeId(), input.marketplaceId(), input.orderedOn(), user);
    BigDecimal total = total(input);
    if (input.items().stream().anyMatch(line -> line.lineId() != null)) {
      throw new Conflict("新增订单不能指定销售行编号");
    }
    String number = input.orderNo().toUpperCase(Locale.ROOT);
    Long id = mapper.create(input, number, rate, total, user.id());
    if (id == null) {
      throw new Conflict("该订单号无法重复保存，请联系管理员核查");
    }
    int position = 0;
    for (Line line : input.items()) {
      Snapshot item = resolve(input, line);
      mapper.add(
          id,
          ++position,
          line,
          item,
          json.writeValueAsString(item.attributes()),
          json.writeValueAsString(item.requiredAttributes()));
    }
    mapper.audit(user.id(), input.storeId(), id);
    return new Saved(id, number, rate.currency(), total, rate.rateToCny());
  }

  BigDecimal total(Input input) {
    BigDecimal total =
        input.items().stream().map(Line::lineTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
    if (total.precision() - total.scale() > 15) {
      throw new Conflict("销售总额超出允许范围");
    }
    return total;
  }

  Snapshot resolve(Input input, Line line) {
    String sku = line.sku() == null ? "" : line.sku().strip();
    CatalogRow match =
        sku.isEmpty() ? null : mapper.catalog(input.storeId(), input.marketplaceId(), sku);
    if (match != null) {
      Snapshot current = snapshot(match);
      // Reject a stale or downgraded draft instead of silently changing what was previewed.
      if (!current.skuId().equals(line.skuId())
          || !current.name().equals(line.name())
          || current.mode() != line.mode()
          || !current.attributes().equals(line.attributes())
          || !current.requiredAttributes().equals(line.requiredAttributes())
          || current.salePieces() != line.salePieces()
          || current.packPieces() != line.packPieces()) {
        throw new Conflict("商品档案或包装与录入内容不一致，请重新匹配销售 SKU");
      }
      return current;
    }
    if (line.skuId() != null
        || (sku.isEmpty()
            && mapper.knownName(input.storeId(), input.marketplaceId(), line.name().strip()))) {
      throw new Conflict("请核对档案商品的销售 SKU，不能移除已匹配的档案");
    }
    validateTemporary(line);
    return new Snapshot(
        null,
        sku.isEmpty() ? null : sku,
        line.name().strip(),
        line.mode(),
        line.attributes(),
        line.requiredAttributes(),
        null,
        line.salePieces(),
        line.packPieces());
  }

  private void validateTemporary(Line line) {
    var fields = line.requiredAttributes();
    if ((line.mode() == Mode.SPEC && fields.isEmpty())
        || (line.mode() == Mode.BASIC && !fields.isEmpty())
        || new HashSet<>(fields).size() != fields.size()) {
      throw new Conflict("固定款只核商品和数量，按规格核对须选择不重复的必核属性");
    }
    for (String key : line.attributes().keySet()) {
      if (!key.equals(key.strip()) || key.equals("商品") || key.equals("数量")) {
        throw new Conflict("临时商品属性名称不能有首尾空格或使用商品、数量");
      }
    }
    if (!line.attributes().keySet().containsAll(fields)) {
      throw new Conflict("请补齐临时商品的必核属性");
    }
  }
}
