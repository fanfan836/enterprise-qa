package com.enterpriseqa.retrieval;

import com.enterpriseqa.config.AppRagProperties;
import com.enterpriseqa.document.repository.ChunkRepository;
import com.enterpriseqa.embedding.OllamaEmbeddingService;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class RequestScopedRetrievalTest {
    @Test void bm25OverrideDoesNotEmbedOrChangeDefaultVectorMode() {
        var repository=mock(ChunkRepository.class); var embedding=mock(OllamaEmbeddingService.class);
        var props=new AppRagProperties(); props.setRetrievalMode(RetrievalMode.VECTOR);
        when(repository.findActiveByDocumentId("doc")).thenReturn(List.of());
        var service=new ChunkRetrievalService(repository, embedding, props);
        assertThat(service.retrieveInDocument("doc", "请假", 5, RetrievalMode.BM25).mode()).isEqualTo(RetrievalMode.BM25);
        assertThat(props.getRetrievalMode()).isEqualTo(RetrievalMode.VECTOR);
        verify(repository).findActiveByDocumentId("doc");
        verifyNoInteractions(embedding);
    }
}
