package com.enterpriseqa.retrieval;

import org.junit.jupiter.api.Test;
import java.util.Map;
import static org.assertj.core.api.Assertions.assertThat;

class DocumentIntentScopeTest {
    private final Map<String,String> names = Map.of("hr","A_劳动人事管理制度.pdf", "pay","A_工资管理制度.pdf",
            "attendance","A_考勤管理制度.pdf");
    @Test
    void explicitPolicyMustBeDistinguishedFromAnotherPolicyWithSimilarContent() {
        assertThat(DocumentIntentScope.resolve("该劳动人事制度只适用于母公司吗？",names)).containsExactly("hr");
        assertThat(DocumentIntentScope.resolve("请问工资管理制度怎么规定？",names)).containsExactly("pay");
        assertThat(DocumentIntentScope.resolve("试用员工是否适用劳动人事管理制度？",names)).containsExactly("hr");
    }
    @Test
    void genericUnknownAndComparisonQuestionsMustNotBeArbitrarilyNarrowed() {
        for (String query : new String[]{"所有员工都适用吗？","公司制度有哪些？","工资管理制度和劳动人事制度一样吗？","采购制度规定哪些程序？"}) {
            assertThat(DocumentIntentScope.resolve(query,names)).containsExactlyInAnyOrderElementsOf(names.keySet());
        }
    }
    @Test
    void multipleVersionsMustNotBeSelectedByChance() {
        var versions = Map.of("old","A_考勤制度2021.pdf","new","A_考勤制度2024.pdf");
        assertThat(DocumentIntentScope.resolve("考勤制度适用于谁？",versions)).containsExactlyInAnyOrder("old","new");
    }
    @Test
    void nameMatchingMustNeverAddUnauthorizedDocuments() {
        var allowed = Map.of("pay","A_工资管理制度.pdf");
        assertThat(DocumentIntentScope.resolve("劳动人事制度适用范围？",allowed)).containsExactly("pay");
        assertThat(DocumentIntentScope.resolve("劳动人事制度适用范围？",Map.of())).isEmpty();
    }
}
