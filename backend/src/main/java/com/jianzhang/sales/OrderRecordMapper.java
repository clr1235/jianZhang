package com.jianzhang.sales;

import com.jianzhang.sales.OrderRecords.Creator;
import com.jianzhang.sales.OrderRecords.Event;
import com.jianzhang.sales.OrderRecords.Filter;
import com.jianzhang.sales.OrderRecords.Header;
import com.jianzhang.sales.OrderRecords.ItemRow;
import com.jianzhang.sales.Sales.Exchange;
import com.jianzhang.sales.Sales.Input;
import com.jianzhang.sales.Sales.Line;
import com.jianzhang.sales.Sales.Snapshot;
import java.math.BigDecimal;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
interface OrderRecordMapper {
  String SCOPE =
      """
    FROM sales_order o JOIN store s ON s.id=o.store_id JOIN marketplace m ON m.id=o.marketplace_id
    JOIN store_site ss ON ss.store_id=s.id AND ss.marketplace_id=m.id
    JOIN app_user creator ON creator.id=o.created_by JOIN app_user editor ON editor.id=o.updated_by
    WHERE (#{f.admin} OR (o.created_by=#{f.actor} AND s.enabled AND m.enabled AND ss.enabled
      AND EXISTS (SELECT FROM store_access a WHERE a.user_id=#{f.actor} AND a.store_id=s.id AND a.enabled)))
    """;
  String FIELDS =
      """
    SELECT o.id,o.store_id,o.marketplace_id,s.store_name,m.site_name,o.amazon_order_no,o.ordered_on,
      o.currency,o.sales_total,o.platform_fee,o.rate_effective_on,o.rate_to_cny,o.note,
      creator.display_name AS creator,editor.display_name AS editor,o.created_at,o.updated_at,o.version,
      (SELECT string_agg(i.product_name || ' × ' || i.quantity,'、' ORDER BY i.line_no)
       FROM sales_item i WHERE i.order_id=o.id) AS products, EXISTS(SELECT FROM purchase_order p WHERE p.sales_order_id=o.id) AS purchased
    """;
  String FILTERS =
      """
    AND o.store_id=coalesce(#{f.storeId},o.store_id)
    AND o.marketplace_id=coalesce(#{f.marketplaceId},o.marketplace_id)
    AND o.ordered_on>=coalesce(#{f.start},o.ordered_on) AND o.ordered_on<=coalesce(#{f.end},o.ordered_on)
    AND o.created_by=coalesce(#{f.creator},o.created_by)
    AND CASE coalesce(#{f.status},'ALL')
      WHEN 'MISSING_RATE' THEN o.rate_to_cny IS NULL
      WHEN 'MISSING_FEE' THEN o.platform_fee IS NULL
      WHEN 'PURCHASED' THEN EXISTS(SELECT FROM purchase_order p WHERE p.sales_order_id=o.id)
      WHEN 'AWAITING_PURCHASE' THEN NOT EXISTS(SELECT FROM purchase_order p WHERE p.sales_order_id=o.id) AND o.rate_to_cny IS NOT NULL AND o.platform_fee IS NOT NULL
      ELSE true END
    AND (#{f.keyword}='' OR strpos(lower(o.amazon_order_no),lower(#{f.keyword}))>0 OR EXISTS (
      SELECT FROM sales_item i WHERE i.order_id=o.id AND
        (strpos(lower(i.product_name),lower(#{f.keyword}))>0 OR strpos(lower(i.seller_sku),lower(#{f.keyword}))>0)))
    """;

  @Select(
      FIELDS
          + SCOPE
          + FILTERS
          + " ORDER BY o.ordered_on DESC,o.id DESC LIMIT #{size} OFFSET #{offset}")
  List<Header> list(Filter f, int size, long offset);

  @Select("SELECT count(*) " + SCOPE + FILTERS)
  long count(@Param("f") Filter f);

  @Select(FIELDS + SCOPE + " AND o.id=#{id}")
  Header header(Filter f, long id);

  @Select(FIELDS + SCOPE + " AND o.id=#{id} FOR UPDATE OF o")
  Header lock(Filter f, long id);

  @Select(
      """
    SELECT DISTINCT u.id,u.display_name FROM sales_order o JOIN app_user u ON u.id=o.created_by
    ORDER BY u.display_name,u.id
    """)
  List<Creator> creators();

  @Select(
      """
    SELECT id,line_no,sku_id,seller_sku,product_name,quantity,line_total,check_mode,
      attributes::text,required_attributes::text,mapping_id,sale_pieces,pack_pieces
    FROM sales_item WHERE order_id=#{id} ORDER BY line_no
    """)
  List<ItemRow> items(long id);

  @Select(
      """
    SELECT u.display_name,e.occurred_at,(e.change_set->'summary')::text
    FROM audit_event e JOIN app_user u ON u.id=e.actor_id
    WHERE e.entity_type='sales_order' AND e.entity_id=#{id} ORDER BY e.id DESC
    """)
  List<Event> events(long id);

  @Update(
      """
    UPDATE sales_order SET amazon_order_no=#{number},ordered_on=#{i.orderedOn},
      rate_effective_on=#{rate.effectiveOn},rate_to_cny=#{rate.rateToCny},sales_total=#{total},
      platform_fee=#{i.platformFee},note=#{i.note},updated_by=#{actor},updated_at=clock_timestamp(),
      version=version+1 WHERE id=#{id} AND version=#{version}
    """)
  int update(
      long id, int version, Input i, String number, Exchange rate, BigDecimal total, long actor);

  @Update(
      """
    UPDATE sales_item SET quantity=#{line.quantity},line_total=#{line.lineTotal},
      sku_id=#{s.skuId},seller_sku=#{s.sku},product_name=#{s.name},attributes=CAST(#{attrs} AS jsonb),
      check_mode=#{s.mode},required_attributes=CAST(#{fields} AS jsonb),mapping_id=#{s.mappingId},
      sale_pieces=#{s.salePieces},pack_pieces=#{s.packPieces}
    WHERE order_id=#{id} AND id=#{line.lineId}
    """)
  void updateItem(long id, Line line, Snapshot s, String attrs, String fields);

  @Delete("DELETE FROM sales_item WHERE order_id=#{id} AND id=#{lineId}")
  void remove(long id, long lineId);

  @Insert(
      """
    INSERT INTO audit_event(actor_type,actor_id,store_id,entity_type,entity_id,action,change_set)
    VALUES('USER',#{actor},#{store},'sales_order',#{id},'UPDATE',CAST(#{changes} AS jsonb))
    """)
  void audit(long actor, long store, long id, String changes);
}
