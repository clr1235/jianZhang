package com.jianzhang;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.jdbc.core.JdbcTemplate;

class SalesOrderTest {
  private static final String BASE = "/api/settings/products";
  private static final String INPUT =
      """
    {"storeId":1,"marketplaceId":1,"name":"保温杯","enabled":true,
    "mode":"SPEC","requiredAttributes":["容量"],
    "variants":[{"sku":"CUP","enabled":true,"attributes":{"容量":"500 mL"}},
    {"sku":"LARGE","enabled":false,"attributes":{}}]}
    """;

  private static final String WRITE = "/api/settings/skus/1/sources";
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

  private static final String ORDERS = "/api/sales-orders";
  private static final String ORDER =
      """
    {"storeId":1,"marketplaceId":1,"orderNo":"113-4826190-7352104","orderedOn":"2026-01-05",
    "platformFee":"7.50","items":[
    {"name":"滤勺","mode":"BASIC","attributes":{},"requiredAttributes":[],"quantity":2,
    "lineTotal":"10.10","salePieces":1,"packPieces":1},
    {"skuId":1,"sku":"CUP","name":"保温杯","mode":"SPEC","requiredAttributes":["容量"],
    "attributes":{"容量":"500 mL"},"quantity":1,"lineTotal":"39.90","salePieces":2,"packPieces":1}]}
    """;

  @FunctionalInterface
  private interface Scenario {
    void run(String url, JdbcTemplate sql, AuthTest.Browser admin, String credentials)
        throws Exception;
  }

  private void withStore(Scenario scenario) throws Exception {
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

        admin.post(WRITE, source(DETAILS, "[]"), 200);
        sql.update(
            """
          INSERT INTO fx_rate(currency,effective_on,rate_to_cny,created_by,updated_by)
          VALUES('USD','2026-01-01',7.2,1,1),('USD','2026-01-10',7.3,1,1)
          """);
        scenario.run(url, sql, admin, credentials);
      }
    }
  }

  @Test
  void freezesItemsAndRestrictsCreation() throws Exception {
    withStore(this::checkCreation);
  }

  private void checkCreation(
      String url, JdbcTemplate sql, AuthTest.Browser admin, String credentials) throws Exception {

    sql.update(
        """
          INSERT INTO app_user(login_name,display_name,role_code,status,password_hash,created_by,updated_by)
          SELECT 'staff','成员','OPERATOR','ACTIVE',password_hash,1,1 FROM app_user WHERE id=1
          """);
    try (var staff = new AuthTest.Browser(url)) {
      staff.state();
      staff.post("login", credentials.replace("admin", "staff"), 204);
      staff.state();
      staff.post(ORDERS, ORDER, 403);
      sql.update(
          "INSERT INTO store_access(store_id,user_id,created_by,updated_by) VALUES(1,2,1,1)");
      String scope = "?storeId=1&marketplaceId=1";
      assertEquals(
          2, staff.get(ORDERS + "/sku" + scope + "&sku=CUP").get(0).get("salePieces").asInt());
      staff.get(ORDERS + "/sku" + scope + "&sku=LARGE", 409);
      staff.get(ORDERS + "/exchange?storeId=2&marketplaceId=1&date=2026-01-05", 403);
      staff.post(ORDERS, ORDER.replace("SPEC", "BASIC"), 409);
      staff.post(ORDERS, ORDER.replace("保温杯", "改名"), 409);
      staff.post(ORDERS, ORDER.replace("CUP", ""), 409);
      staff.post(ORDERS, ORDER.replace("\"skuId\":1,", ""), 409);
      staff.post(ORDERS, ORDER.replace("10.10", "-1"), 400);
      assertEquals(0, sql.queryForObject("SELECT count(*) FROM sales_order", Integer.class));
      staff.post(ORDERS, ORDER.replace("{\"storeId", "{\"createdBy\":1,\"storeId"), 400);
      var saved = staff.post(ORDERS, ORDER, 201);
      assertEquals("50.00", saved.get("salesTotal").asString());
      assertEquals(2, sql.queryForObject("SELECT created_by FROM sales_order", Integer.class));
      assertEquals(2, sql.queryForObject("SELECT count(*) FROM sales_item", Integer.class));
      race(admin, staff);
      sql.update("UPDATE fx_rate SET rate_to_cny=8");
      sql.update("UPDATE purchase_mapping SET sale_pieces=3");
      sql.update("UPDATE product_sku SET attributes='{}'");
      sql.update("UPDATE product SET check_mode='BASIC',required_attributes='[]'");
      assertEquals(
          2,
          sql.queryForObject(
              """
              SELECT count(*) FROM sales_item i JOIN sales_order o ON o.id=i.order_id
              WHERE i.sale_pieces=2 AND i.attributes->>'容量'='500 mL' AND i.check_mode='SPEC'
                AND i.required_attributes->>0='容量' AND o.rate_to_cny=7.2
              """,
              Integer.class));
      String temporary =
          ORDER.replace("marketplaceId\":1", "marketplaceId\":2").replace("\"skuId\":1,", "");
      staff.post(ORDERS, temporary, 201);
      assertEquals(
          1,
          sql.queryForObject(
              "SELECT count(*) FROM sales_order WHERE rate_to_cny IS NULL AND currency='JPY'",
              Integer.class));
      sql.update("UPDATE store_access SET enabled=false");
      staff.post(ORDERS, ORDER, 403);
    }
  }

  @Test
  void protectsSharedStoreEditsAndHistory() throws Exception {
    withStore(this::checkEdits);
  }

  private void checkEdits(String url, JdbcTemplate sql, AuthTest.Browser admin, String credentials)
      throws Exception {
    for (String login : List.of("chen", "zhou")) {
      sql.update(
          """
            INSERT INTO app_user(login_name,display_name,role_code,status,password_hash,created_by,updated_by)
            SELECT ?,?,'OPERATOR','ACTIVE',password_hash,1,1 FROM app_user WHERE id=1
            """,
          login,
          login);
    }
    sql.update(
        "INSERT INTO store_access(store_id,user_id,created_by,updated_by) VALUES(1,2,1,1),(1,3,1,1)");
    try (var chen = new AuthTest.Browser(url);
        var zhou = new AuthTest.Browser(url)) {
      for (var browser : List.of(chen, zhou)) {
        browser.state();
        browser.post("login", credentials.replace("admin", browser == chen ? "chen" : "zhou"), 204);
        browser.state();
        for (int i = 1; i <= 2; i++) {
          browser.post(
              ORDERS, ORDER.replace("7352104", (browser == chen ? "111111" : "222222") + i), 201);
        }
        assertEquals(2, browser.get(ORDERS).get("total").asInt());
      }
      assertEquals(4, admin.get(ORDERS).get("total").asInt());
      assertEquals(
          2,
          admin
              .get(ORDERS + "?creator=2&storeId=1&marketplaceId=1&keyword=CUP&size=1")
              .get("total")
              .asInt());
      assertEquals(0, admin.get(ORDERS + "?start=2026-01-06").get("total").asInt());
      assertEquals(0, admin.get(ORDERS + "?status=MISSING_FEE").get("total").asInt());
      assertEquals(2, admin.get(ORDERS + "/creators").size());
      chen.get(ORDERS + "/creators", 403);
      assertEquals(0, zhou.get(ORDERS + "?keyword=1111111").get("total").asInt());
      String url1 = ORDERS + "/1";
      assertEquals(zhou.get(ORDERS + "/999", 404), zhou.get(url1, 404));
      String edit =
          "{\"version\":1,\"order\":"
              + ORDER
                  .replace("7352104", "1111111")
                  .replace("{\"name\"", "{\"lineId\":1,\"name\"")
                  .replace("{\"skuId\"", "{\"lineId\":2,\"skuId\"")
                  .replace("39.90", "42.00")
              + "}";
      zhou.put(url1, edit, 404);
      chen.put(url1, edit.replace("SPEC", "BASIC"), 409);
      chen.put(url1, edit.replace("1111111", "2222221"), 409);
      sql.update("UPDATE fx_rate SET rate_to_cny=9");
      sql.update("UPDATE product_sku SET attributes='{}'");
      var result = admin.put(url1, edit, 200);
      assertEquals("7.2000000000", result.get("header").get("rateToCny").asString());
      assertEquals(2, result.get("history").size());
      assertEquals("ORDER_STALE", chen.put(url1, edit, 409).get("code").asString());
      assertEquals(
          2, sql.queryForObject("SELECT created_by FROM sales_order WHERE id=1", Integer.class));
      assertEquals(
          1, sql.queryForObject("SELECT updated_by FROM sales_order WHERE id=1", Integer.class));
      chen.put(url1, edit.replace("version\":1", "version\":2").replace("42.00", "43.00"), 200);
      sql.update("UPDATE store_access SET enabled=false WHERE user_id=2");
      chen.get(url1, 404);
      chen.put(url1, edit, 404);
      assertEquals(0, chen.get(ORDERS).get("total").asInt());
      assertEquals(3, admin.get(url1).get("history").size());
    }
  }

  @Test
  void linksPurchasesWithoutCopyingCosts() throws Exception {
    withStore(this::checkPurchases);
  }

  private void checkPurchases(
      String url, JdbcTemplate sql, AuthTest.Browser admin, String credentials) throws Exception {
    String api = "/api/purchases";
    String input =
        """
      {"storeId":1,"purchaseNo":"P01","purchasedOn":"2026-01-03","total":"35.50",
       "items":[{"name":"杯","actualSpec":"灰","quantity":2},{"name":"滤勺","quantity":1}]}
      """;
    sql.update(
        """
        INSERT INTO app_user(login_name,display_name,role_code,status,password_hash,created_by,updated_by)
        SELECT 'staff','成员','OPERATOR','ACTIVE',password_hash,1,1 FROM app_user WHERE id=1
        """);
    sql.update("INSERT INTO store_access(store_id,user_id,created_by,updated_by) VALUES(1,2,1,1)");
    try (var staff = new AuthTest.Browser(url)) {
      staff.state();
      staff.post("login", credentials.replace("admin", "staff"), 204);
      staff.state();
      staff.post(ORDERS, ORDER, 201);
      admin.post(ORDERS, ORDER.replace("7352104", "7352105"), 201);
      staff.post(api, input, 201);
      admin.post(api, input.replace("P01", "P02"), 201);
      assertEquals(1, staff.get(api + "?unlinked=true").get("total").asInt());
      staff.get(api + "/2", 404);
      String link = "{\"version\":1,\"salesOrderId\":1}";
      staff.post(api + "/2/link", link, 404);
      staff.post(api + "/1/link", link.replace("Id\":1", "Id\":2"), 404);
      staff.post(api + "/1/link", link, 204);
      admin.post(api + "/2/link", link, 409);
      admin.post(api + "/1/link", link.replace("version\":1", "version\":2"), 409);
      assertEquals(2, staff.get(api + "/1").get("items").size());
      assertEquals(2, sql.queryForObject("SELECT count(*) FROM purchase_order", Integer.class));
      assertEquals(1, staff.get(ORDERS + "?status=PURCHASED").get("total").asInt());
      String edit =
          input
              .replace(
                  "\"storeId\"",
                  "\"version\":2,\"salesOrderId\":1,\"goods\":\"30\",\"freight\":\"5.50\",\"storeId\"")
              .replace("\"name\":\"杯\"", "\"id\":1,\"salesItemId\":2,\"name\":\"杯\"")
              .replace("\"name\":\"滤勺\"", "\"id\":2,\"name\":\"滤勺\"");
      staff.put(api + "/1", edit.replace("5.50\",\"storeId", "6.50\",\"storeId"), 409);
      staff.put(api + "/1", edit.replace("salesItemId\":2", "salesItemId\":3"), 409);
      staff.put(api + "/1", edit, 200);
      staff.post(api + "/1/link", "{\"version\":3}", 204);
      var original = staff.get(api + "/1");
      assertEquals(true, original.get("items").get(0).get("salesItemId").isNull());
      assertEquals("35.5000", original.get("header").get("total").asString());
      admin.post(api + "/2/link", link, 204);
      staff.post(api + "/2/link", "{\"version\":2}", 404);
      sql.update("UPDATE store_access SET enabled=false");
      staff.get(api + "/1", 404);
      staff.get(api + "/2", 404);
      admin.post(api, input.replace("storeId\":1", "storeId\":2").replace("P01", "P03"), 201);
      admin.post(api + "/3/link", link, 404);
    }
  }

  @Test
  void pasteHistoryAndRetryRespectPurchaseScope() throws Exception {
    withStore(this::checkPaste);
  }

  private void checkPaste(String url, JdbcTemplate sql, AuthTest.Browser admin, String credentials)
      throws Exception {
    String api = "/api/purchases";
    var preview =
        admin.post(
            api + "/preview", "{\"text\":\"桌布 140 × 180 / 140 × 200 cm 数量2\\n滤纸 数量1\"}", 200);
    assertEquals(2, preview.size());
    assertEquals("REVIEW", preview.get(0).get("status").asString());
    assertEquals(2, preview.get(0).get("sizes").size());
    assertEquals("", preview.get(0).get("actualSpec").asString());
    admin.post(api + "/preview", "{\"text\":\"收件人 张某 13800000000\"}", 409);
    String input =
        """
      {"storeId":1,"purchasedOn":"2026-01-02","total":"10",
       "items":[{"name":"桌布","quantity":2,"actualSpec":"140 × 180 cm","reason":"供应商确认"}],
       "sources":[{"index":0,"batchId":"99999999-1111-2222-3333-123456789abc","segment":1,"action":"ADD","raw":"桌布 140 × 180 数量2"}]}
      """;
    sql.update(
        """
        INSERT INTO app_user(login_name,display_name,role_code,status,password_hash,created_by,updated_by)
        SELECT 'staff','成员','OPERATOR','ACTIVE',password_hash,1,1 FROM app_user WHERE id=1
        """);
    sql.update("INSERT INTO store_access(store_id,user_id,created_by,updated_by) VALUES(1,2,1,1)");
    try (var staff = new AuthTest.Browser(url)) {
      staff.state();
      staff.post("login", credentials.replace("admin", "staff"), 204);
      staff.state();
      staff.post(api, input.replace("180 cm", "180"), 409);
      staff.post(api, input.replace("供应商确认", ""), 409);
      var result = staff.post(api, input, 201);
      long id = result.get("header").get("id").asLong();
      String path = api + "/" + id;
      assertEquals(id, staff.post(api, input, 201).get("header").get("id").asLong());
      assertEquals(1, staff.get(api).get("total").asInt());
      assertEquals("桌布 140 × 180 数量2", admin.get(path).get("history").get(0).get("raw").asString());
      long row = result.get("items").get(0).get("id").asLong();
      String edit =
          """
        {"version":1,"storeId":1,"purchasedOn":"2026-01-02","total":"10",
        "items":[{"id":%d,"name":"桌布","quantity":1,"actualSpec":"140 × 180 cm","reason":"少发"}]}
        """
              .formatted(row);
      staff.put(path, edit.replace("少发", ""), 409);
      staff.put(path, edit, 200);
      String replacement =
          input
              .replace("\"storeId\"", "\"version\":2,\"storeId\"")
              .replace("ADD", "REPLACE")
              .replace("99999999", "88888888")
              .replace("180", "200");
      staff.put(path, replacement, 200);
      var detail = staff.put(path, replacement, 200);
      assertEquals(1, detail.get("items").size());
      var history = detail.get("history");
      assertEquals(4, history.size());
      assertEquals(2, history.get(0).get("initialQuantity").asInt());
      assertEquals("少发", history.get(1).get("reason").asString());
      assertEquals("REMOVE", history.get(3).get("action").asString());
      admin.post(api, input.replace("99999999", "77777777"), 201);
      assertEquals(1, staff.get(api).get("total").asInt());
      staff.get(api + "/" + admin.get(api).get("items").get(0).get("id").asLong(), 404);
      sql.update("UPDATE store_access SET enabled=false");
      staff.get(path, 404);
      staff.post(api, input, 404);
    }
  }

  @Test
  void checksOnlyCurrentLinesAndKeepsOriginalDecisions() throws Exception {
    withStore(this::checkSpecifications);
  }

  private void checkSpecifications(
      String url, JdbcTemplate sql, AuthTest.Browser admin, String credentials) throws Exception {
    admin.post(ORDERS, ORDER, 201);
    admin.post(
        "/api/purchases",
        """
      {"storeId":1,"salesOrderId":1,"platformId":1,"total":"50","purchasedOn":"2026-01-06",
      "items":[{"salesItemId":1,"name":"滤勺","quantity":1},
      {"salesItemId":2,"name":"杯","quantity":1,"actualSpec":"0.5 L"},
      {"salesItemId":2,"name":"杯","quantity":1,"actualSpec":"499.9 mL"}]}
      """,
        201);
    String path = "/api/purchases/1/spec-checks/";
    String basic =
        """
      {"orderVersion":1,"purchaseVersion":1,"items":[{"itemId":1,"verified":true,"packPieces":2}],"tolerances":{}}
      """;
    assertEquals(
        "PASS", admin.post(path + "1", basic, 200).get("snapshot").get("result").asString());
    assertEquals(
        "REVIEW",
        admin
            .post(path + "1", basic.replace("true", "false"), 200)
            .get("snapshot")
            .get("result")
            .asString());
    admin.post(path + "2", basic, 409);
    admin.get(path + "3", 404);
    String cup =
        """
      {"orderVersion":1,"purchaseVersion":1,"items":[
      {"itemId":2,"verified":true,"packPieces":1,"sourceId":1,"sourceVersion":1},
      {"itemId":3,"verified":true,"packPieces":1}],"tolerances":{}}
      """;
    admin.post(path + "2", cup.replace("sourceId\":1", "sourceId\":2"), 409);
    admin.post(path + "2", cup.replace("purchaseVersion\":1", "purchaseVersion\":2"), 409);
    var first = admin.post(path + "2", cup, 200).get("snapshot");
    assertEquals("PASS", first.get("quantity").get("result").asString());
    assertEquals("MISMATCH", first.get("result").asString());
    var allowed = cup.replace("{}", "{\"容量\":\"0.1\"}");
    assertEquals(
        "PASS", admin.post(path + "2", allowed, 200).get("snapshot").get("result").asString());
    var history = admin.get(path + "2").get("history");
    assertEquals(2, history.size());
    assertEquals("MISMATCH", history.get(1).get("snapshot").get("result").asString());
    sql.update(
        """
        INSERT INTO app_user(login_name,display_name,role_code,status,password_hash,created_by,updated_by)
        SELECT 'staff','成员','OPERATOR','ACTIVE',password_hash,1,1 FROM app_user WHERE id=1
        """);
    sql.update("INSERT INTO store_access(store_id,user_id,created_by,updated_by) VALUES(1,2,1,1)");
    try (var staff = new AuthTest.Browser(url)) {
      staff.state();
      staff.post("login", credentials.replace("admin", "staff"), 204);
      staff.state();
      staff.get(path + "2", 404);
      staff.post(path + "2", cup, 404);
      sql.update("UPDATE sales_order SET created_by=2");
      staff.post(path + "2", allowed, 409);
      staff.post(path + "2", cup, 200);
      sql.update("UPDATE store_access SET enabled=false");
      staff.get(path + "2", 404);
    }
  }

  private void race(AuthTest.Browser admin, AuthTest.Browser staff) throws Exception {
    String order = ORDER.replace("7352104", "7352105");
    var barrier = new CyclicBarrier(2);
    try (var workers = Executors.newFixedThreadPool(2)) {
      var a =
          workers.submit(
              () -> {
                barrier.await();
                return admin.postResponse(ORDERS, order);
              });
      var b =
          workers.submit(
              () -> {
                barrier.await();
                return staff.postResponse(ORDERS, order);
              });
      var left = a.get();
      var right = b.get();
      assertEquals(Set.of(201, 409), Set.of(left.statusCode(), right.statusCode()));
      var rejected = left.statusCode() == 409 ? left : right;
      assertEquals(false, rejected.body().contains("7352105"));
      assertEquals(true, rejected.body().contains("联系管理员"));
    }
  }
}
