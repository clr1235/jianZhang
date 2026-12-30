package com.jianzhang;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/** Runs only under -Pdeployment. The subprocess gets an isolated database and environment. */
class DeploymentIT {
  private static final String LOGIN =
      """
      {"login":"trial","password":"test-only-password"}
      """;

  @Test
  void testPackagedApplication() throws Exception {
    int port;
    try (var socket = new ServerSocket(0)) {
      port = socket.getLocalPort();
    }
    String origin = "http://127.0.0.1:" + port;
    String secret = UUID.randomUUID().toString();
    try (var db = EmbeddedPostgres.start();
        var browser = new AuthTest.Browser(origin + "/api/auth/");
        var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build()) {
      var sql = new JdbcTemplate(db.getPostgresDatabase());
      try (var app = new Trial(db, port, secret)) {
        app.awaitHome(client, origin);
        assertTrue(browser.state().get("setupRequired").asBoolean());
        browser.post("setup", LOGIN.replace("{", "{\"secret\":\"" + secret + "\","), 204);
        browser.post("login", LOGIN, 204);
        assertEquals("trial", browser.state().get("user").get("loginName").asString());
        app.reportMemory();

        // Only this disposable cluster is targeted. Do not touch any external database.
        var disconnected =
            sql.queryForList(
                """
            SELECT pg_terminate_backend(pid, 3000) FROM pg_stat_activity
            WHERE datname = current_database() AND pid <> pg_backend_pid()
              AND backend_type = 'client backend'
            """,
                Boolean.class);
        assertTrue(disconnected.contains(true));
        long started = System.nanoTime();
        awaitIdentity(client, origin, browser);
        System.out.println("Trial reconnect ms = " + elapsed(started));
      }
      try (var app = new Trial(db, port, "")) {
        app.awaitHome(client, origin);
        assertEquals("trial", browser.state().get("user").get("loginName").asString());
        assertEquals(
            1, sql.queryForObject("SELECT count(*) FROM jianzhang.app_user", Integer.class));
        assertEquals(
            1,
            sql.queryForObject(
                "SELECT count(*) FROM jianzhang.audit_event WHERE action='LOGIN'", Integer.class));
        browser.post("logout", "{}", 200);
        app.reportMemory();
      }
    }
  }

  private static void awaitIdentity(HttpClient client, String origin, AuthTest.Browser browser)
      throws Exception {
    long started = System.nanoTime();
    while (elapsed(started) < 15000) {
      if (get(client, origin + "/api/auth/state").statusCode() == 200) {
        assertEquals("trial", browser.state().get("user").get("loginName").asString());
        return;
      }
      Thread.sleep(200);
    }
    throw new IllegalStateException("Database did not reconnect");
  }

  private static long elapsed(long started) {
    return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
  }

  private static HttpResponse<String> get(HttpClient client, String url) throws Exception {
    var request =
        HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(8)).GET().build();
    return client.send(request, HttpResponse.BodyHandlers.ofString());
  }

  private static final class Trial implements AutoCloseable {
    private final Process process;
    private final long started = System.nanoTime();

    Trial(EmbeddedPostgres db, int port, String secret) throws IOException {
      var builder =
          new ProcessBuilder(
              Path.of(System.getProperty("java.home"), "bin", "java").toString(),
              "-Xms32m",
              "-Xmx192m",
              "-XX:+UseSerialGC",
              "-XX:ActiveProcessorCount=1",
              "-jar",
              "target/jianzhang.jar");
      var env = builder.environment();
      env.clear();
      env.put("PORT", String.valueOf(port));
      env.put("SERVER_ADDRESS", "127.0.0.1");
      env.put("JIANZHANG_COOKIE_SECURE", "false");
      env.put("JIANZHANG_SETUP_SECRET", secret);
      env.put("JIANZHANG_DB_URL", db.getJdbcUrl("postgres", "postgres"));
      env.put("JIANZHANG_DB_USER", "postgres");
      env.put("JIANZHANG_DB_PASSWORD", "");
      process =
          builder
              .redirectErrorStream(true)
              .redirectOutput(Path.of("target", "trial-" + port + "-" + started + ".log").toFile())
              .start();
    }

    void awaitHome(HttpClient client, String origin) throws Exception {
      while (process.isAlive() && elapsed(started) < 90000) {
        try {
          var home = get(client, origin + "/");
          assertEquals(200, get(client, origin + "/index.html").statusCode());
          assertEquals(200, home.statusCode());
          System.out.println("Trial home ms = " + elapsed(started));
          var assets = Pattern.compile("\"(/assets/[^\"]+)\"").matcher(home.body());
          int count = 0;
          while (assets.find()) {
            assertEquals(200, get(client, origin + assets.group(1)).statusCode());
            count++;
          }
          assertTrue(count >= 2);
          return;
        } catch (java.net.ConnectException unavailable) {
          Thread.sleep(100);
        }
      }
      throw new IllegalStateException("Startup failed; check target/trial-*.log");
    }

    void reportMemory() throws Exception {
      if (System.getProperty("os.name").startsWith("Windows")) {
        return;
      }
      var ps = new ProcessBuilder("ps", "-o", "rss=", "-p", String.valueOf(process.pid())).start();
      System.out.println("Trial RSS KiB = " + ps.inputReader().readLine().trim());
      assertEquals(0, ps.waitFor());
    }

    @Override
    public void close() throws InterruptedException {
      process.destroy();
      if (!process.waitFor(10, TimeUnit.SECONDS)) {
        process.destroyForcibly().waitFor();
      }
    }
  }
}
