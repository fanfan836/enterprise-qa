package com.enterpriseqa.qa;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;

class ApprovalAnswerFocusTest {
    @Test void durationApprovalQuestionWithThresholdEvidenceTriggersGuidance() {
        assertThat(ApprovalAnswerFocus.applies("请假2天与4天的审批有什么不同？",
                List.of("休假在三天以内由主管批准，超过三天还须经理批准。"))).isTrue();
        assertThat(ApprovalAnswerFocus.applies("请假十个工作日怎么批准？",
                List.of("五个工作日以内由负责人批准。"))).isTrue();
    }
    @Test void unrelatedOrUnqualifiedEvidenceDoesNotTriggerGuidance() {
        assertThat(ApprovalAnswerFocus.applies("住宿上限是多少？",List.of("三天以内由主管批准。"))).isFalse();
        assertThat(ApprovalAnswerFocus.applies("请假2天怎么审批？",List.of("需主管批准。"))).isFalse();
        assertThat(ApprovalAnswerFocus.applies("请假2天怎么审批？",List.of("三天以内报销。"))).isFalse();
        assertThat(ApprovalAnswerFocus.applies("审批流程是什么？",List.of("三天以内由主管批准。"))).isFalse();
    }
}
