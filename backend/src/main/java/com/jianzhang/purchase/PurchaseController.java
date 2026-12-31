package com.jianzhang.purchase;

import com.jianzhang.api.ApiError;
import com.jianzhang.api.PageQuery;
import com.jianzhang.api.PageResult;
import com.jianzhang.auth.Profile;
import com.jianzhang.purchase.Purchases.Detail;
import com.jianzhang.purchase.Purchases.Filter;
import com.jianzhang.purchase.Purchases.Header;
import com.jianzhang.purchase.Purchases.Input;
import com.jianzhang.purchase.Purchases.Link;
import com.jianzhang.purchase.Purchases.Scope;
import jakarta.validation.Valid;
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
@RequestMapping("/api/purchases")
class PurchaseController {
  private final PurchaseService service;

  private final SpecCheckService checks;

  PurchaseController(PurchaseService service, SpecCheckService checks) {
    this.checks = checks;
    this.service = service;
  }

  private Scope scope(Profile user) {
    return new Scope(user.id(), "ADMIN".equals(user.roleCode()));
  }

  @GetMapping("/{id}/spec-checks/{line}")
  SpecChecks.Context checks(
      @AuthenticationPrincipal Profile user, @PathVariable long id, @PathVariable long line) {
    return checks.context(scope(user), id, line);
  }

  @PostMapping("/{id}/spec-checks/{line}")
  SpecChecks.History check(
      @AuthenticationPrincipal Profile user,
      @PathVariable long id,
      @PathVariable long line,
      @Valid @RequestBody SpecChecks.Input input) {
    return checks.check(scope(user), id, line, input);
  }

  @PostMapping("/preview")
  java.util.List<PasteParser.Candidate> preview(@Valid @RequestBody Purchases.Preview body) {
    return PasteParser.preview(body.text());
  }

  @GetMapping
  PageResult<Header> list(
      @AuthenticationPrincipal Profile user,
      @Valid @ModelAttribute PageQuery page,
      @RequestParam(required = false) Long storeId,
      @RequestParam(required = false) Long salesOrderId,
      @RequestParam(defaultValue = "false") boolean unlinked,
      @RequestParam(defaultValue = "") String keyword) {
    return service.list(
        new Filter(scope(user), storeId, salesOrderId, unlinked, keyword.strip()), page);
  }

  @GetMapping("/{id}")
  Detail detail(@AuthenticationPrincipal Profile user, @PathVariable long id) {
    return service.detail(scope(user), id);
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  Detail create(@AuthenticationPrincipal Profile user, @Valid @RequestBody Input input) {
    return service.save(scope(user), null, input);
  }

  @PutMapping("/{id}")
  Detail edit(
      @AuthenticationPrincipal Profile user,
      @PathVariable long id,
      @Valid @RequestBody Input input) {
    return service.save(scope(user), id, input);
  }

  @PostMapping("/{id}/link")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void link(
      @AuthenticationPrincipal Profile user, @PathVariable long id, @Valid @RequestBody Link link) {
    service.link(scope(user), id, link);
  }

  @ExceptionHandler(PurchaseService.Missing.class)
  @ResponseStatus(HttpStatus.NOT_FOUND)
  ApiError missing() {
    return new ApiError("PURCHASE_MISSING", "未找到可操作的同店记录");
  }

  @ExceptionHandler(PurchaseService.Conflict.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ApiError conflict(PurchaseService.Conflict ex) {
    return new ApiError("PURCHASE_CONFLICT", ex.getMessage());
  }

  @ExceptionHandler(DuplicateKeyException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ApiError duplicate() {
    return new ApiError("PURCHASE_DUPLICATE", "采购单号、关联订单或粘贴批次重复，请刷新核查");
  }
}
