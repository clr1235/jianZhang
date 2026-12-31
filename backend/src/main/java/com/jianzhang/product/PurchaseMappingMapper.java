package com.jianzhang.product;

import com.jianzhang.product.PurchaseMappings.Details;
import com.jianzhang.product.PurchaseMappings.Row;
import com.jianzhang.product.PurchaseMappings.Status;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
interface PurchaseMappingMapper {
  // A SKU is the locking unit when changing the default. The same scope guards suggestions.
  String ACCESS =
      """
    SELECT v.attributes::text FROM product_sku v JOIN product p ON p.id=v.product_id
    JOIN store s ON s.id=p.store_id JOIN marketplace m ON m.id=p.marketplace_id
    JOIN store_site ss ON ss.store_id=s.id AND ss.marketplace_id=m.id
    WHERE v.id=#{sku} AND s.enabled AND m.enabled AND ss.enabled
      AND (#{admin} OR (v.enabled AND p.enabled AND EXISTS (
        SELECT FROM store_access a WHERE a.store_id=s.id AND a.user_id=#{actor} AND a.enabled)))
    """;

  @Select(ACCESS)
  String attributes(long sku, long actor, boolean admin);

  @Select(ACCESS + " FOR UPDATE OF v")
  String lock(long sku, long actor, boolean admin);

  @Select(
      """
    SELECT pm.id,pm.platform_id,c.ref_name,c.enabled,pm.supplier,pm.domestic_sku,pm.purchase_url,
      pm.recommended_spec,pm.reference_price,pm.sale_pieces,pm.pack_pieces,pm.aliases::text,
      pm.status,pm.is_default,pm.version
    FROM purchase_mapping pm JOIN common_ref c ON c.id=pm.platform_id
    WHERE pm.sku_id=#{sku} AND (#{admin} OR (pm.status='CONFIRMED' AND c.enabled))
    ORDER BY pm.is_default DESC,pm.id
    """)
  List<Row> list(long sku, boolean admin);

  @Select("SELECT id FROM common_ref WHERE id=#{id} AND kind='PLATFORM' AND enabled FOR SHARE")
  Long platform(long id);

  @Update(
      """
    UPDATE purchase_mapping SET is_default=false,version=version+1,updated_by=#{actor},updated_at=now()
    WHERE sku_id=#{sku} AND is_default AND id<>coalesce(#{id},0)
    """)
  void clearDefault(long sku, Long id, long actor);

  @Select(
      value =
          """
    INSERT INTO purchase_mapping(sku_id,platform_id,supplier,domestic_sku,purchase_url,recommended_spec,
      reference_price,sale_pieces,pack_pieces,aliases,status,is_default,created_by,updated_by)
    VALUES(#{sku},#{d.platformId},trim(#{d.supplier}),#{d.domesticSku},#{d.purchaseUrl},#{d.recommendedSpec},
      #{d.referencePrice},#{d.salePieces},#{d.packPieces},CAST(#{aliases} AS jsonb),#{status},#{preferred},#{actor},#{actor})
    RETURNING id
    """,
      affectData = true)
  long create(long sku, Details d, String aliases, Status status, boolean preferred, long actor);

  @Update(
      """
    UPDATE purchase_mapping SET platform_id=#{d.platformId},supplier=trim(#{d.supplier}),
      domestic_sku=#{d.domesticSku},purchase_url=#{d.purchaseUrl},recommended_spec=#{d.recommendedSpec},
      reference_price=#{d.referencePrice},sale_pieces=#{d.salePieces},pack_pieces=#{d.packPieces},
      aliases=CAST(#{aliases} AS jsonb),status='CONFIRMED',is_default=#{preferred},
      version=version+1,updated_by=#{actor},updated_at=now()
    WHERE id=#{id} AND sku_id=#{sku} AND version=#{version}
      AND (status='PENDING' OR (platform_id=#{d.platformId} AND supplier=trim(#{d.supplier})))
    """)
  int confirm(
      long sku, long id, int version, Details d, String aliases, boolean preferred, long actor);

  @Update(
      """
    UPDATE purchase_mapping SET status='DISABLED',is_default=false,
      updated_by=#{actor},updated_at=now(),version=version+1
    WHERE sku_id=#{sku} AND id=#{id} AND version=#{version} AND status<>'DISABLED'
    """)
  int disable(long sku, long id, int version, long actor);

  @Insert(
      """
    INSERT INTO audit_event(actor_type,actor_id,entity_type,entity_id,action,change_set)
    VALUES('USER',#{actor},'purchase_mapping',#{id},#{action},CAST(#{details} AS jsonb))
    """)
  void audit(long actor, long id, String action, String details);
}
