package com.enterpriseqa.qa;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;

class ApprovalConditionCheckTest {
    private final List<String> source = List.of("上述各类人员，对请婚假、超过三天以上的事假的还须经人力资源管理部门审批备案。");
    @Test void unmetConditionCannotBecomeAnUnconditionalFilingDuty() {
        assertThat(ApprovalConditionCheck.problem("副职请事假2天的审批和备案是什么？",
                "需经人力资源管理部门审批备案。",source)).contains("未满足");
        assertThat(ApprovalConditionCheck.problem("请事假3天的备案是什么？",
                "需经人力资源管理部门审批备案。",source)).contains("未满足");
    }
    @Test void applicableFilingCannotBeOmittedWhenExplicitlyRequested() {
        assertThat(ApprovalConditionCheck.problem("请事假4天需要哪些审批和备案？",
                "需主管批准。",source)).contains("遗漏");
        assertThat(ApprovalConditionCheck.problem("请事假4天需要哪些审批和备案？",
                "需人力资源管理部门审批备案。",source)).isEmpty();
    }
    @Test void negativesAndConditionalQuotesDoNotImposeUnconditionalDuties() {
        assertThat(ApprovalConditionCheck.problem("请事假2天的备案是什么？",
                "本条未要求2天事假经人力资源管理部门审批备案。",source)).isEmpty();
        assertThat(ApprovalConditionCheck.problem("请事假2天的备案是什么？",
                "需主管批准；超过三天的还须经人力资源管理部门审批备案。",source)).isEmpty();
    }
    @Test void filingDoesNotReplaceApprovalByTheSameActor() {
        String question = "请事假4天需要哪些审批和备案？";
        assertThat(ApprovalConditionCheck.problem(question,
                "需主管批准；同时需人力资源管理部门备案。",source)).contains("同一主体的审批");
        assertThat(ApprovalConditionCheck.problem(question,
                "需主管批准，需人力资源管理部门备案。",source)).contains("同一主体的审批");
        assertThat(ApprovalConditionCheck.problem(question,
                "需人力资源管理部门备案并需主管审批。",source)).contains("同一主体的审批");
        assertThat(ApprovalConditionCheck.problem(question,
                "主管审批后由人力资源管理部门备案。",source)).contains("同一主体的审批");
        assertThat(ApprovalConditionCheck.problem(question,
                "需人力资源管理部门审批；向人力资源管理部门备案。",source)).isEmpty();
        assertThat(ApprovalConditionCheck.problem(question,
                "审批和备案均由人力资源管理部门办理。",source)).isEmpty();
        assertThat(ApprovalConditionCheck.problem("请事假4天如何备案？",
                "需人力资源管理部门备案。",source)).isEmpty();
    }
    @Test void thresholdAndActorComeFromEvidenceInsteadOfEnterpriseSpecificConstants() {
        var another = List.of("超过七工作日的探亲假的还须由行政部门审批备案。");
        assertThat(ApprovalConditionCheck.problem("请探亲假8工作日的备案要求？","需主管批准。",another)).contains("遗漏");
        assertThat(ApprovalConditionCheck.problem("请探亲假6工作日的备案要求？","需行政部门审批备案。",another)).contains("未满足");
    }
    @Test void AmbiguousUnitsKindsComparisonsAndExceptionsRetainUnverifiedPath() {
        assertThat(ApprovalConditionCheck.problem("请婚假2天的备案要求？","需人力资源管理部门审批备案。",source)).isEmpty();
        assertThat(ApprovalConditionCheck.problem("请事假2天与4天备案有什么不同？","需人力资源管理部门审批备案。",source)).isEmpty();
        assertThat(ApprovalConditionCheck.problem("请事假2工作日的备案要求？","需人力资源管理部门审批备案。",source)).isEmpty();
        assertThat(ApprovalConditionCheck.problem("请事假2天的备案要求？","需人力资源管理部门审批备案。",List.of(source.get(0)+"另有规定的除外。"))).isEmpty();
    }
}
