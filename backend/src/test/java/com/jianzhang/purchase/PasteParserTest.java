package com.jianzhang.purchase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class PasteParserTest {
  @Test
  void keepsLabelledContinuationLinesWithProduct() {
    var parts = PasteParser.preview("桌布\n规格：米白 140 × 180 cm\n数量：2\n咖啡滤纸 3 包");
    assertEquals(2, parts.size());
    assertEquals("桌布", parts.getFirst().name());
    assertEquals("米白 140 × 180 cm", parts.getFirst().actualSpec());
    assertEquals(2, parts.getFirst().quantity());
    assertEquals(3, parts.getLast().quantity());
  }

  @Test
  void doesNotGuessQuantitiesOrSizes() {
    assertNull(PasteParser.parse("滤纸 10件装").quantity());
    assertNull(PasteParser.parse("桌布 数量1 数量2").quantity());
    assertEquals("REVIEW", PasteParser.parse("桌布 140x200 数量1").status());
    assertThrows(PurchaseService.Conflict.class, () -> PasteParser.validateSpec("140x200", true));
    assertThrows(
        PurchaseService.Conflict.class,
        () -> PasteParser.validateSpec("140x180cm 或 140x200cm", true));
    PasteParser.validateSpec("", false);
  }
}
