package com.jianzhang;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.jdbc.core.JdbcTemplate;

class CatalogTest {
  private static final String SITE =
      """
      {"code":"US","name":"美国站","currency":"USD","timeZone":"America/Los_Angeles","enabled":true}
      """;
  private static final String JAPAN =
      """
      {"code":"JP","name":"日本站","currency":"JPY","timeZone":"Asia/Tokyo","enabled":true}
      """;

  private static String store(
      Integer version, boolean enabled, List<Integer> sites, int defaultSite) {
    return """
        {"code":"S1","name":"模拟店铺","enabled":%b,"fulfillment":"FBM",
         "siteIds":%s,"defaultSiteId":%d,"defaultStore":%b,"version":%s}
        """
        .formatted(enabled, sites, defaultSite, enabled, version);
  }

  private static String usSite(int version, boolean enabled) {
    return """
        {"code":"US","name":"美国站","currency":"USD","timeZone":"America/Los_Angeles",
         "version":%d,"enabled":%b}
        """
        .formatted(version, enabled);
  }

  private static final String SITES = "/api/settings/sites";
  private static final String STORES = "/api/settings/stores";

  @Test
  void verifiesSettingsAndAccess() throws Exception {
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
        admin.post(SITES, SITE.replace("America/Los_Angeles", "Invalid/Zone"), 409);
        admin.post(SITES, SITE, 200);
        admin.post(SITES, JAPAN, 200);
        admin.post(SITES, SITE.replace("\"US\"", "\"us\""), 409);
        var both = List.of(1, 2);
        var japanOnly = List.of(2);
        String create = store(null, true, both, 1);
        admin.post(STORES, store(null, true, japanOnly, 1), 409);
        admin.post(STORES, create.replace("FBM", "FBA"), 400);
        admin.post(STORES, create, 200);
        var catalog = admin.get("/api/catalog");
        assertEquals(1, catalog.get("defaultStoreId").asInt());
        assertEquals(1, catalog.get("stores").get(0).get("defaultSiteId").asInt());
        String linkQuery =
            "SELECT id FROM store_site WHERE store_id=1 AND marketplace_id=1 AND enabled";
        var original = sql.queryForObject(linkQuery, Long.class);
        admin.post(SITES + "/1", usSite(1, false), 409);
        String edit = store(1, true, both, 2);
        admin.post(STORES + "/1", edit, 200);
        admin.post(STORES + "/1", edit, 409);
        assertEquals(
            2, admin.get("/api/catalog").get("stores").get(0).get("defaultSiteId").asInt());
        admin.post(STORES + "/1", store(2, true, japanOnly, 2), 200);
        admin.post(SITES + "/1", usSite(1, false), 200);
        admin.post(STORES + "/1", store(3, true, both, 2), 409);
        assertEquals(
            1,
            sql.queryForObject("SELECT count(*) FROM store_site WHERE NOT enabled", Integer.class));
        admin.post(SITES + "/1", usSite(2, true), 200);
        admin.post(STORES + "/1", store(3, true, both, 2), 200);
        assertEquals(original, sql.queryForObject(linkQuery, Long.class));
        admin.post(STORES + "/1", store(4, false, both, 2), 200);
        assertTrue(admin.get("/api/catalog").get("defaultStoreId").isNull());
        assertEquals(
            5,
            sql.queryForObject(
                "SELECT count(*) FROM audit_event WHERE entity_type='store'", Integer.class));
        sql.update("UPDATE app_user SET role_code='OPERATOR'");
        assertTrue(admin.get("/api/catalog").get("stores").isEmpty());
        assertTrue(admin.get("/api/catalog").get("sites").isEmpty());
        admin.post(SITES, SITE, 403);
        admin.post(STORES, create, 403);
      }
    }
  }
}
