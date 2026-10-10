package com.enterpriseqa.document.service;

import com.enterpriseqa.config.AppIndexProperties;
import com.enterpriseqa.document.model.DocumentPage;
import com.enterpriseqa.document.model.DocumentRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TextChunkerServiceTest {

    private TextChunkerService textChunkerService;

    @BeforeEach
    void setUp() {
        AppIndexProperties properties = new AppIndexProperties();
        properties.setChunkSize(10);
        properties.setChunkOverlap(2);
        textChunkerService = new TextChunkerService(properties);
    }

    @Test
    void shouldChunkWithinSelectedPageRangeAndPreservePageNumbers() {
        DocumentRecord record = new DocumentRecord();
        record.setOriginalFilename("policy.pdf");
        record.setIndexStartPage(2);
        record.setIndexEndPage(2);
        record.setPages(List.of(
                new DocumentPage(1, "skip page", true),
                new DocumentPage(2, "ABCDEFGHIJKLMNOP", true),
                new DocumentPage(3, "skip page", true)
        ));

        List<TextChunkerService.ChunkDraft> drafts = textChunkerService.chunkDocument(record);

        assertThat(drafts).isNotEmpty();
        assertThat(drafts).allMatch(draft -> draft.pageNumber() == 2);
        assertThat(drafts.get(0).chunkIndex()).isEqualTo(1);
        assertThat(drafts.get(0).title()).contains("第2页");
        assertThat(drafts.get(0).contentHash()).isNotBlank();
    }

    @Test
    void shouldNotMergeTextAcrossPages() {
        DocumentRecord record = new DocumentRecord();
        record.setOriginalFilename("policy.pdf");
        record.setIndexStartPage(1);
        record.setIndexEndPage(2);
        record.setPages(List.of(
                new DocumentPage(1, "AAAAAAAAAA", true),
                new DocumentPage(2, "BBBBBBBBBB", true)
        ));

        List<TextChunkerService.ChunkDraft> drafts = textChunkerService.chunkDocument(record);

        assertThat(drafts.stream().anyMatch(d -> d.text().contains("A") && d.text().contains("B"))).isFalse();
        assertThat(drafts.stream().filter(d -> d.pageNumber() == 1)).isNotEmpty();
        assertThat(drafts.stream().filter(d -> d.pageNumber() == 2)).isNotEmpty();
    }

    @Test
    void policyModeShouldKeepCrossPageConditionWithItsArticleAndPageAnchors() {
        AppIndexProperties properties = new AppIndexProperties();
        properties.setChunkSize(500);
        var chunker = new TextChunkerService(properties);
        var record = new DocumentRecord();
        record.setOriginalFilename("policy.pdf");
        record.setIndexStartPage(2);
        record.setIndexEndPage(3);
        record.setPages(List.of(
                new DocumentPage(1, "第一条 不可访问的范围", true),
                new DocumentPage(2, "第二条 员工出差按标准报销。\n2 / 3", true),
                new DocumentPage(3, "但超标准部分经批准后另行处理。\n第三条 各单位制定实施细则。", true)));

        var drafts = chunker.chunkDocument(record, "policy");

        assertThat(drafts).hasSize(2);
        assertThat(drafts.get(0).text()).contains("第二条", "经批准", "原PDF第2页", "原PDF第3页");
        assertThat(drafts.get(0).title()).contains("第2–3页");
        assertThat(drafts.get(0).pageNumber()).isEqualTo(2);
        assertThat(drafts.get(0).text()).doesNotContain("第三条", "不可访问", "2 / 3");
        assertThat(drafts.get(1).text()).contains("第三条", "实施细则");
    }

    @Test
    void policyModeShouldSeparateAppendixAndRetainLabelsWhenSplittingLongArticles() {
        var record = new DocumentRecord();
        record.setOriginalFilename("policy.pdf");
        record.setIndexStartPage(1);
        record.setIndexEndPage(2);
        record.setPages(List.of(
                new DocumentPage(1, "第一条 " + "条件".repeat(80), true),
                new DocumentPage(2, "附件2\n住宿标准\n其他员工 550", true)));

        var drafts = textChunkerService.chunkDocument(record, "policy");

        assertThat(drafts.stream().filter(d -> d.pageNumber() == 1)).allMatch(d -> d.text().contains("【第一条】"));
        assertThat(drafts.stream().filter(d -> d.pageNumber() == 2)).isNotEmpty();
        assertThat(drafts).noneMatch(d -> d.text().contains("第一条") && d.text().contains("550"));
    }
}
