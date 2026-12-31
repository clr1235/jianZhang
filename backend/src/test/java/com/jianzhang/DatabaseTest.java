package com.jianzhang;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.core.env.StandardEnvironment;

class DatabaseTest {
  @Mapper
  interface Probe {
    @Select("SELECT current_schema()")
    String schema();

    @Select("SELECT current_setting('server_version_num')::int / 10000")
    int majorVersion();
  }

  @Test
  void upgradesEmptyDatabaseOnlyOnce() throws IOException {
    try (var database = EmbeddedPostgres.start()) {
      var first = startAndReadHistory(database);
      assertEquals(
          List.of(
              "001", "002", "003", "004", "005", "006", "007", "008", "009", "010", "011", "012",
              "013", "014", "015", "016"),
          first.stream().map(Migration::version).toList());
      assertEquals(first, startAndReadHistory(database));
    }
  }

  private record Migration(String version, java.util.Date installedOn) {}

  static StandardEnvironment isolatedEnvironment() {
    // Do not inherit real datasource or Flyway settings from the developer's machine.
    var environment = new StandardEnvironment();
    environment
        .getPropertySources()
        .remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
    environment
        .getPropertySources()
        .remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
    return environment;
  }

  private List<Migration> startAndReadHistory(EmbeddedPostgres database) {
    try (var app =
        new SpringApplicationBuilder(JianZhangApplication.class)
            .environment(isolatedEnvironment())
            .web(WebApplicationType.NONE)
            .run(
                "--spring.datasource.url=" + database.getJdbcUrl("postgres", "postgres"),
                "--spring.datasource.username=postgres",
                "--spring.datasource.password=")) {
      var probe = app.getBean(Probe.class);
      assertEquals(18, probe.majorVersion());
      assertEquals("jianzhang", probe.schema());
      var flyway = app.getBean(Flyway.class);
      flyway.validate();
      return Arrays.stream(flyway.info().applied())
          .map(info -> new Migration(info.getVersion().toString(), info.getInstalledOn()))
          .toList();
    }
  }
}
