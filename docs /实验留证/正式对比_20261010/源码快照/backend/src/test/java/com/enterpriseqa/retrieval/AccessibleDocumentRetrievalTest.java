package com.enterpriseqa.retrieval;

import com.enterpriseqa.config.AppRagProperties;
import com.enterpriseqa.document.model.TextChunk;
import com.enterpriseqa.document.repository.ChunkRepository;
import com.enterpriseqa.document.repository.InMemoryChunkRepository;
import com.enterpriseqa.embedding.OllamaEmbeddingService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

class AccessibleDocumentRetrievalTest {

    @ParameterizedTest
    @EnumSource(RetrievalMode.class)
    void inaccessibleSimilarDocumentsCannotConsumeTheCandidatePool(RetrievalMode mode) {
        var repository = spy(new InMemoryChunkRepository());
        var embedding = mock(OllamaEmbeddingService.class);
        var properties = new AppRagProperties();
        properties.setRetrievalMode(mode);
        when(embedding.embedAll(List.of("报销"))).thenReturn(List.of(new float[]{0, 0}));

        // 十个未授权近邻超过 topK=2 时的每路候选池（6）；全库先截断会遗漏允许文档。
        List<TextChunk> restricted = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            restricted.add(chunk("restricted-" + i, "restricted", i, 0));
        }
        repository.insertPending("restricted", "v1", restricted);
        repository.activateVersion("restricted", "v1");
        repository.insertPending("allowed-a", "v1", List.of(chunk("a", "allowed-a", 0, 0.1f)));
        repository.activateVersion("allowed-a", "v1");
        repository.insertPending("allowed-b", "v1", List.of(chunk("b", "allowed-b", 0, 0.2f)));
        repository.activateVersion("allowed-b", "v1");
        // 同一允许文档尚未激活的新索引也不能成为候选。
        repository.insertPending("allowed-a", "v2", List.of(chunk("pending", "allowed-a", 0, 0)));
        clearInvocations(repository);

        var result = new ChunkRetrievalService(repository, embedding, properties)
                .retrieveAcrossDocuments("报销", 2, Set.of("allowed-a", "allowed-b"));

        assertThat(result.hits()).extracting(ChunkRepository.VectorSearchHit::chunkId)
                .containsExactlyInAnyOrder("a", "b");
        verify(repository, never()).searchSimilar(any(float[].class), anyInt());
        verify(repository, never()).findAllActive();
        if (mode == RetrievalMode.BM25) {
            verifyNoInteractions(embedding);
        } else {
            verify(repository).searchSimilarInDocuments(Set.of("allowed-a", "allowed-b"), new float[]{0, 0}, 6);
        }
        if (mode != RetrievalMode.VECTOR) {
            verify(repository).findActiveByDocumentIds(Set.of("allowed-a", "allowed-b"));
        }
    }

    @ParameterizedTest
    @EnumSource(RetrievalMode.class)
    void missingOrEmptyScopeReturnsNoHitsWithoutReadingOrEmbedding(RetrievalMode mode) {
        var repository = mock(ChunkRepository.class);
        var embedding = mock(OllamaEmbeddingService.class);
        var properties = new AppRagProperties();
        properties.setRetrievalMode(mode);
        var service = new ChunkRetrievalService(repository, embedding, properties);

        assertThat(service.retrieveAcrossDocuments("报销", 5, null).hits()).isEmpty();
        assertThat(service.retrieveAcrossDocuments("报销", 5, Set.of()).hits()).isEmpty();
        assertThat(service.retrieveAcrossDocuments("报销", 5, Set.of(" ")).hits()).isEmpty();
        verifyNoInteractions(repository, embedding);
    }

    @Test
    void singleDocumentRetrievalDoesNotUseGlobalSearchAndRejectsMissingDocumentId() {
        var repository = spy(new InMemoryChunkRepository());
        var embedding = mock(OllamaEmbeddingService.class);
        var properties = new AppRagProperties();
        properties.setRetrievalMode(RetrievalMode.VECTOR);
        when(embedding.embedAll(List.of("报销"))).thenReturn(List.of(new float[]{0, 0}));
        repository.insertPending("allowed", "v1", List.of(chunk("a", "allowed", 0, 0.1f)));
        repository.activateVersion("allowed", "v1");
        repository.insertPending("other", "v1", List.of(chunk("other", "other", 0, 0)));
        repository.activateVersion("other", "v1");
        clearInvocations(repository);
        var service = new ChunkRetrievalService(repository, embedding, properties);

        assertThat(service.retrieveInDocument("allowed", "报销", 1).hits())
                .extracting(ChunkRepository.VectorSearchHit::documentId).containsExactly("allowed");
        verify(repository, never()).searchSimilar(any(float[].class), anyInt());
        clearInvocations(repository, embedding);
        assertThat(service.retrieveInDocument(null, "报销", 1).hits()).isEmpty();
        assertThat(service.retrieveInDocument(" ", "报销", 1).hits()).isEmpty();
        verifyNoInteractions(repository, embedding);
    }

    private TextChunk chunk(String id, String documentId, int index, float distance) {
        return new TextChunk(id, documentId, documentId + ".pdf", "v1", index, 1,
                "报销制度", "报销须提供有效票据", "hash-" + id, List.of(distance, 0f), false);
    }
}
