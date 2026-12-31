package com.jianzhang.sales;

import com.jianzhang.sales.Sales.Input;
import com.jianzhang.sales.Sales.Line;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

final class OrderRecords {
  private OrderRecords() {}

  enum Status {
    MISSING_RATE,
    MISSING_FEE,
    PURCHASED,
    AWAITING_PURCHASE
  }

  record Filter(
      long actor,
      boolean admin,
      Long storeId,
      Long marketplaceId,
      LocalDate start,
      LocalDate end,
      Status status,
      Long creator,
      String keyword) {}

  record Creator(long id, String name) {}

  record Header(
      long id,
      long storeId,
      long marketplaceId,
      String storeName,
      String siteName,
      String orderNo,
      LocalDate orderedOn,
      String currency,
      BigDecimal salesTotal,
      BigDecimal platformFee,
      LocalDate rateEffectiveOn,
      BigDecimal rateToCny,
      String note,
      String creator,
      String editor,
      Instant createdAt,
      Instant updatedAt,
      int version,
      String products,
      boolean purchased) {}

  record ItemRow(
      long id,
      int position,
      Long skuId,
      String sku,
      String name,
      int quantity,
      BigDecimal lineTotal,
      String mode,
      String attributes,
      String requiredAttributes,
      Long mappingId,
      int salePieces,
      int packPieces) {}

  record Event(String actor, Instant time, String changes) {}

  record Revision(String actor, Instant time, List<String> changes) {}

  record Detail(Header header, List<Line> items, List<Revision> history) {}

  record Edit(@Positive int version, @Valid @NotNull Input order) {}
}
