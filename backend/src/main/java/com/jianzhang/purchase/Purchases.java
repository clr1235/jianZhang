package com.jianzhang.purchase;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

final class Purchases {
  private Purchases() {}

  record Line(
      @Positive Long id,
      @Positive Long salesItemId,
      @NotBlank @Size(max = 160) String name,
      @Size(max = 500) String actualSpec,
      @Positive int quantity,
      @Size(max = 300) String reason) {}

  record Input(
      @Positive long storeId,
      @Positive Long salesOrderId,
      @Positive Long platformId,
      @Positive Long warehouseId,
      @Size(max = 100) String purchaseNo,
      @NotNull LocalDate purchasedOn,
      @NotNull @PositiveOrZero @Digits(integer = 15, fraction = 4) BigDecimal total,
      @PositiveOrZero @Digits(integer = 15, fraction = 4) BigDecimal goods,
      @PositiveOrZero @Digits(integer = 15, fraction = 4) BigDecimal freight,
      @Size(max = 500) String note,
      @Positive Integer version,
      @NotNull List<@Valid @NotNull Line> items,
      @Size(max = 50) List<@NotNull @Valid Source> sources) {}

  record Header(
      long id,
      long storeId,
      String storeName,
      Long salesOrderId,
      String orderNo,
      Long platformId,
      Long warehouseId,
      String purchaseNo,
      LocalDate purchasedOn,
      BigDecimal total,
      BigDecimal goods,
      BigDecimal freight,
      String note,
      int version,
      boolean canUnlink) {}

  record Preview(@NotBlank @Size(max = 12000) String text) {}

  record Source(
      @PositiveOrZero int index,
      @NotNull
          @jakarta.validation.constraints.Pattern(
              regexp = "[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}")
          String batchId,
      @Positive int segment,
      @NotBlank @Size(max = 1000) String raw,
      @NotNull @jakarta.validation.constraints.Pattern(regexp = "ADD|REPLACE") String action) {}

  record History(
      long itemId,
      String action,
      String raw,
      String version,
      String initialName,
      String initialSpec,
      Integer initialQuantity,
      String status,
      String name,
      String actualSpec,
      int quantity,
      String reason,
      String actor,
      java.time.OffsetDateTime recordedAt) {}

  record Detail(Header header, List<Line> items, List<History> history) {}

  record Scope(long actor, boolean admin) {}

  record Filter(Scope scope, Long storeId, Long salesOrderId, boolean unlinked, String keyword) {}

  record Link(@Positive int version, @Positive Long salesOrderId) {}
}
