package com.enterpriseqa.qa;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class ApprovalCaseDecompositionTest {
    @Test void preservesSubjectLeaveTypeAndRequestedProcedures() {
        var cases = ApprovalCaseDecomposition.split("中层副职请事假2天与4天的审批和备案有什么不同？");
        assertThat(cases).extracting(ApprovalCaseDecomposition.Case::duration).containsExactly("2天","4天");
        assertThat(cases).extracting(ApprovalCaseDecomposition.Case::question).containsExactly(
                "中层副职请事假2天的审批和备案要求是什么？", "中层副职请事假4天的审批和备案要求是什么？");
    }
    @Test void mixedUnitsSubjectsAndThreeCasesRetainOriginalPath() {
        for (String query : new String[]{"请假2天与4工作日的审批有什么不同？", "副职请假2天与正职请假4天的审批有什么不同？",
                "请假2天与4天及6天的审批有什么不同？", "请假2天的审批是什么？", "出差2天与4天费用有什么不同？"}) {
            assertThat(ApprovalCaseDecomposition.split(query)).isEmpty();
        }
    }
    @Test void supportsSameWorkdayUnitsAndDoesNotInventThresholds() {
        var cases = ApprovalCaseDecomposition.split("员工请假二个工作日和四个工作日分别需要谁批准？");
        assertThat(cases).extracting(ApprovalCaseDecomposition.Case::duration).containsExactly("二个工作日","四个工作日");
        assertThat(cases).extracting(ApprovalCaseDecomposition.Case::question).allMatch(q -> !q.contains("三"));
    }
}
