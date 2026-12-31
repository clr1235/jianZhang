package com.jianzhang.product;

import com.jianzhang.api.ApiError;
import com.jianzhang.api.PageQuery;
import com.jianzhang.api.PageResult;
import com.jianzhang.auth.Profile;
import com.jianzhang.product.Products.Entry;
import com.jianzhang.product.Products.Filter;
import com.jianzhang.product.Products.Input;
import com.jianzhang.product.Products.Mode;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ProductController {
  private final ProductService service;

  ProductController(ProductService service) {
    this.service = service;
  }

  @GetMapping("/api/products")
  PageResult<Entry> list(
      @AuthenticationPrincipal Profile user,
      @Valid @ModelAttribute PageQuery page,
      @RequestParam(required = false) Long storeId,
      @RequestParam(required = false) Long marketplaceId,
      @RequestParam(defaultValue = "") String keyword,
      @RequestParam(required = false) Mode mode) {
    return service.list(
        new Filter(
            user.id(), admin(user), storeId, marketplaceId, null, keyword.strip(), mode, null),
        page);
  }

  @GetMapping("/api/products/{id}")
  List<Entry> detail(@AuthenticationPrincipal Profile user, @PathVariable long id) {
    return service.find(new Filter(user.id(), admin(user), null, null, id, "", null, null));
  }

  @GetMapping("/api/products/lookup")
  List<Entry> lookup(
      @AuthenticationPrincipal Profile user,
      @RequestParam long storeId,
      @RequestParam long marketplaceId,
      @RequestParam String sku) {
    return service
        .find(
            new Filter(user.id(), admin(user), storeId, marketplaceId, null, "", null, sku.strip()))
        .stream()
        .filter(e -> e.productEnabled() && e.variant().enabled())
        .toList();
  }

  private boolean admin(Profile user) {
    return "ADMIN".equals(user.roleCode());
  }

  record Saved(long id) {}

  @PostMapping({"/api/settings/products", "/api/settings/products/{id}"})
  Saved save(
      @AuthenticationPrincipal Profile user,
      @PathVariable(required = false) Long id,
      @Valid @RequestBody Input input) {
    return new Saved(service.save(id, input, user.id()));
  }

  @ExceptionHandler(ProductService.Conflict.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ApiError conflict(ProductService.Conflict ex) {
    return new ApiError("PRODUCT_CONFLICT", ex.getMessage());
  }

  @ExceptionHandler(DuplicateKeyException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ApiError duplicate() {
    return new ApiError("SKU_DUPLICATE", "该店铺和站点已有相同的销售 SKU，请检查在用及停用商品");
  }
}
