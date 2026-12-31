package com.jianzhang.product;

import com.jianzhang.api.ApiError;
import com.jianzhang.auth.Profile;
import com.jianzhang.product.PurchaseMappings.Details;
import com.jianzhang.product.PurchaseMappings.Input;
import com.jianzhang.product.PurchaseMappings.Source;
import jakarta.validation.Valid;
import java.util.List;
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
class PurchaseMappingController {
  private static final String SOURCES = "/api/skus/{sku}/sources";
  private static final String ADMIN = "/api/settings/skus/{sku}/sources";
  private final PurchaseMappingService service;

  PurchaseMappingController(PurchaseMappingService service) {
    this.service = service;
  }

  record Saved(long id) {}

  @GetMapping(SOURCES)
  List<Source> list(@AuthenticationPrincipal Profile user, @PathVariable long sku) {
    return service.list(sku, user);
  }

  @PostMapping(SOURCES + "/suggestions")
  Saved suggest(
      @AuthenticationPrincipal Profile user,
      @PathVariable long sku,
      @Valid @RequestBody Details details) {
    return new Saved(service.suggest(sku, details, user.id()));
  }

  @PostMapping({ADMIN, ADMIN + "/{id}"})
  Saved confirm(
      @AuthenticationPrincipal Profile user,
      @PathVariable long sku,
      @PathVariable(required = false) Long id,
      @Valid @RequestBody Input input) {
    return new Saved(service.confirm(sku, id, input, user.id()));
  }

  @PostMapping(ADMIN + "/{id}/disable")
  Saved disable(
      @AuthenticationPrincipal Profile user,
      @PathVariable long sku,
      @PathVariable long id,
      @RequestParam int version) {
    service.disable(sku, id, version, user.id());
    return new Saved(id);
  }

  @ExceptionHandler(PurchaseMappingService.Conflict.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ApiError conflict(PurchaseMappingService.Conflict ex) {
    return new ApiError("SOURCE_CONFLICT", ex.getMessage());
  }
}
