package com.jianzhang.reference;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

record ReferenceData(List<Item> items, List<Quote> quotes) {
  enum Kind {
    PLATFORM,
    WAREHOUSE,
    CARRIER
  }

  record Item(
      long id,
      Kind kind,
      String code,
      String name,
      String city,
      boolean enabled,
      boolean preferred,
      int version) {}

  record Quote(
      long id,
      long carrierId,
      long marketplaceId,
      String serviceCode,
      LocalDate effectiveOn,
      BigDecimal pricePerKg,
      BigDecimal fixedFee,
      boolean enabled,
      int version) {}

  record ItemInput(
      @NotNull Kind kind,
      @NotNull @Pattern(regexp = "[A-Za-z0-9_-]{1,32}") String code,
      @NotBlank @Size(max = 100) String name,
      @Size(max = 64) String city,
      @NotNull Boolean enabled,
      @NotNull Boolean preferred,
      @Positive Integer version) {}

  record QuoteInput(
      @Positive long carrierId,
      @Positive long marketplaceId,
      @NotBlank @Size(max = 64) String serviceCode,
      @NotNull LocalDate effectiveOn,
      @NotNull @PositiveOrZero @Digits(integer = 15, fraction = 4) BigDecimal pricePerKg,
      @PositiveOrZero @Digits(integer = 15, fraction = 4) BigDecimal fixedFee,
      @NotNull Boolean enabled,
      @Positive Integer version) {
    QuoteInput {
      if (fixedFee == null) {
        fixedFee = BigDecimal.ZERO;
      }
    }
  }

  record Trial(
      @Positive long carrierId,
      @Positive long marketplaceId,
      @NotBlank @Size(max = 64) String serviceCode,
      @NotNull LocalDate date,
      @NotNull @Positive @Digits(integer = 7, fraction = 4) BigDecimal weightKg) {}

  record Estimate(Quote quote, BigDecimal weightKg, BigDecimal amount) {}
}
