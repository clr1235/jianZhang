package com.jianzhang.purchase;

import com.jianzhang.purchase.SpecChecks.Entry;
import com.jianzhang.purchase.SpecChecks.Result;
import com.jianzhang.purchase.SpecChecks.Sale;
import com.jianzhang.purchase.SpecChecks.Source;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
interface SpecCheckMapper {
  @Select(
      """
 SELECT i.id,i.sku_id,i.product_name,i.quantity,i.sale_pieces,i.attributes::text,
 i.required_attributes::text,o.version FROM sales_item i JOIN sales_order o ON i.order_id=o.id
 WHERE i.id=#{line} AND i.order_id=#{order}
 """)
  Sale sale(long order, long line);

  @Select(
      """
 SELECT m.id,m.supplier,m.domestic_sku,m.sale_pieces,m.pack_pieces,m.version,m.aliases::text
 FROM purchase_mapping m JOIN common_ref p ON p.id=m.platform_id
 WHERE m.sku_id=#{sku} AND m.platform_id=#{platform} AND m.status='CONFIRMED' AND p.enabled
 ORDER BY m.id FOR SHARE OF m,p
 """)
  List<Source> sources(long sku, long platform);

  @Select(
      """
 SELECT c.id,c.purchase_version,c.order_version,u.display_name,c.checked_at,c.snapshot::text
 FROM spec_check c JOIN app_user u ON u.id=c.checked_by
 WHERE c.purchase_id=#{purchase} AND c.order_id=#{order} AND c.sales_item_id=#{line}
 ORDER BY c.id DESC
 """)
  List<Entry> history(long purchase, long order, long line);

  @Insert(
      """
 INSERT INTO spec_check(purchase_id,order_id,sales_item_id,purchase_version,order_version,result,snapshot,checked_by)
 VALUES(#{header.id},#{header.salesOrderId},#{sale.lineId},#{header.version},#{sale.orderVersion},
 #{result},CAST(#{snapshot} AS jsonb),#{actor})
 """)
  void append(Purchases.Header header, Sale sale, Result result, String snapshot, long actor);
}
