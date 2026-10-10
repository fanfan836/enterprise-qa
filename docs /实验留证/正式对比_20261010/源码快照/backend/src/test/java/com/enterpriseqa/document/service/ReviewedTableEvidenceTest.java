package com.enterpriseqa.document.service;

import com.enterpriseqa.config.AppIndexProperties;
import com.enterpriseqa.document.model.DocumentPage;
import com.enterpriseqa.document.model.DocumentRecord;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ReviewedTableEvidenceTest {
    private DocumentRecord source(String hash, int end) {
        var doc = new DocumentRecord();
        doc.setOriginalFilename("travel.pdf"); doc.setFileHash(hash);
        doc.setIndexStartPage(2); doc.setIndexEndPage(end);
        doc.setPages(List.of(new DocumentPage(7, "附件2\n原始表格文本", true)));
        return doc;
    }

    private String reviewedHash() throws Exception {
        try (var input = getClass().getResourceAsStream("/reviewed-tables.json")) {
            return new ObjectMapper().readTree(input).get("tables").get(0).get("fileHash").asText();
        }
    }

    @Test
    void shouldKeepRankRegionAndUnitInSameEvidenceAndRetainOriginal() throws Exception {
        var chunker = new TextChunkerService(new AppIndexProperties());
        var doc = source(reviewedHash(), 7);
        var drafts = chunker.chunkDocument(doc, "policy_table");
        assertThat(drafts).hasSize(10);
        assertThat(drafts.get(0).text()).contains("原始表格文本");
        assertThat(drafts.stream().filter(d -> d.text().contains("人员职级：其他员工")
                && d.text().contains("北京"))).singleElement().satisfies(d -> {
                    assertThat(d.text()).contains("550元/人·天", "上限", "人工复核", "原PDF第7页", "按结算价格据实报销");
                    assertThat(d.text()).doesNotContain("850", "700");
                    assertThat(d.pageNumber()).isEqualTo(7);
                });
        assertThat(drafts).extracting(TextChunkerService.ChunkDraft::chunkIndex)
                .containsExactly(1,2,3,4,5,6,7,8,9,10);
    }

    @Test
    void differentPdfMustNotReceiveReviewedTableEvenWithSameFilename() {
        var chunker = new TextChunkerService(new AppIndexProperties());
        var doc = source("b".repeat(64), 7);
        assertThat(chunker.chunkDocument(doc, "policy_table"))
                .isEqualTo(chunker.chunkDocument(doc, "policy"));
    }

    @Test
    void excludedPageMustNotLeakThroughTableRegistry() throws Exception {
        var chunker = new TextChunkerService(new AppIndexProperties());
        assertThat(chunker.chunkDocument(source(reviewedHash(), 6), "policy_table")).isEmpty();
    }
}
