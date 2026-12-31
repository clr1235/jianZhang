package com.jianzhang.purchase;

import static com.jianzhang.purchase.SpecChecks.Result.MISMATCH;
import static com.jianzhang.purchase.SpecChecks.Result.PASS;
import static com.jianzhang.purchase.SpecChecks.Result.REVIEW;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.jianzhang.purchase.SpecChecks.Alias;
import com.jianzhang.purchase.SpecChecks.Source;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SpecComparisonTest {
  private final Source supplier = new Source(1, "甲", "A", 2, 1, 1, "[]");

  @Test
  void comparesEachAxisAndHonoursInclusiveTolerance() {
    var required = Map.of("尺寸", "140 × 200 cm");
    var fields = SpecComparison.compare(required, "米白色 140*180cm", null, List.of(), 1, 1, Map.of());
    assertEquals(PASS, fields.getFirst().result());
    assertEquals(MISMATCH, fields.getLast().result());
    assertEquals("180 cm", fields.getLast().actual());
    assertEquals(
        REVIEW,
        SpecComparison.compare(required, "米白色", null, List.of(), 1, 1, Map.of())
            .getFirst()
            .result());
    assertEquals(
        REVIEW,
        SpecComparison.compare(required, "140 × 200 foo", null, List.of(), 1, 1, Map.of())
            .getFirst()
            .result());
    var tolerance = Map.of("尺寸", new BigDecimal("0.1"));
    assertEquals(
        MISMATCH,
        SpecComparison.compare(required, "139.9 × 200 cm", null, List.of(), 1, 1, Map.of())
            .getFirst()
            .result());
    assertEquals(
        PASS,
        SpecComparison.compare(required, "1399 × 2000 mm", null, List.of(), 1, 1, tolerance)
            .getFirst()
            .result());
    assertEquals(
        MISMATCH,
        SpecComparison.compare(required, "139.89 × 200 cm", null, List.of(), 1, 1, tolerance)
            .getFirst()
            .result());
  }

  @Test
  void separatesColourFromDimensionsAndChecksStatedPackCount() {
    var values = Map.of("颜色", "米白色", "尺寸", "140 × 200 cm");
    var fields =
        SpecComparison.compare(values, "颜色分类：米白色 140*200cm", null, List.of(), 1, 1, Map.of());
    assertEquals(3, fields.size());
    fields.forEach(field -> assertEquals(PASS, field.result()));
    assertEquals(
        MISMATCH,
        SpecComparison.compare(Map.of("包装", "两件装"), "3件装", supplier, List.of(), 2, 1, Map.of())
            .getFirst()
            .result());
  }

  @Test
  void comparesOnlyRequiredAttributesAndUsesScopedAliases() {
    var fields =
        SpecComparison.compare(
            Map.of("颜色", "雾蓝", "容量", "500 mL"), "雾蓝 0.5 L", null, List.of(), 1, 1, Map.of());
    assertEquals(2, fields.size());
    fields.forEach(field -> assertEquals(PASS, field.result()));
    var color = Map.of("颜色", "米白色");
    var aliases = List.of(new Alias("颜色", "米白色", "象牙白"));
    assertEquals(
        PASS,
        SpecComparison.compare(color, "象牙白", supplier, aliases, 2, 1, Map.of())
            .getFirst()
            .result());
    assertEquals(
        MISMATCH,
        SpecComparison.compare(color, "象牙白", null, List.of(), 2, 1, Map.of()).getFirst().result());
    assertEquals(
        MISMATCH,
        SpecComparison.compare(Map.of("颜色", "白"), "灰", null, List.of(), 1, 1, Map.of())
            .getFirst()
            .result());
    var pack = Map.of("包装规格", "两件装");
    assertEquals(
        REVIEW,
        SpecComparison.compare(pack, "", null, List.of(), 2, 1, Map.of()).getFirst().result());
    assertEquals(
        PASS,
        SpecComparison.compare(pack, "", supplier, List.of(), 2, 1, Map.of()).getFirst().result());
    assertEquals(
        MISMATCH,
        SpecComparison.compare(pack, "", supplier, List.of(), 2, 2, Map.of()).getFirst().result());
  }
}
