package com.jianzhang;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.jdbc.core.JdbcTemplate;

class MemberTest {
  private static final String BASE = "/api/settings/members";
  private static final String LOGIN =
      """
    {"login":"chen","password":"test-operator-pass"}
    """;
  private static final String BOTH =
      """
    {"displayName":"陈晓","roleCode":"OPERATOR","grants":[{"storeId":1},{"storeId":2,"canViewProfit":true}]}
    """;
  private static final String ONE =
      """
    {"displayName":"陈晓","roleCode":"OPERATOR","grants":[{"storeId":1,"canVoid":true}]}
    """;

  private static String activation(String token) {
    return """
       {"token":"%s","password":"test-operator-pass"}
       """
        .formatted(token);
  }

  private static int version(AuthTest.Browser admin) throws Exception {
    return admin.get(BASE).get("accounts").get(1).get("version").asInt();
  }

  @Test
  void verifiesInvitationAndRevocation() throws Exception {
    String secret = UUID.randomUUID().toString();
    try (var db = EmbeddedPostgres.start();
        var app =
            new SpringApplicationBuilder(JianZhangApplication.class)
                .environment(DatabaseTest.isolatedEnvironment())
                .run(
                    "--server.port=0",
                    "--server.address=127.0.0.1",
                    "--JIANZHANG_COOKIE_SECURE=false",
                    "--JIANZHANG_SETUP_SECRET=" + secret,
                    "--spring.datasource.url=" + db.getJdbcUrl("postgres", "postgres"),
                    "--spring.datasource.username=postgres",
                    "--spring.datasource.password=")) {
      String url =
          "http://127.0.0.1:"
              + app.getEnvironment().getRequiredProperty("local.server.port")
              + "/api/auth/";
      var sql = app.getBean(JdbcTemplate.class);

      try (var admin = new AuthTest.Browser(url);
          var member = new AuthTest.Browser(url);
          var other = new AuthTest.Browser(url)) {
        String credentials =
            """
            {"login":"admin","password":"fictional-test-password"}
            """;
        admin.state();
        admin.post("setup", credentials.replace("{", "{\"secret\":\"" + secret + "\","), 204);
        admin.post("login", credentials, 204);
        admin.state();

        sql.update(
            """
          INSERT INTO store(store_code,store_name,created_by,updated_by)
          VALUES ('A','一店',1,1),('B','二店',1,1),('C','三店',1,1)
          """);
        sql.update(
            """
          INSERT INTO marketplace(site_code,site_name,currency,time_zone,created_by,updated_by)
          VALUES ('US','美国站','USD','America/Los_Angeles',1,1),('JP','日本站','JPY','Asia/Tokyo',1,1)
          """);
        sql.update(
            """
          INSERT INTO store_site(store_id,marketplace_id,is_default,created_by,updated_by)
          VALUES (1,1,true,1,1),(2,2,true,1,1),(3,2,true,1,1)
          """);
        admin.post(BASE + "/1/toggle", "{\"version\":2}", 409);
        String invitation = "{\"loginName\":\"chen\",\"details\":" + BOTH + "}";
        String token = admin.post(BASE, invitation, 200).get("token").asString();
        member.state();
        member.post("login", LOGIN, 401);
        String next =
            admin.post(BASE + "/2/reissue", "{\"version\":1}", 200).get("token").asString();
        member.post("activate", activation(token), 409);
        sql.update(
            "UPDATE user_invite SET created_at=now()-interval '2 days',expires_at=now()-interval '1 day' WHERE revoked_at IS NULL");
        member.post("activate", activation(next), 409);
        String valid =
            admin.post(BASE + "/2/reissue", "{\"version\":2}", 200).get("token").asString();
        member.post("activate", activation(valid), 200);
        member.post("activate", activation(valid), 409);
        member.post("login", LOGIN, 204);
        member.state();
        member.get(BASE, 403);
        member.get(BASE + "/history", 403);
        member.post(BASE, invitation, 403);
        var first = member.get("/api/catalog");
        assertEquals(2, first.get("stores").size());
        assertEquals(2, first.get("sites").size());
        var list = admin.get(BASE);
        assertFalse(list.toString().contains(valid));
        assertFalse(list.get("assignments").get(0).get("canViewProfit").asBoolean());
        assertTrue(list.get("assignments").get(1).get("canViewProfit").asBoolean());
        assertFalse(list.get("assignments").get(1).get("canExport").asBoolean());

        String inviteOther = invitation.replace("chen", "zhou").replace("陈晓", "周宁");
        String tokenOther = admin.post(BASE, inviteOther, 200).get("token").asString();
        other.state();
        other.post("activate", activation(tokenOther), 200);
        other.post("login", LOGIN.replace("chen", "zhou"), 204);
        other.state();
        sql.update("UPDATE app_user SET default_store_id=2 WHERE login_name='chen'");
        String update = "{\"version\":" + version(admin) + ",\"details\":" + ONE + "}";
        admin.post(BASE + "/2", update, 200);
        admin.post(BASE + "/2", update, 409);
        member.get("/api/catalog", 401);
        member.post("password", "{}", 403);
        member.state();
        member.post("login", LOGIN, 204);
        member.state();
        var after = member.get("/api/catalog");
        assertEquals(1, after.get("stores").size());
        assertEquals(1, after.get("sites").size());
        assertEquals(1, after.get("stores").get(0).get("id").asInt());
        assertTrue(after.get("defaultStoreId").isNull());
        assertEquals(2, other.get("/api/catalog").get("stores").size());
        admin.post(BASE + "/2/toggle", "{\"version\":" + version(admin) + "}", 200);
        member.get("/api/catalog", 401);
        member.state();
        member.post("login", LOGIN, 401);
        var history = admin.get(BASE + "/history");
        assertTrue(history.toString().contains("REVOKE"));
        assertFalse(history.toString().contains(valid));
        assertEquals(
            1,
            sql.queryForObject(
                "SELECT count(*) FROM store_access WHERE NOT enabled", Integer.class));
      }
    }
  }
}
