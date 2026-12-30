package com.jianzhang.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record PageQuery(@Min(1) Integer page, @Min(1) @Max(100) Integer size) {
  public PageQuery {
    page = page == null ? 1 : page;
    size = size == null ? 20 : size;
  }

  public long offset() {
    return (page.longValue() - 1) * size;
  }
}
