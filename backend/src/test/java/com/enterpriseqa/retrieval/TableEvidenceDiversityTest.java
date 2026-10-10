package com.enterpriseqa.retrieval;

import com.enterpriseqa.document.repository.ChunkRepository.VectorSearchHit;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;

class TableEvidenceDiversityTest {
    private VectorSearchHit hit(String id, String doc, int page, String text) {
        return new VectorSearchHit(id, doc, "source.pdf", 1, page, "source", text, 0.2);
    }

    @Test
    void repeatedTableRepresentationsShouldYieldToQualifyingClauseWithoutLosingTopRank() {
        var first = hit("1", "d", 7, "人工复核表格转写 北京其他员工550");
        var second = hit("2", "d", 7, "附件2 原始表格");
        var third = hit("3", "d", 7, "人工复核表格转写 上海公司领导850");
        var condition = hit("4", "d", 5, "第三十条 各单位制定实施细则，不得简单执行上限");
        assertThat(TableEvidenceDiversity.select(List.of(first,second,third,condition), 3))
                .containsExactly(first,second,condition);
    }

    @Test
    void shouldKeepDistinctClausesOnSamePageAndAvoidGroupingDifferentDocuments() {
        var first = hit("1", "d", 7, "人工复核表格转写");
        var second = hit("2", "d", 7, "人工复核表格转写");
        var otherDoc = hit("3", "other", 7, "人工复核表格转写");
        var clause = hit("4", "d", 7, "第十九条 适用条件");
        var rows = List.of(first,second,otherDoc,clause);
        assertThat(TableEvidenceDiversity.select(rows, 4)).containsExactlyElementsOf(rows);
    }

    @Test
    void sparsePoolShouldBackfillDeferredRowsAndNeverIncreaseRequestedCount() {
        var rows = List.of(hit("1", "d", 7, "人工复核表格转写"), hit("2", "d", 7, "人工复核表格转写"),
                hit("3", "d", 7, "人工复核表格转写"));
        assertThat(TableEvidenceDiversity.select(rows, 5)).containsExactlyElementsOf(rows);
        assertThat(TableEvidenceDiversity.select(rows, 1)).containsExactly(rows.get(0));
    }
}
