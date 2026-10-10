package com.enterpriseqa.document.service;

import com.enterpriseqa.common.ApiException;
import com.enterpriseqa.document.model.DocumentIndexStatus;
import com.enterpriseqa.document.model.DocumentParseStatus;
import com.enterpriseqa.document.model.DocumentPublishStatus;
import com.enterpriseqa.document.model.DocumentRecord;
import com.enterpriseqa.document.repository.InMemoryChunkRepository;
import com.enterpriseqa.document.repository.JsonDocumentRepository;
import com.enterpriseqa.config.AppStorageProperties;
import com.enterpriseqa.knowledge.KnowledgeBaseAccessService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DocumentPublishServiceTest {

    @TempDir
    Path tempDir;

    private JsonDocumentRepository documentRepository;
    private InMemoryChunkRepository chunkRepository;
    private DocumentPublishService publishService;

    @BeforeEach
    void setUp() throws Exception {
        AppStorageProperties properties = new AppStorageProperties();
        properties.setBaseDir(tempDir.toString());
        documentRepository = new JsonDocumentRepository(properties);
        documentRepository.init();
        chunkRepository = new InMemoryChunkRepository();
        KnowledgeBaseAccessService accessService = mock(KnowledgeBaseAccessService.class);
        when(accessService.isAdmin()).thenReturn(true);
        when(accessService.currentUsername()).thenReturn("admin");
        publishService = new DocumentPublishService(documentRepository, chunkRepository, accessService);
    }

    @Test
    void shouldRejectPublishWhenNotIndexed() {
        DocumentRecord record = new DocumentRecord();
        record.setId("doc-1");
        record.setParseStatus(DocumentParseStatus.PARSED);
        record.setIndexStatus(DocumentIndexStatus.NOT_INDEXED);
        record.setPublishStatus(DocumentPublishStatus.DRAFT);
        documentRepository.save(record);

        assertThatThrownBy(() -> publishService.publish("doc-1"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("索引成功");
    }

    @Test
    void shouldPublishIndexedDocument() {
        DocumentRecord record = indexedRecord("doc-2");
        documentRepository.save(record);
        seedOneChunk(record.getId());

        var response = publishService.publish("doc-2");

        assertThat(response.publishStatus()).isEqualTo(DocumentPublishStatus.PUBLISHED);
        assertThat(response.publishedAt()).isNotNull();
        assertThat(documentRepository.findById("doc-2").orElseThrow().getPublishedBy()).isEqualTo("admin");
    }

    private DocumentRecord indexedRecord(String id) {
        DocumentRecord record = new DocumentRecord();
        record.setId(id);
        record.setOriginalFilename("a.pdf");
        record.setParseStatus(DocumentParseStatus.PARSED);
        record.setIndexStatus(DocumentIndexStatus.INDEXED);
        record.setPublishStatus(DocumentPublishStatus.DRAFT);
        record.setChunkCount(1);
        record.setIndexedAt(Instant.now());
        return record;
    }

    private void seedOneChunk(String documentId) {
        float[] vector = new float[] {1f};
        java.util.List<Float> embedding = new java.util.ArrayList<>();
        for (float v : vector) {
            embedding.add(v);
        }
        var chunk = new com.enterpriseqa.document.model.TextChunk(
                "c1", documentId, "a.pdf", "v1", 1, 1, "title", "text", "hash", embedding, false
        );
        chunkRepository.insertPending(documentId, "v1", java.util.List.of(chunk));
        chunkRepository.activateVersion(documentId, "v1");
    }
}
