package com.jianzhang.product;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

final class PurchaseMappings {
  private PurchaseMappings() {}

  enum Status {
    PENDING,
    CONFIRMED,
    DISABLED
  }

  record Alias(
      @NotBlank @Size(max = 40) String attribute,
      @NotBlank @Size(max = 160) String salesValue,
      @NotBlank @Size(max = 160) String domesticValue) {}

  record Details(
      @Positive long platformId,
      @NotBlank @Size(max = 100) String supplier,
      @Size(max = 100) String domesticSku,
      @Size(max = 2048) String purchaseUrl,
      @Size(max = 500) String recommendedSpec,
      @PositiveOrZero @Digits(integer = 15, fraction = 4) BigDecimal referencePrice,
      @Positive int salePieces,
      @Positive int packPieces) {}

  record Input(
      @NotNull @Valid Details details,
      @NotNull List<@Valid @NotNull Alias> aliases,
      @NotNull Boolean preferred,
      @Positive Integer version) {}

  record Row(
      long id,
      long platformId,
      String platformName,
      boolean platformEnabled,
      String supplier,
      String domesticSku,
      String purchaseUrl,
      String recommendedSpec,
      BigDecimal referencePrice,
      int salePieces,
      int packPieces,
      String aliases,
      Status status,
      boolean preferred,
      int version) {}

  record Source(
      long id,
      String platformName,
      boolean platformEnabled,
      Details details,
      List<Alias> aliases,
      Status status,
      boolean preferred,
      int version) {}
}
