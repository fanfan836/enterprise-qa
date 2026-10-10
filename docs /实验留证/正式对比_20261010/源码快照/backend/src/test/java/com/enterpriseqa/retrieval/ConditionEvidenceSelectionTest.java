package com.enterpriseqa.retrieval;

import com.enterpriseqa.document.repository.ChunkRepository.VectorSearchHit;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;

class ConditionEvidenceSelectionTest {
    private VectorSearchHit hit(String id,String doc,String text) {
        return new VectorSearchHit(id,doc,"policy.pdf",1,5,"条款",text,0.2);
    }
    @Test
    void lexicalExecutionClauseMustGetOneSlotWithoutDuplicatingOrIncreasingTopK() {
        var table = hit("a","d","住宿表");var condition = hit("b","d","各单位应制定实施细则");
        assertThat(ConditionEvidenceSelection.select(List.of(table),List.of(condition),2)).containsExactly(condition,table);
        assertThat(ConditionEvidenceSelection.select(List.of(table,condition),List.of(condition),2)).containsExactly(condition,table);
        assertThat(ConditionEvidenceSelection.select(List.of(table),List.of(condition),1)).containsExactly(condition);
    }
    @Test
    void unrelatedDocumentOrNonConditionMustNotBePromoted() {
        var table = hit("a","d","住宿表");
        assertThat(ConditionEvidenceSelection.select(List.of(table),List.of(hit("b","other","实施细则")),1)).containsExactly(table);
        assertThat(ConditionEvidenceSelection.select(List.of(table),List.of(hit("b","d","其他职级表格")),1)).containsExactly(table);
        assertThat(ConditionEvidenceSelection.select(List.of(),List.of(table),1)).isEmpty();
    }
}
