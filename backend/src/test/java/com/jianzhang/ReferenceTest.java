package com.jianzhang;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.jdbc.core.JdbcTemplate;

class ReferenceTest {
  private static final String BASE = "/api/settings/references";
  private static final String QUOTES = BASE + "/quotes";
  private static final String ESTIMATE = "/api/references/estimate";
  private static final String ITEM =
      """
 {"kind":"CARRIER","code":"YT","name":"云途","preferred":true,"enabled":true}
 """;

  private static String quote(String date, String price, boolean enabled) {
    return """
 {"carrierId":1,"marketplaceId":1,"serviceCode":"US_STD","effectiveOn":"%s",
 "pricePerKg":"%s","fixedFee":"5","enabled":%b}
 """
        .formatted(date, price, enabled);
  }

  private static String trial(String day) {
    return """
 {"carrierId":1,"marketplaceId":1,"serviceCode":"US_STD","date":"%s","weightKg":"1.25"}
 """
        .formatted(day);
  }

  @Test
  void verifiesSelectionPricingAndAccess() throws Exception {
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
            """
 INSERT INTO marketplace(site_code,site_name,currency,time_zone,created_by,updated_by)
 VALUES ('US','美国站','USD','America/Los_Angeles',1,1),('JP','日本站','JPY','Asia/Tokyo',1,1)
 """);
        admin.post(BASE, ITEM, 200);
        admin.post(BASE, ITEM.replace("YT", "SF").replace("云途", "顺丰"), 200);
        admin.post(BASE, ITEM, 409);
        admin.post(BASE, ITEM.replace("CARRIER", "PLATFORM"), 200);
        var data = admin.get(BASE);
        assertEquals(3, data.get("items").size());
        assertEquals(
            2,
            sql.queryForObject("SELECT count(*) FROM common_ref WHERE is_default", Integer.class));
        String initial = quote("2026-01-01", "45", true);
        long platformId =
            sql.queryForObject("SELECT id FROM common_ref WHERE kind='PLATFORM'", Long.class);
        String invalidCarrier = initial.replace("\"carrierId\":1", "\"carrierId\":" + platformId);
        admin.post(QUOTES, invalidCarrier, 409);
        admin.post(QUOTES, quote("2026-01-01", "-1", true), 400);
        admin.post(QUOTES, initial, 200);
        admin.post(QUOTES, initial, 409);
        admin.post(ESTIMATE, trial("2025-12-31"), 409);
        admin.post(ESTIMATE, trial("2026-01-01").replace("US_STD", "other"), 409);
        admin.post(
            ESTIMATE, trial("2026-01-01").replace("marketplaceId\":1", "marketplaceId\":2"), 409);
        var original = admin.post(ESTIMATE, trial("2026-01-02"), 200);
        admin.post(QUOTES, quote("2026-02-01", "50", true), 200);
        assertEquals("61.2500", original.get("amount").asString());
        assertEquals(original, admin.post(ESTIMATE, trial("2026-01-02"), 200));
        assertEquals(
            "67.5000", admin.post(ESTIMATE, trial("2026-02-01"), 200).get("amount").asString());
        admin.post(QUOTES, quote("2026-03-01", "50", false), 200);
        admin.post(ESTIMATE, trial("2026-03-01"), 409);
        assertEquals(3, admin.get(BASE).get("quotes").size());
        sql.update("UPDATE app_user SET role_code='OPERATOR'");
        admin.get(BASE, 403);
        admin.post(BASE, ITEM, 403);
        admin.post(ESTIMATE, trial("2026-02-01"), 409);
        assertEquals(3, admin.get("/api/references").size());
        sql.update(
            "INSERT INTO store(store_code,store_name,created_by,updated_by) VALUES('A','一店',1,1)");
        sql.update(
            "INSERT INTO store_site(store_id,marketplace_id,is_default,created_by,updated_by) VALUES(1,1,true,1,1)");
        sql.update(
            "INSERT INTO store_access(store_id,user_id,created_by,updated_by) VALUES(1,1,1,1)");
        admin.post(ESTIMATE, trial("2026-02-01"), 200);
        sql.update("UPDATE common_ref SET enabled=false WHERE id=1");
        assertEquals(2, admin.get("/api/references").size());
        admin.post(ESTIMATE, trial("2026-02-01"), 409);
      }
    }
  }
}
