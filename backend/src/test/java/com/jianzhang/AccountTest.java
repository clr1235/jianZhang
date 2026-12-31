package com.jianzhang;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.jdbc.core.JdbcTemplate;

class AccountTest {
  private static final String BASE = "/api/settings/accounts";
  private static final String OPTIONS =
      "/api/accounts/options?storeId=1&currency=CNY&purpose=PURCHASE";
  private static final String INPUT =
      """
    {"alias":"采购卡","kind":"BANK","currency":"CNY","lastFour":"0012","openingBalance":"120.5678",
     "enabled":true,"uses":[{"storeId":1,"purpose":"PURCHASE","preferred":true},
     {"storeId":2,"purpose":"FREIGHT","preferred":false}]}
    """;

  @Test
  void checksDefaultsBalancesAndMemberScope() throws Exception {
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

      try (var admin = new AuthTest.Browser(url)) {
        String credentials =
            """
            {"login":"admin","password":"fictional-test-password"}
            """;
        admin.state();
        admin.post("setup", credentials.replace("{", "{\"secret\":\"" + secret + "\","), 204);
        admin.post("login", credentials, 204);
        admin.state();

        sql.update(
            "INSERT INTO store(store_code,store_name,created_by,updated_by) VALUES('A','一店',1,1),('B','二店',1,1)");
        admin.post(BASE, INPUT, 200);
        String second = INPUT.replace("采购卡", "备用卡");
        admin.post(BASE, second, 409);
        admin.post(BASE, second.replace("CNY", "USD"), 200);
        admin.post(BASE, second.replace("PURCHASE", "PAYOUT"), 200);
        admin.post(BASE, INPUT.replace("0012", "00123"), 400);
        admin.post(BASE, INPUT.replace("120.5678", "120.56789"), 400);
        admin.post(
            BASE,
            INPUT
                .replace("采购卡", "其他")
                .replace("storeId\":2", "storeId\":999")
                .replace("true", "false"),
            409);
        String edit = INPUT.replaceFirst("\\{", "{\"version\":1,");
        admin.post(BASE + "/1", edit.replace("CNY", "USD"), 409);
        assertEquals(3, admin.get(BASE).get("accounts").size());
        assertEquals(
            "120.5678", admin.get(BASE).get("accounts").get(0).get("openingBalance").asString());
        admin.post(BASE + "/1", edit.replace("enabled\":true", "enabled\":false"), 200);
        admin.post(BASE + "/1", edit, 409);
        assertEquals(0, admin.get(OPTIONS).size());
        admin.post(BASE, second.replace("备用卡", "新卡"), 200);
        sql.update("UPDATE app_user SET role_code='OPERATOR'");
        admin.get(BASE, 403);
        admin.post(BASE, INPUT, 403);
        assertEquals(0, admin.get(OPTIONS).size());
        sql.update(
            "INSERT INTO store_access(store_id,user_id,created_by,updated_by) VALUES(1,1,1,1)");
        var options = admin.get(OPTIONS);
        assertEquals(1, options.size());
        assertEquals(3, options.get(0).size());
        assertEquals(true, options.get(0).get("preferred").asBoolean());
        assertEquals(false, options.toString().contains("新卡"));
        assertEquals(
            0,
            admin
                .get(OPTIONS.replace("storeId=1", "storeId=2").replace("PURCHASE", "FREIGHT"))
                .size());
        sql.update("UPDATE store_access SET enabled=false");
        assertEquals(0, admin.get(OPTIONS).size());
      }
    }
  }
}
