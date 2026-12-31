package com.jianzhang.product;

import com.jianzhang.api.PageQuery;
import com.jianzhang.api.PageResult;
import com.jianzhang.product.Products.Entry;
import com.jianzhang.product.Products.Filter;
import com.jianzhang.product.Products.Input;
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
        row.productEnabled(),
        row.version(),
        variant);
  }

  @Transactional
  public long save(Long id, Input input, long actor) {
    if (mapper.activeSite(input.storeId(), input.marketplaceId()) == null) {
      throw new Conflict("请先为店铺开通并启用该站点");
    }
    long key;
    if (id == null) {
      key = mapper.create(input, actor);
    } else {
      if (mapper.edit(id, input, actor) != 1) {
        throw new Conflict("商品已变更或店铺站点不匹配，请刷新后重试");
      }
      key = id;
    }
    // Existing IDs must be retained exactly once. Disable a variant instead of deleting it.
    var remaining = new HashSet<>(mapper.variantIds(key));
    for (Variant variant : input.variants()) {
      String attributes = attributes(variant);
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

  private String attributes(Variant variant) {
    var values = new LinkedHashMap<String, String>();
    variant
        .attributes()
        .forEach(
            (name, value) -> {
              if (values.put(name.strip(), value.strip()) != null) {
                throw new Conflict("同一变体的属性名称不能重复");
              }
            });
    return json.writeValueAsString(values);
  }
}
