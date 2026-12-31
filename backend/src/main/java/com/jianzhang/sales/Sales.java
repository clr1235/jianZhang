package com.jianzhang.sales;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

final class Sales {
  private Sales() {}

  enum Mode {
    BASIC,
    SPEC
  }

  record Input(
      @Positive long storeId,
      @Positive long marketplaceId,
      @NotBlank @Size(max = 64) @Pattern(regexp = "[A-Za-z0-9_-]+") String orderNo,
      @NotNull LocalDate orderedOn,
      @PositiveOrZero @Digits(integer = 15, fraction = 4) BigDecimal platformFee,
      @Size(max = 1000) String note,
      @NotEmpty List<@NotNull @Valid Line> items) {}

  record Line(
      @Positive Long lineId,
      @Positive Long skuId,
      @Size(max = 100) String sku,
      @NotBlank @Size(max = 160) String name,
      @Positive int quantity,
      @NotNull @PositiveOrZero @Digits(integer = 15, fraction = 4) BigDecimal lineTotal,
      @NotNull Mode mode,
      @NotNull Map<@NotBlank @Size(max = 40) String, @NotBlank @Size(max = 160) String> attributes,
      @NotNull List<@NotBlank @Size(max = 40) String> requiredAttributes,
      @Positive int salePieces,
      @Positive int packPieces) {}

  record CatalogRow(
      long id,
      String sku,
      String name,
      boolean enabled,
      String mode,
      String attributes,
      String requiredAttributes,
      Long mappingId,
      int salePieces,
      int packPieces) {}

  record Snapshot(
      Long skuId,
      String sku,
      String name,
      Mode mode,
      Map<String, String> attributes,
      List<String> requiredAttributes,
      Long mappingId,
      int salePieces,
      int packPieces) {}

  record Exchange(String currency, LocalDate effectiveOn, BigDecimal rateToCny) {}

  record Saved(
      long id, String orderNo, String currency, BigDecimal salesTotal, BigDecimal rateToCny) {}
}
