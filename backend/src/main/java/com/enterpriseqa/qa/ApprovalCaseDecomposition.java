package com.enterpriseqa.qa;

import java.util.List;
import java.util.regex.Pattern;

/** Split only two explicit durations of the same unit and subject; never invent cases. */
public final class ApprovalCaseDecomposition {
    private static final String NUMBER = "(?:[0-9]+|[一二两三四五六七八九十百]+)";
    private static final String UNIT = "(?:个工作日|工作日|天|日)";
    private static final Pattern PAIR = Pattern.compile("(" + NUMBER + ")\\s*(" + UNIT
            + ")\\s*(?:与|和|及|、|跟)\\s*(" + NUMBER + ")\\s*(" + UNIT + ")?");
    private static final Pattern DURATION = Pattern.compile(NUMBER + "\\s*" + UNIT);
    private ApprovalCaseDecomposition() { }

    public record Case(String duration, String question) { }

    public static List<Case> split(String question) {
        if (question == null || !(question.contains("审批") || question.contains("批准"))) return List.of();
        if (!question.matches(".*(?:不同|区别|分别|比较).*")) return List.of();
        var pair = PAIR.matcher(question);
        if (!pair.find()) return List.of();
        if (pair.group(4) != null && !pair.group(2).replace("个", "").equals(pair.group(4).replace("个", ""))) return List.of();
        String before = question.substring(0, pair.start()), after = question.substring(pair.end());
        if (DURATION.matcher(before + after).find()) return List.of(); // More than two cases retain the original path.
        after = after.replaceAll("有什么不同|有何不同|有什么区别|有何区别", "要求是什么")
                .replace("分别", "");
        String first = pair.group(1) + pair.group(2);
        String second = pair.group(3) + (pair.group(4) == null ? pair.group(2) : pair.group(4));
        if (first.equals(second)) return List.of();
        return List.of(new Case(first, before + first + after), new Case(second, before + second + after));
    }
}
