package com.jianzhang.settings;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;

record Catalog(List<Store> stores, List<Site> sites, Long defaultStoreId) {
  record Store(
      long id,
      String code,
      String name,
      boolean enabled,
      int version,
      String fulfillment,
      List<Long> siteIds,
      Long defaultSiteId) {}

  record Site(
      long id,
      String code,
      String name,
      boolean enabled,
      int version,
      String currency,
      String timeZone) {}

  record SiteInput(
      @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{1,16}") String code,
      @NotBlank @Size(max = 64) String name,
      @NotNull Boolean enabled,
      @NotNull @Pattern(regexp = "[A-Z]{3}") String currency,
      @NotBlank @Size(max = 64) String timeZone,
      @Positive Integer version) {}

  record StoreInput(
      @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{1,32}") String code,
      @NotBlank @Size(max = 100) String name,
      @NotNull Boolean enabled,
      @NotNull @Pattern(regexp = "FBM") String fulfillment,
      @NotNull List<@NotNull @Positive Long> siteIds,
      @Positive Long defaultSiteId,
      @NotNull Boolean defaultStore,
      @Positive Integer version) {}
}
