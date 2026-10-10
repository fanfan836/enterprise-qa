package com.enterpriseqa.document.service;

import com.enterpriseqa.common.ApiException;
import com.enterpriseqa.config.AppIndexProperties;
import com.enterpriseqa.config.AppStorageProperties;
import com.enterpriseqa.document.model.DocumentIndexStatus;
import com.enterpriseqa.document.model.DocumentPage;
import com.enterpriseqa.document.model.DocumentParseStatus;
import com.enterpriseqa.document.model.DocumentRecord;
import com.enterpriseqa.document.repository.InMemoryChunkRepository;
import com.enterpriseqa.document.repository.JsonDocumentRepository;
import com.enterpriseqa.embedding.OllamaEmbeddingService;
import com.enterpriseqa.document.service.DocumentPublishService;
import com.enterpriseqa.config.AppRagProperties;
import com.enterpriseqa.knowledge.KnowledgeBaseAccessService;
import com.enterpriseqa.retrieval.ChunkRetrievalService;
import com.enterpriseqa.retrieval.RetrievalMode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DocumentIndexServiceTest {

    @TempDir
    Path tempDir;

    private JsonDocumentRepository documentRepository;
    private InMemoryChunkRepository chunkRepository;
    private DocumentIndexService documentIndexService;
    private OllamaEmbeddingService ollamaEmbeddingService;

    @BeforeEach
    void setUp() throws Exception {
        AppStorageProperties storageProperties = new AppStorageProperties();
        storageProperties.setBaseDir(tempDir.toString());
        documentRepository = new JsonDocumentRepository(storageProperties);
        documentRepository.init();
        chunkRepository = new InMemoryChunkRepository();

        AppIndexProperties indexProperties = new AppIndexProperties();
        indexProperties.setChunkSize(100);
        indexProperties.setChunkOverlap(10);
        TextChunkerService textChunkerService = new TextChunkerService(indexProperties);

        ollamaEmbeddingService = mock(OllamaEmbeddingService.class);
        when(ollamaEmbeddingService.embeddingModel()).thenReturn("test-embedding");
        when(ollamaEmbeddingService.embedAll(anyList())).thenAnswer(invocation -> {
            List<String> inputs = invocation.getArgument(0);
            float[] vector = new float[1024];
            vector[0] = 0.1f;
            return inputs.stream().map(text -> vector.clone()).toList();
        });

        KnowledgeBaseAccessService accessService = mock(KnowledgeBaseAccessService.class);
        org.mockito.Mockito.when(accessService.accessibleDocumentIds()).thenAnswer(invocation ->
                documentRepository.findAll().stream()
                        .map(DocumentRecord::getId)
                        .collect(java.util.stream.Collectors.toSet()));

        DocumentPublishService publishService = mock(DocumentPublishService.class);
        org.mockito.Mockito.when(publishService.isQueryable(org.mockito.ArgumentMatchers.any())).thenReturn(true);
        org.mockito.Mockito.doNothing().when(publishService).markDraftAfterContentChange(org.mockito.ArgumentMatchers.any());

        AppRagProperties ragProperties = new AppRagProperties();
        ragProperties.setRetrievalMode(RetrievalMode.VECTOR);
        ChunkRetrievalService chunkRetrievalService = new ChunkRetrievalService(
                chunkRepository, ollamaEmbeddingService, ragProperties);

        documentIndexService = new DocumentIndexService(
                documentRepository,
                chunkRepository,
                textChunkerService,
                ollamaEmbeddingService,
                accessService,
                publishService,
                chunkRetrievalService
        );
    }

    @Test
    void shouldIndexDocumentAndSkipDuplicateRuns() {
        DocumentRecord record = buildParsedRecord();
        documentRepository.save(record);

        var first = documentIndexService.indexDocument(record.getId());
        var second = documentIndexService.indexDocument(record.getId());

        assertThat(first.skipped()).isFalse();
        assertThat(first.chunkCount()).isEqualTo(1);
        assertThat(first.indexStatus()).isEqualTo(DocumentIndexStatus.INDEXED);
        assertThat(second.skipped()).isTrue();
        verify(ollamaEmbeddingService, times(1)).embedAll(anyList());
        assertThat(chunkRepository.findActiveByDocumentId(record.getId())).hasSize(1);
        assertThat(chunkRepository.findActiveByDocumentId(record.getId()).get(0).originalFilename())
                .isEqualTo("policy.pdf");
    }

    @Test
    void shouldVersionChunkingModesIndependentlyAndKeepSelectedModeOnRetry() {
        DocumentRecord record = buildParsedRecord();
        documentRepository.save(record);
        var fixed = documentIndexService.indexDocument(record.getId());
        var policy = documentIndexService.indexDocument(record.getId(), "policy");
        var retry = documentIndexService.indexDocument(record.getId());
        var table = documentIndexService.indexDocument(record.getId(), "policy_table");
        var tableRetry = documentIndexService.indexDocument(record.getId());
        var restored = documentIndexService.indexDocument(record.getId(), "fixed");

        assertThat(policy.indexVersionKey()).isNotEqualTo(fixed.indexVersionKey());
        assertThat(retry.skipped()).isTrue();
        assertThat(retry.indexVersionKey()).isEqualTo(policy.indexVersionKey());
        assertThat(table.indexVersionKey()).isNotIn(fixed.indexVersionKey(), policy.indexVersionKey());
        assertThat(tableRetry.skipped()).isTrue();
        assertThat(tableRetry.indexVersionKey()).isEqualTo(table.indexVersionKey());
        assertThat(restored.indexVersionKey()).isEqualTo(fixed.indexVersionKey());
        assertThat(documentRepository.findById(record.getId()).orElseThrow().getChunkingMode()).isEqualTo("fixed");
    }

    @Test
    void shouldRejectUnknownModeWithoutChangingExistingIndex() {
        DocumentRecord record = buildParsedRecord();
        documentRepository.save(record);
        var existing = documentIndexService.indexDocument(record.getId());
        assertThatThrownBy(() -> documentIndexService.indexDocument(record.getId(), "unknown"))
                .isInstanceOf(ApiException.class);
        assertThat(documentRepository.findById(record.getId()).orElseThrow().getIndexVersionKey())
                .isEqualTo(existing.indexVersionKey());
    }

    @Test
    void shouldKeepOldActiveChunksWhenReindexFails() {
        DocumentRecord record = buildParsedRecord();
        documentRepository.save(record);
        documentIndexService.indexDocument(record.getId());
        assertThat(chunkRepository.countActiveByDocumentId(record.getId())).isEqualTo(1);

        DocumentRecord stale = documentRepository.findById(record.getId()).orElseThrow();
        stale.setIndexVersionKey("stale-key");
        documentRepository.save(stale);

        when(ollamaEmbeddingService.embedAll(anyList()))
                .thenThrow(new ApiException(HttpStatus.BAD_GATEWAY, "模型不可用"));

        assertThatThrownBy(() -> documentIndexService.indexDocument(stale.getId()))
                .isInstanceOf(ApiException.class);

        assertThat(chunkRepository.countActiveByDocumentId(stale.getId())).isEqualTo(1);
        DocumentRecord after = documentRepository.findById(stale.getId()).orElseThrow();
        assertThat(after.getIndexStatus()).isEqualTo(DocumentIndexStatus.INDEXED);
        assertThat(after.getIndexMessage()).contains("保留旧有效索引");
    }

    private DocumentRecord buildParsedRecord() {
        DocumentRecord record = new DocumentRecord();
        record.setId("doc-test-1");
        record.setOriginalFilename("policy.pdf");
        record.setStorageFilename("doc-test-1.pdf");
        record.setFileHash("abc123");
        record.setFileSizeBytes(100);
        record.setParseStatus(DocumentParseStatus.PARSED);
        record.setParseMessage("ok");
        record.setTotalPages(1);
        record.setPages(List.of(new DocumentPage(1, "Policy content for indexing", true)));
        record.setIndexStartPage(1);
        record.setIndexEndPage(1);
        record.setUploadedAt(Instant.now());
        record.setParsedAt(Instant.now());
        return record;
    }
}
