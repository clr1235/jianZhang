package com.jianzhang.sales;

import com.jianzhang.api.ApiError;
import com.jianzhang.api.PageQuery;
import com.jianzhang.api.PageResult;
import com.jianzhang.auth.Profile;
import com.jianzhang.sales.OrderRecords.Creator;
import com.jianzhang.sales.OrderRecords.Detail;
import com.jianzhang.sales.OrderRecords.Edit;
import com.jianzhang.sales.OrderRecords.Filter;
import com.jianzhang.sales.OrderRecords.Header;
import com.jianzhang.sales.OrderRecords.Status;
import com.jianzhang.sales.Sales.Exchange;
import com.jianzhang.sales.Sales.Input;
import com.jianzhang.sales.Sales.Saved;
import com.jianzhang.sales.Sales.Snapshot;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/sales-orders")
class SalesController {
  private final SalesService service;

  private final OrderRecordService records;
  private final OrderRecordMapper mapper;

  SalesController(SalesService service, OrderRecordService records, OrderRecordMapper mapper) {
    this.records = records;
    this.mapper = mapper;
    this.service = service;
  }

  @GetMapping
  PageResult<Header> list(
      @AuthenticationPrincipal Profile user,
      @Valid @ModelAttribute PageQuery page,
      @RequestParam(required = false) Long storeId,
      @RequestParam(required = false) Long marketplaceId,
      @RequestParam(required = false) LocalDate start,
      @RequestParam(required = false) LocalDate end,
      @RequestParam(required = false) Status status,
      @RequestParam(required = false) Long creator,
      @RequestParam(defaultValue = "") String keyword) {
    boolean admin = "ADMIN".equals(user.roleCode());
    if (!admin && creator != null) {
      throw new SalesService.Forbidden();
    }
    return records.list(
        new Filter(
            user.id(), admin, storeId, marketplaceId, start, end, status, creator, keyword.strip()),
        page);
  }

  @GetMapping("/creators")
  List<Creator> creators(@AuthenticationPrincipal Profile user) {
    if (!"ADMIN".equals(user.roleCode())) {
      throw new SalesService.Forbidden();
    }
    return mapper.creators();
  }

  @GetMapping("/{id}")
  Detail detail(@AuthenticationPrincipal Profile user, @PathVariable long id) {
    return records.detail(id, user);
  }

  @PutMapping("/{id}")
  Detail edit(
      @AuthenticationPrincipal Profile user,
      @PathVariable long id,
      @Valid @RequestBody Edit input) {
    return records.edit(id, input, user);
  }

  @ExceptionHandler(OrderRecordService.Missing.class)
  @ResponseStatus(HttpStatus.NOT_FOUND)
  ApiError missing() {
    return new ApiError("ORDER_NOT_FOUND", "未找到可访问的订单");
  }

  @ExceptionHandler(OrderRecordService.Stale.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ApiError stale() {
    return new ApiError("ORDER_STALE", "订单已被修改，请重新载入并核对");
  }

  @ExceptionHandler(DuplicateKeyException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ApiError duplicate() {
    return new ApiError("SALES_CONFLICT", "该订单号无法重复保存，请联系管理员核查");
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
