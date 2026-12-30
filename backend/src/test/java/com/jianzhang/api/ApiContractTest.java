package com.jianzhang.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(ApiContractTest.Probe.class)
@Import({DecimalJson.class, ApiContractTest.Probe.class})
class ApiContractTest {
  @Autowired MockMvc mvc;

  record Sample(
      @Digits(integer = 15, fraction = 4) BigDecimal amount,
      @Digits(integer = 10, fraction = 10) BigDecimal rate,
      LocalDate date,
      Instant time) {}

  @RestController
  static class Probe {
    @PostMapping("/probe")
    Sample echo(@Valid @RequestBody Sample input) {
      return input;
    }

    @GetMapping("/probe")
    PageResult<Long> page(@Valid @ModelAttribute PageQuery query) {
      return PageResult.of(List.of(query.offset()), 100, query);
    }
  }

  @Test
  void retainsDecimalPrecisionAndIsoDates() throws Exception {
    mvc.perform(
            post("/probe")
                .contentType("application/json")
                .content(
                    """
        {"amount":"123456789012345.6789","rate":"0.0000000001",
         "date":"2026-12-30","time":"2026-12-30T00:00:00Z"}
        """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.amount").value("123456789012345.6789"))
        .andExpect(jsonPath("$.rate").value("0.0000000001"))
        .andExpect(jsonPath("$.date").value("2026-12-30"))
        .andExpect(jsonPath("$.time").value("2026-12-30T00:00:00Z"));
  }

  @Test
  void rejectsInvalidFormats() throws Exception {
    for (String input :
        List.of(
            """
        {"amount":1.2}
        """,
            """
        {"amount":"0.00001"}
        """,
            """
        {"date":"2026-02-30"}
        """)) {
      mvc.perform(post("/probe").contentType("application/json").content(input))
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }
  }

  @Test
  void validatesPagination() throws Exception {
    mvc.perform(get("/probe"))
        .andExpect(jsonPath("$.page").value(1))
        .andExpect(jsonPath("$.size").value(20));
    mvc.perform(get("/probe?page=3&size=10")).andExpect(jsonPath("$.items[0]").value(20));
    mvc.perform(get("/probe?size=101"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    mvc.perform(get("/probe?page=0")).andExpect(status().isBadRequest());
  }
}
