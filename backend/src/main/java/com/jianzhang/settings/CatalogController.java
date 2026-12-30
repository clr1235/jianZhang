package com.jianzhang.settings;

import com.jianzhang.api.ApiError;
import com.jianzhang.auth.Profile;
import com.jianzhang.settings.Catalog.SiteInput;
import com.jianzhang.settings.Catalog.StoreInput;
import jakarta.validation.Valid;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class CatalogController {
  private final CatalogService service;

  CatalogController(CatalogService service) {
    this.service = service;
  }

  record Saved(long id) {}

  @GetMapping("/api/catalog")
  Catalog catalog(@AuthenticationPrincipal Profile user) {
    return service.read(user);
  }

  @PostMapping({"/api/settings/sites", "/api/settings/sites/{id}"})
  Saved site(
      @PathVariable(required = false) Long id,
      @Valid @RequestBody SiteInput input,
      @AuthenticationPrincipal Profile user) {
    return new Saved(service.saveSite(id, input, user.id()));
  }

  @PostMapping({"/api/settings/stores", "/api/settings/stores/{id}"})
  Saved store(
      @PathVariable(required = false) Long id,
      @Valid @RequestBody StoreInput input,
      @AuthenticationPrincipal Profile user) {
    return new Saved(service.saveStore(id, input, user.id()));
  }

  @ExceptionHandler(CatalogService.Conflict.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ApiError conflict(CatalogService.Conflict ex) {
    return new ApiError("CATALOG_CONFLICT", ex.getMessage());
  }

  @ExceptionHandler(DuplicateKeyException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ApiError duplicate() {
    return new ApiError("DUPLICATE_CODE", "编码已存在，请使用其他编码");
  }
}
