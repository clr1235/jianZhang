package com.jianzhang.sales;

import com.jianzhang.api.ApiError;
import com.jianzhang.auth.Profile;
import com.jianzhang.sales.Sales.Exchange;
import com.jianzhang.sales.Sales.Input;
import com.jianzhang.sales.Sales.Saved;
import com.jianzhang.sales.Sales.Snapshot;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/sales-orders")
class SalesController {
  private final SalesService service;

  SalesController(SalesService service) {
    this.service = service;
  }

  @GetMapping("/exchange")
  Exchange exchange(
      @AuthenticationPrincipal Profile user,
      @RequestParam long storeId,
      @RequestParam long marketplaceId,
      @RequestParam LocalDate date) {
    return service.exchange(storeId, marketplaceId, date, user);
  }

  @GetMapping("/sku")
  List<Snapshot> lookup(
      @AuthenticationPrincipal Profile user,
      @RequestParam long storeId,
      @RequestParam long marketplaceId,
      @RequestParam String sku) {
    return service.lookup(storeId, marketplaceId, sku, user).stream().toList();
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  Saved create(@AuthenticationPrincipal Profile user, @Valid @RequestBody Input input) {
    return service.create(input, user);
  }

  @ExceptionHandler(SalesService.Forbidden.class)
  @ResponseStatus(HttpStatus.FORBIDDEN)
  ApiError forbidden() {
    return new ApiError("SALES_SCOPE", "店铺或站点未授权或已停用");
  }

  @ExceptionHandler(SalesService.Conflict.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ApiError conflict(SalesService.Conflict ex) {
    return new ApiError("SALES_CONFLICT", ex.getMessage());
  }
}
