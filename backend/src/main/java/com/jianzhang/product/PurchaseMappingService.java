package com.jianzhang.product;

import com.jianzhang.auth.Profile;
import com.jianzhang.product.PurchaseMappings.Alias;
import com.jianzhang.product.PurchaseMappings.Details;
import com.jianzhang.product.PurchaseMappings.Input;
import com.jianzhang.product.PurchaseMappings.Row;
import com.jianzhang.product.PurchaseMappings.Source;
import com.jianzhang.product.PurchaseMappings.Status;
import java.net.URI;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Service
class PurchaseMappingService {
  static class Conflict extends RuntimeException {
    Conflict(String message) {
      super(message);
    }
  }

  private final PurchaseMappingMapper mapper;
  private final JsonMapper json;

  PurchaseMappingService(PurchaseMappingMapper mapper, JsonMapper json) {
    this.mapper = mapper;
    this.json = json;
  }

  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public List<Source> list(long sku, Profile user) {
    boolean admin = "ADMIN".equals(user.roleCode());
    String raw = mapper.attributes(sku, user.id(), admin);
    if (raw == null) {
      return List.of();
    }
    var attributes = attributes(raw);
    return mapper.list(sku, admin).stream().map(row -> source(row, attributes)).toList();
  }

  private Map<String, String> attributes(String raw) {
    return json.readValue(raw, new TypeReference<Map<String, String>>() {});
  }

  private Source source(Row row, Map<String, String> attributes) {
    var details =
        new Details(
            row.platformId(),
            row.supplier(),
            row.domesticSku(),
            row.purchaseUrl(),
            row.recommendedSpec(),
            row.referencePrice(),
            row.salePieces(),
            row.packPieces());
    List<Alias> aliases = json.readValue(row.aliases(), new TypeReference<List<Alias>>() {});
    // A changed sales value invalidates the previous pairing.
    var matching =
        aliases.stream().filter(a -> a.salesValue().equals(attributes.get(a.attribute()))).toList();
    return new Source(
        row.id(),
        row.platformName(),
        row.platformEnabled(),
        details,
        matching,
        row.status(),
        row.preferred() && row.platformEnabled(),
        row.version());
  }

  @Transactional
  public long suggest(long sku, Details details, long actor) {
    requireSku(sku, actor, false);
    validate(details);
    long id = mapper.create(sku, details, "[]", Status.PENDING, false, actor);
    mapper.audit(actor, id, "SUGGEST", json.writeValueAsString(details));
    return id;
  }

  @Transactional
  public long confirm(long sku, Long id, Input input, long actor) {
    var attributes = attributes(requireSku(sku, actor, true));
    validate(input.details());
    var seen = new HashSet<Alias>();
    for (Alias alias : input.aliases()) {
      if (!alias.salesValue().equals(attributes.get(alias.attribute()))) {
        throw new Conflict("销售属性已变化，请重新核实别名");
      }
      if (!alias.domesticValue().equals(alias.domesticValue().strip()) || !seen.add(alias)) {
        throw new Conflict("别名不能重复或包含首尾空格");
      }
    }
    if (input.preferred()) {
      mapper.clearDefault(sku, id, actor);
    }
    String aliases = json.writeValueAsString(input.aliases());
    long key;
    if (id == null) {
      key =
          mapper.create(sku, input.details(), aliases, Status.CONFIRMED, input.preferred(), actor);
    } else {
      if (input.version() == null
          || mapper.confirm(
                  sku, id, input.version(), input.details(), aliases, input.preferred(), actor)
              != 1) {
        throw new Conflict("来源已变化或供应商不匹配，请刷新后重试");
      }
      key = id;
    }
    mapper.audit(actor, key, "CONFIRM", json.writeValueAsString(input));
    return key;
  }

  @Transactional
  public void disable(long sku, long id, int version, long actor) {
    requireSku(sku, actor, true);
    if (mapper.disable(sku, id, version, actor) != 1) {
      throw new Conflict("来源已变化，请刷新后重试");
    }
    mapper.audit(actor, id, "DISABLE", "{}");
  }

  private String requireSku(long sku, long actor, boolean admin) {
    String raw = mapper.lock(sku, actor, admin);
    if (raw == null) {
      throw new Conflict("当前范围内没有可用的销售 SKU");
    }
    return raw;
  }

  private void validate(Details details) {
    if (mapper.platform(details.platformId()) == null) {
      throw new Conflict("请选择启用的采购平台");
    }
    if (details.purchaseUrl() == null || details.purchaseUrl().isEmpty()) {
      return;
    }
    try {
      URI url = URI.create(details.purchaseUrl());
      if (url.getHost() != null
          && url.getUserInfo() == null
          && ("https".equalsIgnoreCase(url.getScheme())
              || "http".equalsIgnoreCase(url.getScheme()))) {
        return;
      }
    } catch (IllegalArgumentException invalid) {
      // Report malformed and unsupported URLs in the same way.
    }
    throw new Conflict("请输入带 http 或 https 的有效采购链接");
  }
}
