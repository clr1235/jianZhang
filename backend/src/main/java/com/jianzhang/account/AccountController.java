package com.jianzhang.account;

import com.jianzhang.account.AccountDirectory.Input;
import com.jianzhang.account.AccountDirectory.Option;
import com.jianzhang.account.AccountDirectory.Purpose;
import com.jianzhang.api.ApiError;
import com.jianzhang.auth.Profile;
import jakarta.validation.Valid;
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
class AccountController {
  private static final String BASE = "/api/settings/accounts";
  private final AccountService service;
  private final AccountMapper mapper;

  AccountController(AccountService service, AccountMapper mapper) {
    this.service = service;
    this.mapper = mapper;
  }

  record Saved(long id) {}

  @GetMapping(BASE)
  AccountDirectory directory() {
    return service.directory();
  }

  @PostMapping({BASE, BASE + "/{id}"})
  Saved save(
      @AuthenticationPrincipal Profile user,
      @PathVariable(required = false) Long id,
      @Valid @RequestBody Input input) {
    return new Saved(service.save(id, input, user.id()));
  }

  @GetMapping("/api/accounts/options")
  List<Option> options(
      @AuthenticationPrincipal Profile user,
      @RequestParam long storeId,
      @RequestParam String currency,
      @RequestParam Purpose purpose) {
    return mapper.options(storeId, currency, purpose, user.id(), "ADMIN".equals(user.roleCode()));
  }

  @ExceptionHandler(AccountService.Conflict.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ApiError conflict(AccountService.Conflict ex) {
    return new ApiError("ACCOUNT_CONFLICT", ex.getMessage());
  }

  @ExceptionHandler(DuplicateKeyException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ApiError duplicate() {
    return new ApiError("ACCOUNT_DUPLICATE", "同币种账户名称或店铺用途重复。若已有默认账户，请先取消原默认设置");
  }
}
