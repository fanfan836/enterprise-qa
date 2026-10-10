package com.enterpriseqa.qa;

import java.util.List;
import java.util.regex.Pattern;

/** Optional generation guidance; never inserts a policy threshold or approval authority. */
public final class ApprovalAnswerFocus {
    private static final Pattern THRESHOLD = Pattern.compile("(?:超过|以内|以下|以上|不超过|至少)");
    private static final Pattern DURATION = Pattern.compile("(?:\\d+|[一二三四五六七八九十半]+)\\s*(?:个工作日|工作日|天|日)");
    private ApprovalAnswerFocus() { }

    public static boolean applies(String question, List<String> evidenceTexts) {
        if (question == null || !(question.contains("审批") || question.contains("批准"))) return false;
        if (!DURATION.matcher(question).find()) return false;
        return evidenceTexts.stream().anyMatch(text -> text != null
                && (text.contains("批准") || text.contains("审批"))
                && DURATION.matcher(text).find() && THRESHOLD.matcher(text).find());
    }

    public static String instruction() {
        return "\n\n【审批条件回答重点】先按证据确认适用人员、制度规定的时长阈值及比较边界，再分别判断问题中的个案。"
                + "用户给出的个案天数不是制度阈值，不得用个案数字改写‘以内’或‘超过’的界限。"
                + "保留原文‘还须’‘另须’表示的追加审批，不能用后一级批准替代前一级批准。"
                + "不同假别的备案条件应以条件句说明；问题未明确假别时，不得无条件套用特定假别的要求。"
                + "只使用证据中的阈值和审批人；cite 指向支持这些条件的原文。"
                + "answer先逐字摘录支持时长阈值及追加审批关系的最短原句，再分别回答每个个案。"
                + "个案句采用‘请假某天数，需某审批人批准’的表达，不在个案天数后添加‘以内’或‘含’。"
                + "问题明确询问审批和备案时，两部分都必须回答，不能只列审批人。"
                + "原文同一主体承担‘审批备案’时，不能缩成仅‘备案’，其他主体的批准不能代替该主体的审批。"
                + "引用条件后须说明当前个案是否触发该项；未触发时仅说明本条条件未触发，不推断其他条款也没有要求。";
    }
}
