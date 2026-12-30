package com.jianzhang.api;

import java.util.List;

public record PageResult<T>(List<T> items, long total, int page, int size) {
  public PageResult {
    items = List.copyOf(items);
  }

  public static <T> PageResult<T> of(List<T> items, long total, PageQuery query) {
    return new PageResult<>(items, total, query.page(), query.size());
  }
}
