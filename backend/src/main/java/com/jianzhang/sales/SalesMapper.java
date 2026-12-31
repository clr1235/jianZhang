package com.jianzhang.sales;

import com.jianzhang.sales.Sales.CatalogRow;
import com.jianzhang.sales.Sales.Exchange;
import com.jianzhang.sales.Sales.Input;
import com.jianzhang.sales.Sales.Line;
import com.jianzhang.sales.Sales.Snapshot;
import java.math.BigDecimal;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
interface SalesMapper {
  @Select(
      """
   SELECT m.currency FROM store_site ss JOIN store s ON s.id=ss.store_id
   JOIN marketplace m ON m.id=ss.marketplace_id
   WHERE s.id=#{storeId} AND m.id=#{siteId} AND s.enabled AND ss.enabled AND m.enabled
     AND (#{admin} OR EXISTS (SELECT FROM store_access a WHERE a.user_id=#{actor}
         AND a.store_id=s.id AND a.enabled))
   FOR SHARE OF ss,s,m
   """)
  String currency(long storeId, long siteId, long actor, boolean admin);

  // Include inactive records so an unavailable SKU cannot silently become a temporary item.
  @Select(
      """
   SELECT v.id,v.seller_sku,p.product_name,p.enabled AND v.enabled AS active,p.check_mode,
     v.attributes::text,p.required_attributes::text,pm.id AS mapping_id,
     coalesce(pm.sale_pieces,1),coalesce(pm.pack_pieces,1) AS pack_pieces
   FROM product_sku v JOIN product p ON p.id=v.product_id
   LEFT JOIN purchase_mapping pm ON pm.sku_id=v.id AND pm.is_default AND pm.status='CONFIRMED'
     AND EXISTS(SELECT FROM common_ref c WHERE c.id=pm.platform_id AND c.enabled)
   WHERE v.store_id=#{storeId} AND v.marketplace_id=#{siteId} AND v.seller_sku=#{sku}
   FOR SHARE OF v,p
   """)
  CatalogRow catalog(long storeId, long siteId, String sku);

  @Select(
      """
   SELECT EXISTS(SELECT FROM product WHERE store_id=#{storeId} AND marketplace_id=#{siteId}
     AND lower(product_name)=lower(#{name}) AND enabled)
   """)
  boolean knownName(long storeId, long siteId, String name);

  @Select(
      value =
          """
   INSERT INTO sales_order(store_id,marketplace_id,amazon_order_no,ordered_on,currency,
     rate_effective_on,rate_to_cny,sales_total,platform_fee,note,created_by,updated_by)
   VALUES(#{i.storeId},#{i.marketplaceId},#{number},#{i.orderedOn},#{rate.currency},
     #{rate.effectiveOn},#{rate.rateToCny},#{total},#{i.platformFee},#{i.note},#{actor},#{actor})
   ON CONFLICT (store_id,marketplace_id,amazon_order_no) DO NOTHING RETURNING id
   """,
      affectData = true)
  Long create(Input i, String number, Exchange rate, BigDecimal total, long actor);

  @Insert(
      """
    INSERT INTO sales_item(order_id,line_no,sku_id,seller_sku,product_name,quantity,line_total,
      attributes,check_mode,required_attributes,mapping_id,sale_pieces,pack_pieces)
    VALUES(#{id},#{position},#{s.skuId},#{s.sku},#{s.name},#{line.quantity},#{line.lineTotal},
      CAST(#{attrs} AS jsonb),#{s.mode},CAST(#{fields} AS jsonb),#{s.mappingId},#{s.salePieces},#{s.packPieces})
    """)
  void add(long id, int position, Line line, Snapshot s, String attrs, String fields);

  @Insert(
      """
    INSERT INTO audit_event(actor_type,actor_id,store_id,entity_type,entity_id,action)
    VALUES('USER',#{actor},#{storeId},'sales_order',#{id},'CREATE')
    """)
  void audit(long actor, long storeId, long id);
}
