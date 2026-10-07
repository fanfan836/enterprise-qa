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
}
