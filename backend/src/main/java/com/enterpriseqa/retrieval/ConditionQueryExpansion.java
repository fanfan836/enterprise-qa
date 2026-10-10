package com.enterpriseqa.retrieval;

/** Domain intent expansion for retrieval only; never supplies a policy answer or source. */
public final class ConditionQueryExpansion {
    private ConditionQueryExpansion() { }

    public static String expand(String query, boolean enabled) {
        if (!enabled || query == null || query.isBlank()) return query;
        if (hasUpperLimitExecutionIntent(query)) return query + " 标准执行条件 实施细则";
        return query;
    }

    public static boolean hasUpperLimitExecutionIntent(String query) {
        if (query == null || query.isBlank()) return false;
        boolean upperLimit = query.contains("上限") || query.contains("最高标准");
        boolean reimbursement = query.contains("报销") || query.contains("差旅") || query.contains("住宿");
        boolean generalization = query.matches("(?s).*(全额|直接|统一|都能|全部|所有|一律).*?");
        return upperLimit && reimbursement && generalization;
    }
}
