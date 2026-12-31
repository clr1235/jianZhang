package com.jianzhang.purchase;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

final class SpecChecks {
  private SpecChecks() {}

  enum Result {
    PASS,
    REVIEW,
    MISMATCH
  }

  record Field(String attribute, String expected, String actual, Result result, String message) {}

  record Sale(
      long lineId,
      Long skuId,
      String name,
      int quantity,
      int salePieces,
      String attributes,
      String requiredAttributes,
      int orderVersion) {}

  record Alias(String attribute, String salesValue, String domesticValue) {}

  record Source(
      long id,
      String supplier,
      String domesticSku,
      int salePieces,
      int packPieces,
      int version,
      String aliases) {}

  record Verification(
      @Positive long itemId,
      boolean verified,
      @Positive int packPieces,
      @Positive Long sourceId,
      @Positive Integer sourceVersion) {}

  record Input(
      @Positive int orderVersion,
      @Positive int purchaseVersion,
      @NotNull List<@NotNull @Valid Verification> items,
      @NotNull
          Map<String, @NotNull @PositiveOrZero @Digits(integer = 6, fraction = 4) BigDecimal>
              tolerances) {}

  record CheckedItem(
      long itemId,
      String product,
      String actualSpec,
      int packs,
      int packPieces,
      boolean verified,
      Source source,
      List<Field> fields) {}

  record Snapshot(
      String product,
      Map<String, String> requirements,
      int shares,
      int salePieces,
      Map<String, BigDecimal> tolerances,
      List<CheckedItem> items,
      Field quantity,
      Result result) {}

  record Entry(
      long id,
      int purchaseVersion,
      int orderVersion,
      String actor,
      Instant checkedAt,
      String snapshot) {}

  record History(
      long id,
      int purchaseVersion,
      int orderVersion,
      String actor,
      Instant checkedAt,
      Snapshot snapshot) {}

  record Context(List<Source> sources, List<History> history) {}
}
