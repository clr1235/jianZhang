package com.jianzhang;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.jdbc.core.JdbcTemplate;

class PurchaseMappingTest {
  private static final String BASE = "/api/settings/products";
  private static final String LOOKUP = "/api/products/lookup?storeId=1&marketplaceId=1&sku=CUP";
  private static final String INPUT =
      """
    {"storeId":1,"marketplaceId":1,"name":"保温杯","enabled":true,
    "mode":"SPEC","requiredAttributes":["容量"],
    "variants":[{"sku":"CUP","enabled":true,"attributes":{"容量":"500 mL"}},
    {"sku":"LARGE","enabled":false,"attributes":{}}]}
    """;

  private static final String WRITE = "/api/settings/skus/1/sources";
  private static final String READ = "/api/skus/1/sources";
  private static final String DETAILS =
      """
    {"platformId":1,"supplier":"甲厂","domesticSku":"A1","purchaseUrl":"https://example.com/item",
    "recommendedSpec":"半升","referencePrice":"20.5000","salePieces":2,"packPieces":1}
    """;

  private static String source(String details, String aliases) {
    return """
      {"details":%s,"preferred":true,"aliases":%s,"version":1}
      """
        .formatted(details, aliases);
  }

  @Test
  void scopesSourcesDefaultsAndApprovalToOneSku() throws Exception {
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
            "INSERT INTO store(store_code,store_name,created_by,updated_by) VALUES('A','甲',1,1),('B','乙',1,1)");
        sql.update(
            """
          INSERT INTO marketplace(site_code,site_name,currency,time_zone,created_by,updated_by)
          VALUES ('US','美国站','USD','America/New_York',1,1),('JP','日本站','JPY','Asia/Tokyo',1,1)
          """);
        sql.update(
            "INSERT INTO store_site(store_id,marketplace_id,created_by,updated_by) VALUES (1,1,1,1),(1,2,1,1),(2,1,1,1)");

        admin.post(BASE, INPUT, 200);
        admin.post(BASE, INPUT.replace("storeId\":1", "storeId\":2"), 200);
        sql.update(
            "INSERT INTO common_ref(kind,ref_code,ref_name,created_by,updated_by) VALUES('PLATFORM','A','平台',1,1)");
        String first =
            source(
                DETAILS,
                """
          [{"attribute":"容量","salesValue":"500 mL","domesticValue":"半升"}]
          """);
        String second = source(DETAILS.replace("甲厂", "乙厂"), "[]");
        admin.post(WRITE, first.replace("500 mL", "450 mL"), 409);
        admin.post(WRITE, first.replace("https://example.com/item", "javascript:alert(1)"), 409);
        admin.post(WRITE, first.replace("packPieces\":1", "packPieces\":0"), 400);
        admin.post(WRITE, first, 200);
        admin.post(WRITE, second, 200);
        var sources = admin.get(READ);
        assertEquals(2, sources.size());
        assertEquals("乙厂", sources.get(0).get("details").get("supplier").asString());
        assertEquals(0, sources.get(0).get("aliases").size());
        assertEquals(1, sources.get(1).get("aliases").size());
        assertEquals(false, sources.get(1).get("preferred").asBoolean());
        admin.post(WRITE + "/1", first, 409);
        assertEquals(true, admin.get(READ).get(0).get("preferred").asBoolean());
        admin.post(WRITE + "/2/disable?version=1", "{}", 200);
        sql.update("UPDATE app_user SET role_code='OPERATOR'");
        admin.post(WRITE, first, 403);
        admin.post(READ + "/suggestions", DETAILS, 409);
        sql.update(
            "INSERT INTO store_access(store_id,user_id,created_by,updated_by) VALUES(1,1,1,1)");
        admin.post(READ + "/suggestions", DETAILS.replace("甲厂", "丙厂"), 200);
        admin.post(READ.replace("/1/", "/3/") + "/suggestions", DETAILS, 409);
        assertEquals(1, admin.get(READ).size());
        assertEquals(0, admin.get(LOOKUP).get(0).get("pendingCount").asInt());
        assertEquals(1, admin.get(LOOKUP).get(0).get("sourceCount").asInt());
        sql.update("UPDATE app_user SET role_code='ADMIN'");
        assertEquals(1, admin.get(LOOKUP).get(0).get("pendingCount").asInt());
        admin.post(WRITE + "/3", source(DETAILS.replace("甲厂", "丙厂"), "[]"), 200);
        sql.update("UPDATE app_user SET role_code='OPERATOR'");
        assertEquals(2, admin.get(READ).size());
        sql.update("UPDATE common_ref SET enabled=false");
        assertEquals(0, admin.get(READ).size());
        sql.update("UPDATE common_ref SET enabled=true");
        sql.update("UPDATE store_access SET enabled=false");
        assertEquals(0, admin.get(READ).size());
      }
    }
  }
}
