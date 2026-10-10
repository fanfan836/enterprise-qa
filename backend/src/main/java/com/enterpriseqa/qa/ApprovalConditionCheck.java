package com.enterpriseqa.qa;

import java.util.List;
import java.util.regex.Pattern;

/** Conservative check of an explicitly written duration-conditioned leave filing rule. */
public final class ApprovalConditionCheck {
    private static final String NUM = "([0-9]+|[一二两三四五六七八九十百]+)";
    private static final String UNIT = "(个工作日|工作日|天|日)";
    private static final Pattern DURATION = Pattern.compile(NUM + "\\s*" + UNIT);
    private static final Pattern RULE = Pattern.compile("超过" + NUM + UNIT
            + "(?:以上)?的([\\p{IsHan}]{1,6}假)(?:的)?(?:还须|须|需|应)(?:经|由)([\\p{IsHan}]{2,24}?)审批备案");
    private ApprovalConditionCheck() { }

    public static String problem(String question, String answer, List<String> citedTexts) {
        if (question == null || !question.contains("备案")) return "";
        var duration = DURATION.matcher(question.replaceAll("\\s+", ""));
        if (!duration.find()) return "";
        Integer days = ApprovalThresholdCheck.number(duration.group(1));
        String unit = duration.group(2).replace("个", "");
        if (duration.find() || days == null) return ""; // A comparison needs separate case judgments.
        for (String source : citedTexts) {
            String text = source.replaceAll("\\s+", "");
            if (text.contains("除外") || text.contains("例外") || text.contains("另有规定")) continue;
            var rule = RULE.matcher(text);
            while (rule.find()) {
                String preceding = text.substring(Math.max(0, rule.start() - 12), rule.start());
                if (preceding.matches(".*(?:不得|禁止|无需|不需).*")) continue;
                Integer threshold = ApprovalThresholdCheck.number(rule.group(1));
                String kind = rule.group(3), actor = rule.group(4);
                if (threshold == null || !unit.equals(rule.group(2).replace("个", "")) || !question.contains(kind)) continue;
                // Ambiguous additional filing requirements retain the unverified path.
                if (text.contains(kind + "均") || text.contains(kind + "一律")) continue;
                boolean positive = false, unconditional = false, actorApproval = false;
                String actorName = actor.replace("管理", "");
                Pattern approvalByActor = Pattern.compile(Pattern.quote(actorName)
                        + "(?:的)?(?:进行|办理|负责|另行|还须|还需|还应|须|需|应)?(?:审批|批准)"
                        + "|(?:审批|批准)(?:和备案|及备案|、备案)?(?:均)?(?:须|需|应)?(?:经|由)"
                        + Pattern.quote(actorName));
                for (String clause : answer.replace("管理", "").split("[。；;\\n]")) {
                    if (clause.matches(".*(?:无需|不需|不用|不涉及|不能要求|未要求|未规定).*")) continue;
                    actorApproval |= approvalByActor.matcher(clause).find();
                    if (!clause.contains(actorName) || !clause.contains("备案")) continue;
                    positive = true;
                    boolean preservesCondition = clause.contains("超过") && DURATION.matcher(clause).find();
                    // Generic statements with an explicit conditional marker do not impose a duty on this case.
                    preservesCondition |= clause.contains("超过") && (clause.contains("才") || clause.contains("若") || clause.contains("如果"));
                    if (!preservesCondition) unconditional = true;
                }
                if (days <= threshold && unconditional) return "未满足引用原文的" + kind + "备案时长条件，却无条件要求备案。原文：" + rule.group();
                if (days > threshold && !positive) return "问题明确询问备案，但遗漏引用原文适用的审批备案要求。原文：" + rule.group();
                if (days > threshold && positive && !actorApproval
                        && (question.contains("审批") || question.contains("批准"))) {
                    return "问题询问审批和备案，但仅保留备案，遗漏原文同一主体的审批行为。原文：" + rule.group();
                }
            }
        }
        return "";
    }
}
