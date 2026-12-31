package com.jianzhang.account;

import com.jianzhang.account.AccountDirectory.Account;
import com.jianzhang.account.AccountDirectory.Assignment;
import com.jianzhang.account.AccountDirectory.Input;
import com.jianzhang.account.AccountDirectory.Option;
import com.jianzhang.account.AccountDirectory.Purpose;
import com.jianzhang.account.AccountDirectory.Use;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
interface AccountMapper {
  @Select(
      """
    SELECT id,alias,kind,currency,last_four,opening_balance,enabled,version
    FROM cash_account ORDER BY enabled DESC,id
    """)
  List<Account> accounts();

  @Select(
      "SELECT account_id,store_id,purpose,is_default FROM account_use ORDER BY account_id,store_id,purpose")
  List<Assignment> assignments();

  // Never select the private alias or balance for the member picker.
  @Select(
      """
    SELECT c.id, concat(CASE c.kind WHEN 'BANK' THEN '银行卡' WHEN 'WALLET' THEN '电子钱包'
      WHEN 'CROSS_BORDER' THEN '跨境收款' ELSE '其他账户' END, ' #', c.id,
      CASE WHEN c.last_four IS NOT NULL THEN ' · ****' || c.last_four END) AS label,u.is_default
    FROM account_use u JOIN cash_account c ON c.id=u.account_id JOIN store s ON s.id=u.store_id
    WHERE s.id=#{storeId} AND s.enabled AND c.enabled AND u.currency=#{currency} AND u.purpose=#{purpose}
      AND (#{admin} OR EXISTS (SELECT FROM store_access a
        WHERE a.user_id=#{actor} AND a.store_id=s.id AND a.enabled))
    ORDER BY u.is_default DESC,c.id
    """)
  List<Option> options(long storeId, String currency, Purpose purpose, long actor, boolean admin);

  @Select(
      value =
          """
    INSERT INTO cash_account(alias,kind,currency,last_four,opening_balance,enabled,created_by,updated_by)
    VALUES(trim(#{i.alias}),#{i.kind},#{i.currency},#{i.lastFour},#{i.openingBalance},#{i.enabled},#{actor},#{actor})
    RETURNING id
    """,
      affectData = true)
  long create(Input i, long actor);

  @Update(
      """
    UPDATE cash_account SET alias=trim(#{i.alias}),kind=#{i.kind},last_four=#{i.lastFour},
      opening_balance=#{i.openingBalance},enabled=#{i.enabled},updated_by=#{actor},updated_at=now(),version=version+1
    WHERE id=#{id} AND currency=#{i.currency} AND version=#{i.version}
    """)
  int edit(long id, Input i, long actor);

  @Delete("DELETE FROM account_use WHERE account_id=#{id}")
  void clearUses(long id);

  @Insert(
      """
    INSERT INTO account_use(account_id,currency,store_id,purpose,is_default)
    SELECT #{id},#{currency},s.id,#{u.purpose},#{u.preferred} FROM store s
    WHERE s.id=#{u.storeId}
    """)
  int assign(long id, String currency, Use u);

  @Insert(
      """
    INSERT INTO audit_event(actor_type,actor_id,entity_type,entity_id,action,change_set)
    VALUES('USER',#{actor},'cash_account',#{id},#{action},CAST(#{details} AS jsonb))
    """)
  void audit(long actor, long id, String action, String details);
}
