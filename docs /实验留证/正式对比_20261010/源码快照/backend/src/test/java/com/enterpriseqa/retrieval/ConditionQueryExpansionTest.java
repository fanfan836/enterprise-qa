package com.enterpriseqa.retrieval;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class ConditionQueryExpansionTest {
    @Test
    void generalizingUpperLimitQuestionsShouldAlsoRetrieveExecutionRequirements() {
        String query = "各分公司能一律按交通费最高标准报销吗？";
        assertThat(ConditionQueryExpansion.expand(query,true)).startsWith(query).contains("标准执行条件", "实施细则");
        assertThat(ConditionQueryExpansion.expand("住宿费用都能按上限支付吗？",true)).contains("实施细则");
    }
    @Test
    void numericalLookupAndUnrelatedFullAmountQuestionsMustRemainUnchanged() {
        for (String query : new String[]{"北京其他员工住宿上限多少？", "所有员工都适用考勤制度吗？", "病假工资全额发放吗？", "出差几天内报销？"}) {
            assertThat(ConditionQueryExpansion.expand(query,true)).isEqualTo(query);
        }
    }
    @Test
    void disabledFeatureMustPreserveOriginalQuery() {
        String query = "子公司员工都能按集团上限全额报销吗？";
        assertThat(ConditionQueryExpansion.expand(query,false)).isEqualTo(query);
        assertThat(ConditionQueryExpansion.expand(null,true)).isNull();
    }
}
