package com.enterpriseqa.qa;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** A narrow consistency guard for explicit duration bounds, not a semantic correctness score. */
public final class ApprovalThresholdCheck {
    private static final Pattern BOUND = Pattern.compile(
            "(?:(不超过|未超过|超过|至少|不足|不到)\\s*)?([0-9]+|[零〇一二两三四五六七八九十百]+)\\s*"
            + "(个工作日|工作日|天|日)\\s*(?:[（(](含)[）)])?\\s*(以内|以下|以上|内)?");
    private ApprovalThresholdCheck() { }

    public static String problem(String answer, List<String> citedTexts) {
        Set<String> supported = new HashSet<>();
        citedTexts.forEach(text -> supported.addAll(bounds(text, false)));
        for (String bound : bounds(answer, true)) {
            if (bound.startsWith("CONFLICT:")) return "严格超过与包含边界冲突";
            if (!supported.contains(bound)) return "回答包含引用原文未支持的时长界限";
        }
        return "";
    }

    private static Set<String> bounds(String text, boolean checkInclusive) {
        Set<String> result = new HashSet<>();
        if (text == null) return result;
        var matcher = BOUND.matcher(text);
        while (matcher.find()) {
            String prefix = matcher.group(1), suffix = matcher.group(5);
            if (prefix == null && suffix == null) continue; // An individual case is not a rule bound.
            String relation = prefix == null ? suffix : prefix;
            String operator = switch (relation) {
                case "超过" -> ">";
                case "不足", "不到" -> "<";
                case "至少", "以上" -> ">=";
                case "不超过", "未超过", "以内", "内" -> "<=";
                default -> relation; // Do not assume that every use of 以下 includes the boundary.
            };
            Integer value = number(matcher.group(2));
            if (value == null) continue; // Unsupported numerals are deliberately left unchecked.
            String unit = matcher.group(3).replace("个工作日", "工作日");
            String key = operator + value + unit;
            if (checkInclusive && matcher.group(4) != null && (operator.equals(">") || operator.equals("<"))) {
                result.add("CONFLICT:" + key);
            } else result.add(key);
        }
        return result;
    }

    static Integer number(String text) {
        if (text.matches("[0-9]+")) {
            try { return Integer.valueOf(text); } catch (NumberFormatException e) { return null; }
        }
        int total = 0, digit = 0;
        for (char c : text.toCharArray()) {
            if (c == '十' || c == '百') {
                total += (digit == 0 ? 1 : digit) * (c == '十' ? 10 : 100);
                digit = 0;
            } else {
                digit = switch (c) {
                    case '零', '〇' -> 0;
                    case '一' -> 1; case '二', '两' -> 2; case '三' -> 3;
                    case '四' -> 4; case '五' -> 5; case '六' -> 6;
                    case '七' -> 7; case '八' -> 8; case '九' -> 9;
                    default -> -1;
                };
                if (digit < 0) return null;
            }
        }
        return total + digit;
    }
}
