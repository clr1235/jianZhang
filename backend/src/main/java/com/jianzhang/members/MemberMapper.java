package com.jianzhang.members;

import com.jianzhang.members.Members.Account;
import com.jianzhang.members.Members.Assignment;
import com.jianzhang.members.Members.Edit;
import com.jianzhang.members.Members.Event;
import com.jianzhang.members.Members.Grant;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
interface MemberMapper {
  @Update("LOCK TABLE store_site, store_access IN SHARE ROW EXCLUSIVE MODE")
  void lockAdministration();

  @Select(
      """
    SELECT u.id,u.login_name,u.display_name,u.role_code,u.status,u.version,u.last_login_at,i.expires_at
    FROM app_user u LEFT JOIN user_invite i ON i.user_id=u.id AND i.used_at IS NULL AND i.revoked_at IS NULL
    ORDER BY u.id
    """)
  List<Account> accounts();

  @Select(
      """
    SELECT user_id,store_id,can_view_profit,can_export,can_void
    FROM store_access WHERE enabled ORDER BY user_id,store_id
    """)
  List<Assignment> assignments();

  record Target(String roleCode, String status, int version, boolean activated) {}

  @Select(
      "SELECT role_code,status,version,password_hash IS NOT NULL FROM app_user WHERE id=#{id} FOR UPDATE")
  Target lock(long id);

  @Select("SELECT id FROM store WHERE enabled FOR SHARE")
  List<Long> available();

  @Select(
      value =
          """
    INSERT INTO app_user(login_name,display_name,role_code,status,created_by,updated_by)
    VALUES (#{login},trim(#{edit.displayName}),#{edit.roleCode},'INVITED',#{actor},#{actor}) RETURNING id
    """,
      affectData = true)
  long create(String login, Edit edit, long actor);

  @Update(
      """
    UPDATE app_user SET display_name=trim(#{edit.displayName}),role_code=#{edit.roleCode},
      default_store_id=CASE WHEN #{edit.roleCode}='ADMIN' OR EXISTS (
        SELECT FROM store_access WHERE user_id=#{id} AND store_id=app_user.default_store_id AND enabled
      ) THEN default_store_id END,
      auth_version=auth_version+1,version=version+1,updated_by=#{actor},updated_at=now()
    WHERE id=#{id}
    """)
  void edit(long id, Edit edit, long actor);

  @Update(
      """
    UPDATE app_user SET status=#{status}, auth_version=auth_version+1,version=version+1,
      updated_at=now(),updated_by=#{actor} WHERE id=#{id}
    """)
  void status(long id, String status, long actor);

  @Insert(
      """
    INSERT INTO store_access(user_id,store_id,can_view_profit,can_export,can_void,created_by,updated_by)
    VALUES (#{id},#{grant.storeId},#{grant.canViewProfit},#{grant.canExport},#{grant.canVoid},#{actor},#{actor})
    ON CONFLICT(user_id,store_id) DO UPDATE SET enabled=true,can_view_profit=excluded.can_view_profit,
      can_export=excluded.can_export,can_void=excluded.can_void,updated_by=#{actor},updated_at=now(),
      version=store_access.version+1
    """)
  void grant(long id, Grant grant, long actor);

  @Update(
      """
    UPDATE store_access SET enabled=false,can_view_profit=false,can_export=false,can_void=false,
      updated_by=#{actor},updated_at=now(),version=version+1 WHERE user_id=#{id} AND store_id=#{store}
    """)
  void revoke(long id, long store, long actor);

  @Update(
      """
    UPDATE user_invite SET revoked_at=now(),updated_at=now(),updated_by=#{actor},version=version+1
    WHERE user_id=#{id} AND revoked_at IS NULL AND used_at IS NULL
    """)
  void cancel(long id, long actor);

  @Select(
      value =
          """
    INSERT INTO user_invite(user_id,token_hash,expires_at,created_by,updated_by)
    VALUES (#{id},#{digest},now()+interval '24 hours',#{actor},#{actor}) RETURNING expires_at
    """,
      affectData = true)
  Instant issue(long id, String digest, long actor);

  @Select(
      """
    SELECT u.id FROM app_user u JOIN user_invite i ON i.user_id=u.id
    WHERE u.status='INVITED' AND i.token_hash=#{digest} AND i.used_at IS NULL
      AND i.revoked_at IS NULL AND i.expires_at>clock_timestamp() FOR UPDATE OF u
    """)
  Long lockInvited(String digest);

  @Update(
      """
    UPDATE user_invite SET used_at=now(),updated_at=now(),updated_by=#{id},version=version+1
    WHERE user_id=#{id} AND token_hash=#{digest} AND used_at IS NULL
      AND revoked_at IS NULL AND expires_at>clock_timestamp()
    """)
  int consume(long id, String digest);

  @Update(
      """
    UPDATE app_user SET status='ACTIVE',password_hash=#{hash},version=version+1,auth_version=auth_version+1,
      updated_at=now(),updated_by=id WHERE id=#{id} AND status='INVITED'
    """)
  int activate(long id, String hash);

  @Insert(
      """
    INSERT INTO audit_event(actor_id,actor_type,store_id,entity_type,entity_id,action,change_set,request_id)
    VALUES (#{actor},'USER',#{store},'member',#{id},#{action},CAST(#{changes} AS jsonb),#{request})
    """)
  void audit(long actor, long id, Long store, String action, String changes, UUID request);

  @Select(
      """
    SELECT e.occurred_at,a.display_name AS actor,u.display_name AS member,e.action,s.store_name,e.change_set::text
    FROM audit_event e JOIN app_user a ON a.id=e.actor_id JOIN app_user u ON u.id=e.entity_id
    LEFT JOIN store s ON s.id=e.store_id
    WHERE e.entity_type='member' ORDER BY e.id DESC LIMIT #{limit} OFFSET #{offset}
    """)
  List<Event> history(int limit, long offset);

  @Select("SELECT count(*) FROM audit_event WHERE entity_type='member'")
  long countHistory();
}
