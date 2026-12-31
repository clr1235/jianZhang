package com.jianzhang;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class AuthTest {
  private static final String LOGIN =
      """
      {"login":"admin","password":"fictional-test-password"}
      """;
  private static final String CHANGE =
      """
      {"current":"fictional-test-password","replacement":"new-test-password"}
      """;

  @Test
  void verifiesIdentityLifecycleOverHttp() throws Exception {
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
      try (var first = new Browser(url);
          var second = new Browser(url)) {
        String setup = LOGIN.replace("{", "{\"secret\":\"" + secret + "\",");
        first.post("setup", setup, 403);
        assertTrue(first.state().get("setupRequired").asBoolean());
        first.post("setup", setup.replace(secret, "wrong"), 403);
        first.post("setup", setup, 204);
        first.post("setup", setup, 403);
        first.post("login", LOGIN.replace("fictional", "incorrect"), 401);
        assertEquals(
            1,
            sql.queryForObject(
                "SELECT count(*) FROM audit_event WHERE action='LOGIN_FAILED' AND actor_id IS NULL",
                Integer.class));
        first.post("login", LOGIN, 204);
        assertEquals("ADMIN", first.state().get("user").get("roleCode").asString());
        second.state();
        second.post("login", LOGIN, 204);
        second.state();
        first.post("password", CHANGE.replace("fictional", "wrong"), 400);
        first.post("password", CHANGE, 204);
        assertTrue(second.state().get("user").isNull());
        assertTrue(first.state().get("user").isNull());
        first.post("login", LOGIN, 401);
        String updated = LOGIN.replace("fictional", "new");
        first.post("login", updated, 204);
        first.state();
        first.post("logout", "{}", 200);
        assertTrue(first.state().get("user").isNull());
        first.post("login", updated, 204);
        first.state();
        sql.update("UPDATE app_user SET status='DISABLED'");
        assertTrue(first.state().get("user").isNull());
        first.post("login", updated, 401);
        sql.update("UPDATE app_user SET status='INVITED'");
        first.post("login", updated, 401);
        assertEquals(
            1,
            sql.queryForObject(
                "SELECT count(*) FROM audit_event WHERE action='PASSWORD_CHANGED'", Integer.class));
        assertEquals(
            0,
            sql.queryForObject(
                "SELECT count(*) FROM audit_event WHERE change_set IS NOT NULL", Integer.class));
      }
    }
  }

  static class Browser implements AutoCloseable {
    private final String base;
    private final HttpClient client =
        HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
    private final JsonMapper json = JsonMapper.builder().build();
    private String csrf;

    Browser(String base) {
      this.base = base;
    }

    JsonNode state() throws Exception {
      var response =
          client.send(
              HttpRequest.newBuilder(URI.create(base + "state")).GET().build(),
              HttpResponse.BodyHandlers.ofString());
      assertEquals(200, response.statusCode());
      assertFalse(response.body().contains("password"));
      var state = json.readTree(response.body());
      csrf = state.get("csrfToken").asString();
      return state;
    }

    JsonNode get(String endpoint) throws Exception {
      return get(endpoint, 200);
    }

    JsonNode get(String endpoint, int expected) throws Exception {
      var response =
          client.send(
              HttpRequest.newBuilder(URI.create(base).resolve(endpoint)).GET().build(),
              HttpResponse.BodyHandlers.ofString());
      assertEquals(expected, response.statusCode());
      return json.readTree(response.body());
    }

    HttpResponse<String> postResponse(String endpoint, String body) throws Exception {
      return send("POST", endpoint, body);
    }

    JsonNode put(String endpoint, String body, int expected) throws Exception {
      var response = send("PUT", endpoint, body);
      assertEquals(expected, response.statusCode(), endpoint);
      return json.readTree(response.body());
    }

    private HttpResponse<String> send(String method, String endpoint, String body)
        throws Exception {
      var request =
          HttpRequest.newBuilder(URI.create(base).resolve(endpoint))
              .header("Content-Type", "application/json");
      if (csrf != null) {
        request.header("X-CSRF-TOKEN", csrf);
      }
      var response =
          client.send(
              request.method(method, HttpRequest.BodyPublishers.ofString(body)).build(),
              HttpResponse.BodyHandlers.ofString());
      return response;
    }

    JsonNode post(String endpoint, String body, int expected) throws Exception {
      var response = postResponse(endpoint, body);
      assertEquals(expected, response.statusCode(), endpoint);
      return response.body().isBlank() ? null : json.readTree(response.body());
    }

    @Override
    public void close() {
      client.close();
    }
  }
}
