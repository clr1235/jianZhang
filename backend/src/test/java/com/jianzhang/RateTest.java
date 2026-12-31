package com.jianzhang;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jianzhang.rates.RateService;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.jdbc.core.JdbcTemplate;

class RateTest {
  private static final String BASE = "/api/settings/rates";

  private static String rate(String code, String day, String value, Integer version) {
    return """
    {"currency":"%s","effectiveOn":"%s","rateToCny":"%s","version":%s,"note":"手动校准"}
    """
        .formatted(code, day, value, version);
  }

  @Test
  void resolvesByCurrencyAndBusinessDate() throws Exception {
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

        var rates = app.getBean(RateService.class);
        var day = LocalDate.parse("2026-04-15");
        assertTrue(rates.resolve("EUR", day).isEmpty());
        assertEquals("1", rates.resolve("CNY", day).orElseThrow().rateToCny().toPlainString());
        admin.post(BASE, rate("CNY", "2026-04-01", "1", null), 400);
        admin.post(BASE, rate("EUR", "2026-04-01", "0", null), 400);
        admin.post(BASE, rate("EUR", "2026-04-01", "1.00000000001", null), 400);
        var first = rate("EUR", "2026-04-01", "7.1234567891", null);
        admin.post(BASE, first, 204);
        admin.post(BASE, first, 409);
        admin.post(BASE, rate("EUR", "2026-05-01", "8", null), 204);
        assertTrue(rates.resolve("EUR", day.minusMonths(1)).isEmpty());
        var snapshot = rates.resolve("EUR", day).orElseThrow();
        assertEquals("7.1234567891", snapshot.rateToCny().toPlainString());
        var correction = rate("EUR", "2026-04-01", "7.5", 1);
        admin.post(BASE, correction, 204);
        admin.post(BASE, correction, 409);
        assertEquals("7.1234567891", snapshot.rateToCny().toPlainString());
        assertEquals(
            "7.5000000000",
            admin.get(BASE + "/lookup?currency=EUR&date=2026-04-01").get("rateToCny").asString());
        assertEquals(
            "8.0000000000",
            rates.resolve("EUR", day.plusMonths(1)).orElseThrow().rateToCny().toPlainString());
        assertEquals(2, admin.get(BASE).size());
        assertEquals(
            3,
            sql.queryForObject(
                "SELECT count(*) FROM audit_event WHERE entity_type='fx_rate'", Integer.class));
        sql.update("UPDATE app_user SET role_code='OPERATOR'");
        admin.get(BASE, 403);
        admin.post(BASE, first, 403);
      }
    }
  }
}
