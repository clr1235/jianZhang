package com.jianzhang.purchase;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Local, conservative extraction. Sales data and supplier defaults are never inputs. */
final class PasteParser {
  static final String VERSION = "local-1";
  private static final Pattern PRIVATE =
      Pattern.compile("收件人|收货人|地址|电话|手机|联系人|身份证|运单号|物流单号|订单号|@|1[3-9](?:[ -]?\\d){9}|\\d{12,}");
  private static final String NUMBER = "\\d{1,9}(?:\\.\\d{1,6})?";
  private static final String UNIT = "(?:(?:mm|cm|m|in(?:ch)?|毫米|厘米|米|英寸|寸)(?![a-z]))";
  private static final Pattern SIZE =
      Pattern.compile(
          "(?i)"
              + NUMBER
              + "(?:\\s*"
              + UNIT
              + "?\\s*[x×*X＊✕]\\s*"
              + NUMBER
              + "){1,2}\\s*("
              + UNIT
              + ")?");
  private static final Pattern QUANTITY =
      Pattern.compile(
          "(?i)(?:数量|购买数量|件数|qty)\\s*[:：]?\\s*(\\d+)(?![\\d.])\\s*(?:包|件|个|份)?|(?:^|[\\s,，;；|])([0-9]+)\\s*(?:包|件|个|份)(?!装)\\s*$");
  private static final Pattern FIELD = Pattern.compile("规格|颜色分类|颜色|尺码|尺寸|款式|容量|型号|材质|套餐|[|;；\\t]");

  private PasteParser() {}

  record Candidate(
      String raw,
      String name,
      String actualSpec,
      Integer quantity,
      List<String> sizes,
      String status,
      String version) {}

  static List<Candidate> preview(String text) {
    var parts = new ArrayList<String>();
    for (String line : text.lines().map(String::strip).filter(s -> !s.isEmpty()).toList()) {
      if (!parts.isEmpty()
          && line.matches("^(规格|颜色分类|颜色|尺码|尺寸|款式|容量|型号|材质|套餐|数量|件数|购买数量)\\s*[:：].*")) {
        parts.set(parts.size() - 1, parts.getLast() + "\n" + line);
      } else {
        parts.add(line);
      }
    }
    if (parts.isEmpty() || parts.size() > 50) {
      throw new PurchaseService.Conflict("每次请粘贴 1 至 50 段商品");
    }
    return parts.stream().map(PasteParser::parse).toList();
  }

  static Candidate parse(String raw) {
    if (raw.isBlank() || raw.length() > 1000 || PRIVATE.matcher(raw).find()) {
      throw new PurchaseService.Conflict("请只粘贴脱敏商品信息，每段最多 1000 字，移除订单号和个人信息");
    }
    String text = raw.replaceAll("^(商品名称|商品|品名|名称)\\s*[:：]\\s*", "").replace('\n', ' ');
    var counts = QUANTITY.matcher(text);
    Integer quantity = null;
    if (counts.find()) {
      String digits = counts.group(1) == null ? counts.group(2) : counts.group(1);
      if (!counts.find() && digits.length() <= 9 && Integer.parseInt(digits) > 0) {
        quantity = Integer.valueOf(digits);
        text = counts.replaceFirst(" ").strip();
      }
    }
    var sizes = SIZE.matcher(text);
    var choices = new ArrayList<String>();
    boolean missingUnit = false;
    var field = FIELD.matcher(text);
    int split = field.find() ? field.start() : text.length();
    while (sizes.find()) {
      split = Math.min(split, sizes.start());
      choices.add(sizes.group().strip());
      missingUnit |= sizes.group(1) == null;
    }
    String name = text.substring(0, split).replaceAll("[，,\\s]+$", "").strip();
    String spec = text.substring(split).replaceFirst("^(?:规格\\s*[:：]?|[|;；\\t])", "").strip();
    boolean ambiguous = choices.size() > 1 || missingUnit;
    boolean review = ambiguous || name.isEmpty() || quantity == null || spec.isBlank();
    return new Candidate(
        raw,
        name,
        ambiguous ? "" : spec,
        quantity,
        choices,
        review ? "REVIEW" : "EXTRACTED",
        VERSION);
  }

  static boolean hasSize(String text) {
    return SIZE.matcher(text).find();
  }

  static boolean needsUnit(String value) {
    var sizes = SIZE.matcher(value);
    while (sizes.find()) {
      if (sizes.group(1) == null) {
        return true;
      }
    }
    return false;
  }

  static void validateSpec(String spec, boolean dimensionRequired) {
    String value = spec == null ? "" : spec;
    long count = SIZE.matcher(value).results().count();
    if (count > 1 || needsUnit(value) || (dimensionRequired && count != 1)) {
      throw new PurchaseService.Conflict("请明确一组实际尺寸并填写单位");
    }
  }
}
