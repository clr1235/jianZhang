package com.jianzhang.account;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

record AccountDirectory(List<Account> accounts, List<Assignment> assignments) {
  enum Purpose {
    PAYOUT,
    PURCHASE,
    FREIGHT,
    OTHER
  }

  enum Kind {
    BANK,
    CROSS_BORDER,
    WALLET,
    OTHER
  }

  record Account(
      long id,
      String alias,
      Kind kind,
      String currency,
      String lastFour,
      BigDecimal openingBalance,
      boolean enabled,
      int version) {}

  record Assignment(long accountId, long storeId, Purpose purpose, boolean preferred) {}

  record Use(@Positive long storeId, @NotNull Purpose purpose, @NotNull Boolean preferred) {}

  record Input(
      @NotBlank @Size(max = 64) @Pattern(regexp = "(?!.*[0-9]{5}).+") String alias,
      @NotNull Kind kind,
      @NotNull @Pattern(regexp = "[A-Z]{3}") String currency,
      @Pattern(regexp = "[0-9]{4}") String lastFour,
      @NotNull @Digits(integer = 15, fraction = 4) BigDecimal openingBalance,
      @NotNull Boolean enabled,
      @Positive Integer version,
      @NotEmpty List<@NotNull @Valid Use> uses) {}

  record Option(long id, String label, boolean preferred) {}
}
