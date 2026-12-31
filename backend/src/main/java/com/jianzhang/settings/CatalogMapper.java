package com.jianzhang.settings;

import com.jianzhang.settings.Catalog.Site;
import com.jianzhang.settings.Catalog.SiteInput;
import com.jianzhang.settings.Catalog.StoreInput;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
interface CatalogMapper {
  @Select(
      """
      SELECT a.store_id FROM store_access a JOIN app_user u ON u.id=a.user_id
      JOIN store s ON s.id=a.store_id
      WHERE a.user_id=#{id} AND a.enabled AND s.enabled AND u.status='ACTIVE' AND u.role_code='OPERATOR'
      """)
  List<Long> authorized(long id);

  record StoreRow(
      long id, String code, String name, boolean enabled, int version, String fulfillment) {}

  record Link(long storeId, long siteId, boolean primarySite) {}

  @Select(
      "SELECT id, store_code, store_name, enabled, version, default_fulfillment FROM store ORDER BY id")
  List<StoreRow> stores();

  @Select(
      "SELECT id, site_code, site_name, enabled, version, currency, time_zone FROM marketplace ORDER BY id")
  List<Site> sites();

  @Select(
      "SELECT store_id, marketplace_id, is_default FROM store_site WHERE enabled ORDER BY marketplace_id")
  List<Link> links();

  @Select("SELECT default_store_id FROM app_user WHERE id=#{actor}")
  Long defaultStore(long actor);

  // Both maintenance paths take the same lock before checking cross-table invariants.
  @Update("LOCK TABLE store_site IN SHARE ROW EXCLUSIVE MODE")
  void lockChanges();

  @Select("SELECT EXISTS (SELECT FROM store_site WHERE marketplace_id=#{id} AND enabled)")
  boolean linked(long id);

  @Select(
      value =
          """
      INSERT INTO marketplace(site_code,site_name,currency,time_zone,enabled,created_by,updated_by)
      VALUES (upper(#{input.code}),trim(#{input.name}),#{input.currency},#{input.timeZone},
              #{input.enabled},#{actor},#{actor}) RETURNING id
      """,
      affectData = true)
  long addSite(SiteInput input, long actor);

  @Update(
      """
      UPDATE marketplace SET site_name=trim(#{input.name}),currency=#{input.currency},
        time_zone=#{input.timeZone},enabled=#{input.enabled},updated_by=#{actor},
        updated_at=now(),version=version+1
      WHERE id=#{id} AND version=#{input.version} AND site_code=upper(#{input.code})
      """)
  int editSite(long id, SiteInput input, long actor);

  @Select(
      value =
          """
      INSERT INTO store(store_code,store_name,enabled,created_by,updated_by)
      VALUES (upper(#{input.code}),trim(#{input.name}),#{input.enabled},#{actor},#{actor}) RETURNING id
      """,
      affectData = true)
  long addStore(StoreInput input, long actor);

  @Update(
      """
      UPDATE store SET store_name=trim(#{input.name}),enabled=#{input.enabled},updated_by=#{actor},
        updated_at=now(),version=version+1
      WHERE id=#{id} AND version=#{input.version} AND store_code=upper(#{input.code})
      """)
  int editStore(long id, StoreInput input, long actor);

  @Update(
      """
      UPDATE store_site SET enabled=false,is_default=false,version=version+1,updated_by=#{actor},updated_at=now()
      WHERE store_id=#{store} AND marketplace_id=#{site} AND enabled
      """)
  void closeSite(long store, long site, long actor);

  @Insert(
      """
      INSERT INTO store_site(store_id,marketplace_id,is_default,created_by,updated_by)
      VALUES (#{store},#{site},#{primarySite},#{actor},#{actor})
      ON CONFLICT (store_id,marketplace_id) DO UPDATE
      SET enabled=true,is_default=EXCLUDED.is_default,version=store_site.version+1,updated_by=#{actor},updated_at=now()
      WHERE NOT store_site.enabled OR store_site.is_default<>EXCLUDED.is_default
      """)
  void openSite(long store, long site, boolean primarySite, long actor);

  @Update(
      """
      UPDATE app_user SET default_store_id=NULL,updated_by=#{actor},updated_at=now(),version=version+1
      WHERE default_store_id=#{store} AND (#{disabled} OR id=#{actor})
      """)
  void clearDefault(long store, long actor, boolean disabled);

  @Update(
      """
      UPDATE app_user SET default_store_id=#{store},updated_by=#{actor},updated_at=now(),version=version+1
      WHERE id=#{actor} AND default_store_id IS DISTINCT FROM #{store}
      """)
  void setDefault(long store, long actor);

  @Insert(
      """
      INSERT INTO audit_event(actor_id,actor_type,store_id,entity_type,entity_id,action)
      VALUES (#{actor},'USER',#{store},#{type},#{id},#{action})
      """)
  void audit(long actor, Long store, String type, long id, String action);
}
