package com.jianzhang;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.jdbc.core.JdbcTemplate;

class ProductTest {
  private static final String BASE = "/api/settings/products";
  private static final String LIST = "/api/products";
  private static final String LOOKUP = LIST + "/lookup?storeId=1&marketplaceId=1&sku=CUP";
  private static final String INPUT =
      """
    {"storeId":1,"marketplaceId":1,"name":"保温杯","enabled":true,
    "mode":"SPEC","requiredAttributes":["容量"],
    "variants":[{"sku":"CUP","enabled":true,"attributes":{"容量":"500 mL"}},
    {"sku":"LARGE","enabled":false,"attributes":{}}]}
    """;

  @Test
  void isolatesSameSkuAcrossStoresAndSites() throws Exception {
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
        String other = INPUT.replace("storeId\":1", "storeId\":2").replace("保温杯", "水杯");
        admin.post(BASE, INPUT, 200);
        admin.post(BASE, INPUT, 409);
        admin.post(BASE, other, 200);
        admin.post(
            BASE,
            INPUT.replace("marketplaceId\":1", "marketplaceId\":2").replace("保温杯", "茶杯"),
            200);
        admin.post(BASE, other.replace("marketplaceId\":1", "marketplaceId\":2"), 409);
        admin.post(BASE, INPUT.replace("500 mL", " "), 400);
        assertEquals(6, admin.get(LIST).get("total").asInt());
        assertEquals(
            1, admin.get(LIST + "?keyword=cup&mode=SPEC&size=1&page=2").get("items").size());
        assertEquals("保温杯", admin.get(LOOKUP).get(0).get("name").asString());
        assertEquals(
            "水杯",
            admin.get(LOOKUP.replace("storeId=1", "storeId=2")).get(0).get("name").asString());
        assertEquals(
            "茶杯",
            admin
                .get(LOOKUP.replace("marketplaceId=1", "marketplaceId=2"))
                .get(0)
                .get("name")
                .asString());
        String edit =
            INPUT
                .replace("storeId\":1", "storeId\":1,\"version\":1")
                .replace("\"sku\":\"CUP\"", "\"id\":1,\"sku\":\"CUP\"")
                .replace("\"sku\":\"LARGE\"", "\"id\":2,\"sku\":\"LARGE\"")
                .replace("500 mL", "600 mL");
        admin.post(BASE + "/1", edit.replace("\"id\":2", "\"id\":99"), 409);
        admin.post(BASE + "/1", edit.replace("SPEC", "BASIC"), 409);
        admin.post(BASE + "/1", edit.replace("SPEC", "UNSET"), 409);
        admin.post(BASE + "/1", edit.replace("[\"容量\"]", "[]"), 409);
        admin.post(BASE + "/1", edit.replace("[\"容量\"]", "[\"容量\",\"容量\"]"), 409);
        admin.post(BASE + "/1", edit.replace("[\"容量\"]", "[\"尺寸\"]"), 409);
        admin.post(BASE + "/1", edit.replace("\"enabled\":false", "\"enabled\":true"), 409);
        admin.post(BASE + "/1", edit, 200);
        assertEquals("容量", admin.get(LOOKUP).get(0).get("requiredAttributes").get(0).asString());
        String basic =
            edit.replace("SPEC", "BASIC")
                .replace("[\"容量\"]", "[]")
                .replace("\"version\":1", "\"version\":2");
        admin.post(BASE + "/1", basic, 200);
        assertEquals(1, admin.get(LIST + "?mode=BASIC&keyword=cup").get("total").asInt());
        assertEquals(0, admin.get(LOOKUP).get(0).get("requiredAttributes").size());
        assertEquals(
            "SPEC",
            admin.get(LOOKUP.replace("storeId=1", "storeId=2")).get(0).get("mode").asString());
        admin.post(BASE + "/1", edit, 409);
        assertEquals(
            "600 mL",
            admin.get(LOOKUP).get(0).get("variant").get("attributes").get("容量").asString());
        sql.update("UPDATE app_user SET role_code='OPERATOR'");
        admin.post(BASE, INPUT, 403);
        admin.post(BASE + "/1", basic, 403);
        assertEquals(0, admin.get(LIST).get("total").asInt());
        sql.update(
            "INSERT INTO store_access(store_id,user_id,created_by,updated_by) VALUES(1,1,1,1)");
        assertEquals(2, admin.get(LIST).get("total").asInt());
        assertEquals(1, admin.get(LIST + "/1").size());
        assertEquals(0, admin.get(LOOKUP.replace("storeId=1", "storeId=2")).size());
        sql.update("UPDATE store_site SET enabled=false WHERE marketplace_id=2");
        assertEquals(1, admin.get(LIST).get("total").asInt());
        sql.update("UPDATE product SET enabled=false WHERE id=1");
        assertEquals(0, admin.get(LOOKUP).size());
        assertEquals(0, admin.get(LIST + "/1").size());
      }
    }
  }
}
