package com.jianzhang.purchase;

import static com.jianzhang.purchase.SpecChecks.Result.MISMATCH;
import static com.jianzhang.purchase.SpecChecks.Result.PASS;
import static com.jianzhang.purchase.SpecChecks.Result.REVIEW;

import com.jianzhang.purchase.SpecChecks.Alias;
import com.jianzhang.purchase.SpecChecks.Field;
import com.jianzhang.purchase.SpecChecks.Result;
import com.jianzhang.purchase.SpecChecks.Source;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Compare only the saved purchase text. Never supply missing values from the sales requirement. */
final class SpecComparison {
  private static final String NUMBER = "\\d{1,12}(?:\\.\\d{1,8})?";
  private static final String LENGTH = "(?:(?:mm|cm|m|inches|inch|in|毫米|厘米|米|英寸)(?![a-z]))";
  private static final String VOLUME = "(?:ml|l|毫升|升)(?![a-z])";
  private static final Pattern DIMENSIONS =
      Pattern.compile(
          "(?i)"
              + NUMBER
              + "(?:\\s*"
              + LENGTH
              + "?\\s*[x×*＊✕]\\s*"
              + NUMBER
              + "){1,2}\\s*"
              + LENGTH
              + "?");
  private static final Pattern CAPACITY = Pattern.compile("(?i)" + NUMBER + "\\s*" + VOLUME);
  private static final Pattern MEASURE =
      Pattern.compile("(?i)(" + NUMBER + ")\\s*(" + LENGTH + "|" + VOLUME + ")?");
  private static final Map<String, String> FACTORS =
      Map.ofEntries(
          Map.entry("mm", "0.1"),
          Map.entry("毫米", "0.1"),
          Map.entry("cm", "1"),
          Map.entry("厘米", "1"),
          Map.entry("m", "100"),
          Map.entry("米", "100"),
          Map.entry("in", "2.54"),
          Map.entry("inch", "2.54"),
          Map.entry("inches", "2.54"),
          Map.entry("英寸", "2.54"),
          Map.entry("ml", "1"),
          Map.entry("毫升", "1"),
          Map.entry("l", "1000"),
          Map.entry("升", "1000"));

  private SpecComparison() {}

  static String unit(String key) {
    return switch (key) {
      case "尺寸", "长", "宽", "高", "长度", "宽度", "高度", "直径", "厚度" -> "cm";
      case "容量", "容积" -> "mL";
      default -> "";
    };
  }

  static Result combine(Result left, Result right) {
    if (left == MISMATCH || right == MISMATCH) {
      return MISMATCH;
    }
    return left == REVIEW || right == REVIEW ? REVIEW : PASS;
  }

  private static String extract(String key, String raw, int requiredCount) {
    if (raw == null || raw.isBlank()) {
      return "";
    }
    String text = raw.strip().replace("颜色分类：", "颜色：").replace("颜色分类:", "颜色:");
    Pattern label =
        Pattern.compile(
            "(?:^|[\\s;；，,|/])"
                + Pattern.quote(key)
                + "\\s*[:：=]\\s*([^;；，,|/]+?)(?=\\s+[^\\s:：=]+[:：=]|[;；，,|/]|$)");
    var labelled = label.matcher(text).results().map(m -> m.group(1).strip()).toList();
    if (!labelled.isEmpty()) {
      if (labelled.size() != 1) {
        return "";
      }
      if (!key.equals("颜色")) {
        return labelled.getFirst();
      }
      text = labelled.getFirst();
    }
    if (key.equals("尺寸") || unit(key).equals("mL")) {
      var matches =
          (key.equals("尺寸") ? DIMENSIONS : CAPACITY)
              .matcher(text)
              .results()
              .map(m -> m.group().strip())
              .toList();
      if (!matches.isEmpty()) {
        return matches.size() == 1 ? matches.getFirst() : "";
      }
    }
    if (key.equals("颜色") || key.equals("色号")) {
      String rest =
          CAPACITY.matcher(DIMENSIONS.matcher(text).replaceAll(" ")).replaceAll(" ").strip();
      if (rest.matches("[\\p{L}0-9-]+") || !labelled.isEmpty()) {
        return rest;
      }
    }
    return requiredCount == 1 && !text.matches(".*[:：=].*") ? text : "";
  }

  private static Result packaging(Source source, int salePieces, int packPieces, String actual) {
    if (source == null) {
      return REVIEW;
    }
    if (source.salePieces() != salePieces || source.packPieces() != packPieces) {
      return MISMATCH;
    }
    // Explicit counts in the supplier text must agree with the verified physical pack.
    var counts = Pattern.compile("([0-9]{1,9})\\s*件装").matcher(actual).results().toList();
    if (counts.size() > 1) {
      return REVIEW;
    }
    if (!counts.isEmpty() && Integer.parseInt(counts.getFirst().group(1)) != packPieces) {
      return MISMATCH;
    }
    return PASS;
  }

  static List<Field> compare(
      Map<String, String> requirements,
      String raw,
      Source source,
      List<Alias> aliases,
      int salePieces,
      int packPieces,
      Map<String, BigDecimal> tolerances) {
    var fields = new ArrayList<Field>();
    requirements.forEach(
        (key, expected) -> {
          String actual = extract(key, raw, requirements.size());
          if (key.equals("包装") || key.equals("包装规格")) {
            Result packagingResult =
                packaging(source, salePieces, packPieces, raw == null ? "" : raw);
            fields.add(
                new Field(
                    key,
                    expected + " · 每份 " + salePieces + " 件",
                    "每包 " + packPieces + " 件",
                    packagingResult,
                    source == null ? "需选择已确认包装来源" : "按来源包装对应关系核对"));
          } else if (actual.isBlank() || expected == null || expected.isBlank()) {
            fields.add(new Field(key, expected, actual, REVIEW, "缺少明确值，请核实实购规格"));
          } else if (!unit(key).isEmpty()) {
            compareMeasure(
                fields, key, expected, actual, tolerances.getOrDefault(key, BigDecimal.ZERO));
          } else {
            boolean alias =
                source != null
                    && aliases.stream()
                        .anyMatch(
                            a ->
                                a.attribute().equals(key)
                                    && a.salesValue().equals(expected)
                                    && a.domesticValue().equals(actual));
            boolean same = expected.equals(actual);
            fields.add(
                new Field(
                    key,
                    expected,
                    actual,
                    same || alias ? PASS : MISMATCH,
                    same ? "一致" : alias ? "本来源已确认别名" : "实购值不同"));
          }
        });
    return fields;
  }

  // A unit at the end applies to all preceding bare dimensions. Axes are never sorted.
  private static List<BigDecimal> normalize(String input, String unit) {
    String[] parts = input.toLowerCase(Locale.ROOT).split("[x×*＊✕]", -1);
    if (parts.length > 3 || unit.equals("mL") && parts.length != 1) {
      return List.of();
    }
    var result = new ArrayList<BigDecimal>();
    String suffix = null;
    for (int i = parts.length - 1; i >= 0; i--) {
      var match = MEASURE.matcher(parts[i].strip());
      if (!match.matches()) {
        return List.of();
      }
      if (i == parts.length - 1) {
        suffix = match.group(2);
      }
      String current = match.group(2) == null ? suffix : match.group(2);
      if (current == null || unit.equals("mL") != current.matches(VOLUME)) {
        return List.of();
      }
      BigDecimal value = new BigDecimal(match.group(1));
      if (value.signum() <= 0) {
        return List.of();
      }
      result.addFirst(value.multiply(new BigDecimal(FACTORS.get(current))));
    }
    return result;
  }

  private static void compareMeasure(
      List<Field> fields, String key, String expected, String actual, BigDecimal tolerance) {
    String unit = unit(key);
    var target = normalize(expected, unit);
    var bought = normalize(actual, unit);
    if (target.isEmpty() || bought.isEmpty() || target.size() != bought.size()) {
      fields.add(new Field(key, expected, actual, REVIEW, "请核实单位、数值和维数"));
      return;
    }
    for (int i = 0; i < target.size(); i++) {
      BigDecimal delta = bought.get(i).subtract(target.get(i));
      String label = target.size() == 1 ? key : key + " · 第 " + (i + 1) + " 维";
      String message = "差值 " + format(delta, unit) + " · 容差 " + format(tolerance, unit);
      fields.add(
          new Field(
              label,
              format(target.get(i), unit),
              format(bought.get(i), unit),
              delta.abs().compareTo(tolerance) <= 0 ? PASS : MISMATCH,
              message));
    }
  }

  private static String format(BigDecimal value, String unit) {
    return value.stripTrailingZeros().toPlainString() + " " + unit;
  }
}
