package com.jianzhang.reference;

import com.jianzhang.reference.ReferenceData.Item;
import com.jianzhang.reference.ReferenceData.ItemInput;
import com.jianzhang.reference.ReferenceData.Quote;
import com.jianzhang.reference.ReferenceData.QuoteInput;
import java.time.LocalDate;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
interface ReferenceMapper {
  String COLUMNS =
      "q.id,q.carrier_id,q.marketplace_id,q.service_code,q.effective_on,q.price_per_kg,q.fixed_fee,q.enabled,q.version";

  @Select(
      """
   SELECT id,kind,ref_code,ref_name,city,enabled,is_default,version FROM common_ref
   WHERE #{all} OR enabled ORDER BY kind,is_default DESC,id
   """)
  List<Item> items(boolean all);

  @Select(
      "SELECT "
          + COLUMNS
          + " FROM freight_quote q ORDER BY carrier_id,marketplace_id,service_code,effective_on DESC")
  List<Quote> history();

  // Resolve the latest version before checking enabled, so stopping a line never revives an older
  // tariff.
  @Select(
      """
   SELECT * FROM (
     SELECT DISTINCT ON (q.service_code)
   """
          + COLUMNS
          + """
     FROM freight_quote q JOIN common_ref c ON c.id=q.carrier_id JOIN marketplace m ON m.id=q.marketplace_id
     WHERE q.carrier_id=#{carrier} AND q.marketplace_id=#{site} AND q.effective_on<=#{day}
       AND c.enabled AND m.enabled AND (#{admin} OR EXISTS (
         SELECT FROM store_access a JOIN store s ON s.id=a.store_id
         JOIN store_site ss ON ss.store_id=s.id
         WHERE a.user_id=#{actor} AND a.enabled AND s.enabled AND ss.enabled AND ss.marketplace_id=m.id))
     ORDER BY q.service_code,q.effective_on DESC
   ) latest WHERE enabled ORDER BY service_code
   """)
  List<Quote> options(long carrier, long site, LocalDate day, long actor, boolean admin);

  @Update("LOCK TABLE common_ref IN SHARE ROW EXCLUSIVE MODE")
  void lockItems();

  @Update(
      """
   UPDATE common_ref SET is_default=false,updated_by=#{actor},updated_at=now(),version=version+1
   WHERE kind=#{input.kind} AND is_default AND id<>coalesce(#{id},0)
   """)
  void clearPrevious(ItemInput input, Long id, long actor);

  @Select(
      value =
          """
   INSERT INTO common_ref(kind,ref_code,ref_name,city,enabled,is_default,created_by,updated_by)
   VALUES(#{i.kind},upper(#{i.code}),trim(#{i.name}),nullif(trim(#{i.city}),''),#{i.enabled},#{i.preferred},#{actor},#{actor})
   RETURNING id
   """,
      affectData = true)
  long create(ItemInput i, long actor);

  @Update(
      """
   UPDATE common_ref SET ref_name=trim(#{i.name}),city=nullif(trim(#{i.city}),''),enabled=#{i.enabled},
     is_default=#{i.preferred},updated_at=now(),updated_by=#{actor},version=version+1
   WHERE id=#{id} AND kind=#{i.kind} AND ref_code=upper(#{i.code}) AND version=#{i.version}
   """)
  int edit(long id, ItemInput i, long actor);

  @Select(
      """
   SELECT c.id FROM common_ref c CROSS JOIN marketplace m
   WHERE c.id=#{carrierId} AND c.enabled AND c.kind='CARRIER' AND m.id=#{marketplaceId} AND m.enabled FOR SHARE
   """)
  Long activePair(QuoteInput input);

  @Select(
      value =
          """
   INSERT INTO freight_quote(carrier_id,marketplace_id,service_code,effective_on,price_per_kg,fixed_fee,enabled,created_by,updated_by)
   VALUES (#{i.carrierId},#{i.marketplaceId},upper(trim(#{i.serviceCode})),#{i.effectiveOn},#{i.pricePerKg},#{i.fixedFee},#{i.enabled},#{actor},#{actor})
   RETURNING id
   """,
      affectData = true)
  long addQuote(QuoteInput i, long actor);

  @Update(
      """
   UPDATE freight_quote SET price_per_kg=#{i.pricePerKg},fixed_fee=#{i.fixedFee},enabled=#{i.enabled},
     updated_at=now(),updated_by=#{actor},version=version+1
   WHERE id=#{id} AND version=#{i.version} AND carrier_id=#{i.carrierId} AND marketplace_id=#{i.marketplaceId}
     AND service_code=upper(trim(#{i.serviceCode})) AND effective_on=#{i.effectiveOn}
   """)
  int editQuote(long id, QuoteInput i, long actor);

  @Insert(
      """
   INSERT INTO audit_event(actor_type,actor_id,entity_type,entity_id,action,change_set)
   VALUES('USER',#{actor},#{type},#{id},#{action},CAST(#{details} AS jsonb))
   """)
  void audit(long actor, String type, long id, String action, String details);
}
