package com.enterpriseqa.qa;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class ApprovalThresholdCheckTest {
    private final List<String> source = List.of("休假在三天以内由主管批准，超过三天还须经理批准。");
    @Test void individualCasesAreNotMisclassifiedAsPolicyThresholds() {
        assertThat(ApprovalThresholdCheck.problem("请假2天由主管批准，4天还須经理批准。",source)).isEmpty();
        assertThat(ApprovalThresholdCheck.problem("3天以内由主管批准，超过3天还须经理批准。",source)).isEmpty();
    }
    @Test void inventedThresholdsAndContradictoryInclusionAreRejected() {
        assertThat(ApprovalThresholdCheck.problem("2天（含）以内由主管批准。",source)).isNotEmpty();
        assertThat(ApprovalThresholdCheck.problem("超过3天（含）由经理批准。",source)).contains("冲突");
        assertThat(ApprovalThresholdCheck.problem("至少3天由经理批准。",source)).isNotEmpty();
    }
    @Test void UnitsAndCitationSupportMustBePreserved() {
        var workdays = List.of("十五个工作日内提交申请并审批。");
        assertThat(ApprovalThresholdCheck.problem("15工作日内提交申请。",workdays)).isEmpty();
        assertThat(ApprovalThresholdCheck.problem("15天内提交申请。",workdays)).isNotEmpty();
        assertThat(ApprovalThresholdCheck.problem("3天以内审批。",List.of("需经理批准。"))).isNotEmpty();
    }
}
