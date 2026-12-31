package com.jianzhang.product;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;

final class Products {
  private Products() {}

  enum Mode {
    UNSET,
    BASIC,
    SPEC
  }

  record Input(
      @Positive long storeId,
      @Positive long marketplaceId,
      @NotBlank @Size(max = 160) String name,
      @NotNull Boolean enabled,
      @Positive Integer version,
      @NotNull Mode mode,
      @NotNull List<@NotBlank @Size(max = 40) String> requiredAttributes,
      @NotEmpty List<@Valid @NotNull Variant> variants) {}

  record Variant(
      @Positive Long id,
      @NotBlank @Size(max = 100) String sku,
      @NotNull Boolean enabled,
      @NotNull
          Map<@NotBlank @Size(max = 40) String, @NotBlank @Size(max = 160) String> attributes) {}

  record Filter(
      long actor,
      boolean admin,
      Long storeId,
      Long marketplaceId,
      Long productId,
      String keyword,
      Mode mode,
      String sku) {}

  record Row(
      long productId,
      long storeId,
      long marketplaceId,
      String name,
      Mode mode,
      String requiredAttributes,
      int sourceCount,
      int pendingCount,
      boolean productEnabled,
      int version,
      long id,
      String sku,
      boolean enabled,
      String attributes) {}

  record Entry(
      long productId,
      long storeId,
      long marketplaceId,
      String name,
      Mode mode,
      List<String> requiredAttributes,
      int sourceCount,
      int pendingCount,
      boolean productEnabled,
      int version,
      Variant variant) {}
}
