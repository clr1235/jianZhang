package com.jianzhang.sales;

import com.jianzhang.sales.OrderRecords.Header;
import com.jianzhang.sales.OrderRecords.ItemRow;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;

final class OrderChanges {
  private OrderChanges() {}

  static List<String> between(
      Header old, Header current, List<ItemRow> before, List<ItemRow> after) {
    List<String> changes = new ArrayList<>();
    compare(changes, "订单号", old.orderNo(), current.orderNo());
    compare(changes, "下单日期", old.orderedOn(), current.orderedOn());
    compare(changes, "汇率", old.rateToCny(), current.rateToCny());
    compare(changes, "汇率生效日", old.rateEffectiveOn(), current.rateEffectiveOn());
    compare(changes, "平台费", old.platformFee(), current.platformFee());
    compare(changes, "销售总额", old.salesTotal(), current.salesTotal());
    compare(changes, "备注", old.note(), current.note());
    var previous = new LinkedHashMap<Long, ItemRow>();
    before.forEach(row -> previous.put(row.id(), row));
    for (ItemRow item : after) {
      ItemRow prior = previous.remove(item.id());
      String title = item.name() + "（行 " + item.position() + "）";
      if (prior == null) {
        changes.add("新增 " + title + " × " + item.quantity() + " · " + item.lineTotal());
        continue;
      }
      compare(changes, title + "名称", prior.name(), item.name());
      compare(changes, title + " SKU", prior.sku(), item.sku());
      compare(changes, title + "数量", prior.quantity(), item.quantity());
      compare(changes, title + "金额", prior.lineTotal(), item.lineTotal());
      compare(changes, title + "规格", prior.attributes(), item.attributes());
      compare(changes, title + "必核项", prior.requiredAttributes(), item.requiredAttributes());
      compare(changes, title + "每份件数", prior.salePieces(), item.salePieces());
      compare(changes, title + "每包件数", prior.packPieces(), item.packPieces());
      if (!Objects.equals(prior.skuId(), item.skuId())) {
        changes.add(title + "关联商品档案");
      }
    }
    previous
        .values()
        .forEach(
            row ->
                changes.add("移除 " + row.name() + " × " + row.quantity() + " · " + row.lineTotal()));
    return changes;
  }

  private static void compare(List<String> changes, String field, Object before, Object after) {
    if (!Objects.equals(before, after)) {
      changes.add(
          field + " 从 " + Objects.toString(before, "未填") + " 改为 " + Objects.toString(after, "未填"));
    }
  }
}
