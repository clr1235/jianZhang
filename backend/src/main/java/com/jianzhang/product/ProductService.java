package com.jianzhang.product;

import com.jianzhang.api.PageQuery;
import com.jianzhang.api.PageResult;
import com.jianzhang.product.Products.Entry;
import com.jianzhang.product.Products.Filter;
import com.jianzhang.product.Products.Input;
import com.jianzhang.product.Products.Mode;
import com.jianzhang.product.Products.Row;
import com.jianzhang.product.Products.Variant;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Service
class ProductService {
  static class Conflict extends RuntimeException {
    Conflict(String message) {
      super(message);
    }
  }

  private final ProductMapper mapper;
  private final JsonMapper json;

  ProductService(ProductMapper mapper, JsonMapper json) {
    this.mapper = mapper;
    this.json = json;
  }

  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public PageResult<Entry> list(Filter filter, PageQuery page) {
    var items = mapper.list(filter, page, page.offset()).stream().map(this::entry).toList();
    return PageResult.of(items, mapper.count(filter), page);
  }

  List<Entry> find(Filter filter) {
    return mapper.find(filter).stream().map(this::entry).toList();
  }

  private Entry entry(Row row) {
    Map<String, String> attributes =
        json.readValue(row.attributes(), new TypeReference<Map<String, String>>() {});
    var variant = new Variant(row.id(), row.sku(), row.enabled(), attributes);
    return new Entry(
        row.productId(),
        row.storeId(),
        row.marketplaceId(),
        row.name(),
        row.mode(),
        json.readValue(row.requiredAttributes(), new TypeReference<List<String>>() {}),
        row.sourceCount(),
        row.pendingCount(),
        row.productEnabled(),
        row.version(),
        variant);
  }

  @Transactional
  public long save(Long id, Input input, long actor) {
    if (mapper.activeSite(input.storeId(), input.marketplaceId()) == null) {
      throw new Conflict("请先为店铺开通并启用该站点");
    }
    validateRule(input);
    String fields = json.writeValueAsString(input.requiredAttributes());
    long key;
    if (id == null) {
      key = mapper.create(input, fields, actor);
    } else {
      if (mapper.edit(id, input, fields, actor) != 1) {
        throw new Conflict("商品已变更或店铺站点不匹配，请刷新后重试");
      }
      key = id;
    }
    // Existing IDs must be retained exactly once. Disable a variant instead of deleting it.
    var remaining = new HashSet<>(mapper.variantIds(key));
    for (Variant variant : input.variants()) {
      String attributes = attributes(variant, input.requiredAttributes());
      if (variant.id() == null) {
        mapper.addVariant(key, variant, attributes, actor);
      } else if (!remaining.remove(variant.id())
          || mapper.editVariant(key, variant, attributes, actor) != 1) {
        throw new Conflict("销售 SKU 不属于当前商品或被重复提交");
      }
    }
    if (!remaining.isEmpty()) {
      throw new Conflict("不能移除已保存的销售 SKU，请改用停用");
    }
    mapper.audit(actor, key, id == null ? "CREATE" : "UPDATE", json.writeValueAsString(input));
    return key;
  }

  // Product and quantity are implicit, so clients cannot remove either from the rule.
  private void validateRule(Input input) {
    var fields = input.requiredAttributes();
    if (input.mode() == Mode.UNSET) {
      throw new Conflict("请选择核对方式");
    }
    if (input.mode() == Mode.BASIC && !fields.isEmpty()) {
      throw new Conflict("固定款只核对商品和数量");
    }
    if (input.mode() == Mode.SPEC && fields.isEmpty()) {
      throw new Conflict("请至少选择一个必核属性");
    }
    if (new HashSet<>(fields).size() != fields.size()) {
      throw new Conflict("必核属性不能重复");
    }
    for (String field : fields) {
      if (!field.equals(field.strip()) || field.equals("商品") || field.equals("数量")) {
        throw new Conflict("必核属性不能包含首尾空格或使用商品、数量这两个保留名称");
      }
      if (input.variants().stream().noneMatch(v -> v.attributes().containsKey(field))) {
        throw new Conflict("请先填写属性 " + field);
      }
    }
  }

  private String attributes(Variant variant, List<String> fields) {
    var values = new LinkedHashMap<String, String>();
    variant
        .attributes()
        .forEach(
            (name, value) -> {
              if (values.put(name.strip(), value.strip()) != null) {
                throw new Conflict("同一变体的属性名称不能重复");
              }
            });
    if (variant.enabled()) {
      for (String field : fields) {
        if (!values.containsKey(field)) {
          throw new Conflict("SKU " + variant.sku() + " 缺少必核属性「" + field + "」");
        }
      }
    }
    return json.writeValueAsString(values);
  }
}
