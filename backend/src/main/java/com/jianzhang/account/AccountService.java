package com.jianzhang.account;

import com.jianzhang.account.AccountDirectory.Input;
import com.jianzhang.account.AccountDirectory.Use;
import java.util.Currency;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
class AccountService {
  static class Conflict extends RuntimeException {
    Conflict(String message) {
      super(message);
    }
  }

  private final AccountMapper mapper;
  private final JsonMapper json;

  AccountService(AccountMapper mapper, JsonMapper json) {
    this.mapper = mapper;
    this.json = json;
  }

  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public AccountDirectory directory() {
    return new AccountDirectory(mapper.accounts(), mapper.assignments());
  }

  @Transactional
  public long save(Long id, Input input, long actor) {
    try {
      Currency.getInstance(input.currency());
    } catch (IllegalArgumentException invalid) {
      throw new Conflict("请填写有效的三位币种代码");
    }
    long key;
    if (id == null) {
      key = mapper.create(input, actor);
    } else {
      if (mapper.edit(id, input, actor) != 1) {
        throw new Conflict("账户已变更或币种不匹配，请刷新后重试");
      }
      key = id;
      mapper.clearUses(id);
    }
    // Keep assignments on deactivation, but release all default slots atomically.
    for (Use use : input.uses()) {
      var assignment = new Use(use.storeId(), use.purpose(), input.enabled() && use.preferred());
      if (mapper.assign(key, input.currency(), assignment) != 1) {
        throw new Conflict("店铺不存在，请刷新后重试");
      }
    }
    mapper.audit(actor, key, id == null ? "CREATE" : "UPDATE", json.writeValueAsString(input));
    return key;
  }
}
