package com.jianzhang.product;

import com.jianzhang.api.PageQuery;
import com.jianzhang.product.Products.Filter;
import com.jianzhang.product.Products.Input;
import com.jianzhang.product.Products.Row;
import com.jianzhang.product.Products.Variant;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
interface ProductMapper {
  // Use the same scope for counts, details, exact SKU lookups and fuzzy searches.
  String SCOPE =
      """
    FROM product p JOIN product_sku v ON v.product_id=p.id
    JOIN store_site ss ON ss.store_id=p.store_id AND ss.marketplace_id=p.marketplace_id
    JOIN store s ON s.id=p.store_id JOIN marketplace m ON m.id=p.marketplace_id
    WHERE s.enabled AND m.enabled AND ss.enabled
      AND (#{f.admin} OR (p.enabled AND v.enabled AND EXISTS (
        SELECT FROM store_access a WHERE a.user_id=#{f.actor} AND a.store_id=p.store_id AND a.enabled)))
      AND p.store_id=coalesce(#{f.storeId},p.store_id)
      AND p.marketplace_id=coalesce(#{f.marketplaceId},p.marketplace_id)
      AND p.id=coalesce(#{f.productId},p.id)
      AND p.check_mode=coalesce(#{f.mode},p.check_mode)
      AND v.seller_sku=coalesce(#{f.sku},v.seller_sku)
      AND (strpos(lower(p.product_name),lower(#{f.keyword}))>0
        OR strpos(lower(v.seller_sku),lower(#{f.keyword}))>0)
    """;
  String ROWS =
      """
    SELECT p.id,p.store_id,p.marketplace_id,p.product_name,p.check_mode,p.required_attributes::text,
      (SELECT count(*)::int FROM purchase_mapping pm JOIN common_ref c ON c.id=pm.platform_id
        WHERE pm.sku_id=v.id AND pm.status='CONFIRMED' AND c.enabled) AS source_count,
      CASE WHEN #{f.admin} THEN (SELECT count(*)::int FROM purchase_mapping pm
        WHERE pm.sku_id=v.id AND pm.status='PENDING') ELSE 0 END AS pending_count,
      p.enabled AS product_enabled,p.version,v.id AS variant_id,v.seller_sku,v.enabled,v.attributes::text
    """
          + SCOPE
          + " ORDER BY p.id DESC,v.id";

  @Select("SELECT count(*) " + SCOPE)
  long count(@Param("f") Filter f);

  @Select(ROWS + " LIMIT #{page.size} OFFSET #{offset}")
  List<Row> list(Filter f, PageQuery page, long offset);

  @Select(ROWS)
  List<Row> find(@Param("f") Filter filter);

  @Select(
      """
    SELECT ss.id FROM store_site ss JOIN store s ON s.id=ss.store_id
    JOIN marketplace m ON m.id=ss.marketplace_id
    WHERE ss.store_id=#{storeId} AND ss.marketplace_id=#{marketplaceId}
      AND s.enabled AND m.enabled AND ss.enabled FOR SHARE
    """)
  Long activeSite(long storeId, long marketplaceId);

  @Select(
      value =
          """
    INSERT INTO product(store_id,marketplace_id,product_name,enabled,check_mode,required_attributes,created_by,updated_by)
    VALUES(#{i.storeId},#{i.marketplaceId},trim(#{i.name}),#{i.enabled},
      #{i.mode},CAST(#{fields} AS jsonb),#{actor},#{actor})
    RETURNING id
    """,
      affectData = true)
  long create(Input i, String fields, long actor);

  @Update(
      """
    UPDATE product SET product_name=trim(#{i.name}),enabled=#{i.enabled},updated_by=#{actor},
      check_mode=#{i.mode},required_attributes=CAST(#{fields} AS jsonb),
      updated_at=now(),version=version+1 WHERE id=#{id} AND version=#{i.version}
      AND store_id=#{i.storeId} AND marketplace_id=#{i.marketplaceId}
    """)
  int edit(long id, Input i, String fields, long actor);

  @Select("SELECT id FROM product_sku WHERE product_id=#{id}")
  List<Long> variantIds(long id);

  @Insert(
      """
    INSERT INTO product_sku(product_id,store_id,marketplace_id,seller_sku,attributes,enabled,created_by,updated_by)
    SELECT id,store_id,marketplace_id,trim(#{v.sku}),CAST(#{attributes} AS jsonb),#{v.enabled},#{actor},#{actor}
    FROM product WHERE id=#{id}
    """)
  void addVariant(long id, Variant v, String attributes, long actor);

  @Update(
      """
    UPDATE product_sku SET seller_sku=trim(#{v.sku}),attributes=CAST(#{attributes} AS jsonb),
      enabled=#{v.enabled},updated_by=#{actor},updated_at=now()
    WHERE id=#{v.id} AND product_id=#{id}
    """)
  int editVariant(long id, Variant v, String attributes, long actor);

  @Insert(
      """
    INSERT INTO audit_event(actor_type,actor_id,entity_type,entity_id,action,change_set)
    VALUES('USER',#{actor},'product',#{id},#{action},CAST(#{details} AS jsonb))
    """)
  void audit(long actor, long id, String action, String details);
}
