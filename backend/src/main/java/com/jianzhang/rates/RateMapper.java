package com.jianzhang.rates;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
interface RateMapper {
  record Entry(
      String currency,
      LocalDate effectiveOn,
      BigDecimal rateToCny,
      String note,
      int version,
      String operator) {}

  @Select(
      """
   SELECT r.currency,r.effective_on,r.rate_to_cny,r.note,r.version,u.display_name
   FROM fx_rate r JOIN app_user u ON u.id=r.updated_by
   ORDER BY r.currency,r.effective_on DESC
   """)
  List<Entry> history();

  @Select(
      """
   SELECT currency,effective_on,rate_to_cny FROM fx_rate
   WHERE currency=#{currency} AND effective_on<=#{date}
   ORDER BY effective_on DESC LIMIT 1
   """)
  RateService.Snapshot lookup(String currency, LocalDate date);

  @Select(
      value =
          """
   INSERT INTO fx_rate(currency,effective_on,rate_to_cny,note,created_by,updated_by)
   VALUES (#{input.currency},#{input.effectiveOn},#{input.rateToCny},#{input.note},#{actor},#{actor})
   ON CONFLICT(currency,effective_on) DO NOTHING RETURNING id
   """,
      affectData = true)
  Long add(RateInput input, long actor);

  @Select(
      value =
          """
   UPDATE fx_rate SET rate_to_cny=#{input.rateToCny},note=#{input.note},version=version+1,
     updated_by=#{actor},updated_at=now()
   WHERE currency=#{input.currency} AND effective_on=#{input.effectiveOn} AND version=#{input.version}
   RETURNING id
   """,
      affectData = true)
  Long correct(RateInput input, long actor);

  @Insert(
      """
   INSERT INTO audit_event(actor_type,actor_id,entity_type,entity_id,action,change_set)
   SELECT 'USER',updated_by,'fx_rate',id,#{action},
     jsonb_build_object('currency',currency,'effectiveOn',effective_on,'rateToCny',rate_to_cny::text,'version',version)
   FROM fx_rate WHERE id=#{id}
   """)
  void audit(long id, String action);
}
