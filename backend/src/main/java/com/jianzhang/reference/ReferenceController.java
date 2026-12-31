package com.jianzhang.reference;

import com.jianzhang.api.ApiError;
import com.jianzhang.auth.Profile;
import com.jianzhang.reference.ReferenceData.Estimate;
import com.jianzhang.reference.ReferenceData.Item;
import com.jianzhang.reference.ReferenceData.ItemInput;
import com.jianzhang.reference.ReferenceData.Quote;
import com.jianzhang.reference.ReferenceData.QuoteInput;
import com.jianzhang.reference.ReferenceData.Trial;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ReferenceController {
  private static final String BASE = "/api/settings/references";
  private final ReferenceMapper mapper;
  private final ReferenceService service;

  ReferenceController(ReferenceMapper mapper, ReferenceService service) {
    this.mapper = mapper;
    this.service = service;
  }

  record Saved(long id) {}

  @GetMapping(BASE)
  ReferenceData all() {
    return new ReferenceData(mapper.items(true), mapper.history());
  }

  @PostMapping({BASE, BASE + "/{id}"})
  Saved save(
      @AuthenticationPrincipal Profile user,
      @PathVariable(required = false) Long id,
      @Valid @RequestBody ItemInput input) {
    return new Saved(service.save(id, input, user.id()));
  }

  @PostMapping({BASE + "/quotes", BASE + "/quotes/{id}"})
  Saved quote(
      @AuthenticationPrincipal Profile user,
      @PathVariable(required = false) Long id,
      @Valid @RequestBody QuoteInput input) {
    return new Saved(service.saveQuote(id, input, user.id()));
  }

  @GetMapping("/api/references")
  List<Item> options() {
    return mapper.items(false);
  }

  @GetMapping("/api/references/quotes")
  List<Quote> quotes(
      @AuthenticationPrincipal Profile user,
      @RequestParam long carrierId,
      @RequestParam long marketplaceId,
      @RequestParam LocalDate date) {
    return service.options(user, carrierId, marketplaceId, date);
  }

  @PostMapping("/api/references/estimate")
  Estimate trial(@AuthenticationPrincipal Profile user, @Valid @RequestBody Trial input) {
    return service.estimate(user, input);
  }

  @ExceptionHandler(ReferenceService.Conflict.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ApiError conflict(ReferenceService.Conflict ex) {
    return new ApiError("REFERENCE_CONFLICT", ex.getMessage());
  }

  @ExceptionHandler(DuplicateKeyException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ApiError duplicate() {
    return new ApiError("REFERENCE_DUPLICATE", "同类编码或同一线路的生效日期重复，请检查后再保存");
  }
}
