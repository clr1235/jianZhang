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
      @Positive int quantity) {}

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
      @NotNull List<@Valid @NotNull Line> items) {}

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

  record Detail(Header header, List<Line> items) {}

  record Scope(long actor, boolean admin) {}

  record Filter(Scope scope, Long storeId, Long salesOrderId, boolean unlinked, String keyword) {}

  record Link(@Positive int version, @Positive Long salesOrderId) {}
}
