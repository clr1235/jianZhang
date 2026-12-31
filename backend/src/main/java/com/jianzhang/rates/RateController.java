package com.jianzhang.rates;

import com.jianzhang.api.ApiError;
import com.jianzhang.auth.Profile;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/settings/rates")
class RateController {
  private final RateMapper mapper;
  private final RateService service;

  RateController(RateMapper mapper, RateService service) {
    this.mapper = mapper;
    this.service = service;
  }

  @GetMapping
  List<RateMapper.Entry> history() {
    return mapper.history();
  }

  @GetMapping("/lookup")
  ResponseEntity<RateService.Snapshot> lookup(
      @RequestParam String currency, @RequestParam LocalDate date) {
    return service
        .resolve(currency, date)
        .map(ResponseEntity::ok)
        .orElseGet(() -> ResponseEntity.noContent().build());
  }

  @PostMapping
  ResponseEntity<?> save(
      @Valid @RequestBody RateInput input, @AuthenticationPrincipal Profile actor) {
    try {
      if (service.save(input, actor.id())) {
        return ResponseEntity.noContent().build();
      }
      return ResponseEntity.status(409)
          .body(new ApiError("RATE_CONFLICT", "该日期已存在汇率或记录已变更，请刷新后从历史记录中更正"));
    } catch (IllegalArgumentException ex) {
      return ResponseEntity.badRequest().body(new ApiError("INVALID_CURRENCY", "请选择有效外币，人民币固定为 1"));
    }
  }
}
