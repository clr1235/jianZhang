package com.jianzhang.auth;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
interface IdentityMapper {
  record Profile(long id, String loginName, String displayName, String roleCode) {}

  record Credential(long id, String passwordHash, String status, int authVersion) {
    @Override
    public String toString() {
      return "Credential[redacted]";
    }
  }

  @Select("SELECT NOT EXISTS (SELECT FROM app_user)")
  boolean empty();

  @Update("LOCK TABLE app_user IN SHARE ROW EXCLUSIVE MODE")
  void lockSetup();

  @Select(
      value =
          """
      WITH first_user AS (SELECT nextval(pg_get_serial_sequence('app_user','id')) AS id)
      INSERT INTO app_user(id, login_name, display_name, role_code, status, password_hash, created_by, updated_by)
      SELECT id, #{login}, '管理员', 'ADMIN', 'ACTIVE', #{hash}, id, id FROM first_user
      RETURNING id
      """,
      affectData = true)
  long createAdmin(String login, String hash);

  @Select("SELECT id, password_hash, status, auth_version FROM app_user WHERE login_name=#{login}")
  Credential find(String login);

  @Select(
      """
      SELECT id, login_name, display_name, role_code FROM app_user
      WHERE id=#{id} AND status='ACTIVE' AND auth_version=#{version}
      """)
  Profile active(long id, int version);

  @Update(
      """
      UPDATE app_user SET last_login_at=now(), updated_at=now(), updated_by=id, version=version+1
      WHERE id=#{id} AND status='ACTIVE' AND auth_version=#{version}
      """)
  int recordLogin(long id, int version);

  @Update(
      """
      UPDATE app_user SET password_hash=#{hash}, auth_version=auth_version+1,
          version=version+1, updated_at=now(), updated_by=id
      WHERE id=#{id} AND status='ACTIVE' AND auth_version=#{version}
      """)
  int changePassword(long id, int version, String hash);

  // An unsuccessful attempt targets an account but does not prove the actor's identity.
  @Insert(
      """
      INSERT INTO audit_event(actor_type, entity_type, entity_id, action)
      VALUES ('SYSTEM', 'app_user', #{id}, 'LOGIN_FAILED')
      """)
  void auditFailedLogin(long id);

  @Insert(
      """
      INSERT INTO audit_event(actor_id, actor_type, entity_type, entity_id, action)
      VALUES (#{id}, 'USER', 'app_user', #{id}, #{action})
      """)
  void audit(long id, String action);
}
