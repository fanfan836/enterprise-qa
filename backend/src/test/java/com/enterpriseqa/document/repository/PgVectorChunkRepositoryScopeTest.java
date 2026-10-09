package com.enterpriseqa.document.repository;

import com.enterpriseqa.config.OllamaProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class PgVectorChunkRepositoryScopeTest {

    private JdbcTemplate jdbc;
    private PgVectorChunkRepository repository;

    @BeforeEach
    void setUp() {
        jdbc = mock(JdbcTemplate.class);
        var properties = new OllamaProperties();
        properties.setEmbeddingDimensions(2);
        repository = new PgVectorChunkRepository(jdbc, properties);
    }

    @Test
    void vectorQueryRestrictsAllAllowedDocumentsBeforeOrderingAndLimit() {
        repository.searchSimilarInDocuments(Set.of("allowed-b", "allowed-a"), new float[]{1, 0}, 6);
        var sql = ArgumentCaptor.forClass(String.class);
        var parameters = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).query(sql.capture(), any(RowMapper.class), parameters.capture());

        assertThat(sql.getValue()).contains("WHERE active = TRUE AND document_id IN (?, ?)");
        assertThat(sql.getValue().indexOf("document_id IN"))
                .isLessThan(sql.getValue().indexOf("ORDER BY"));
        assertThat(sql.getValue().indexOf("ORDER BY")).isLessThan(sql.getValue().indexOf("LIMIT ?"));
        assertThat(parameters.getValue()).containsExactly("[1.0,0.0]", "allowed-a", "allowed-b", "[1.0,0.0]", 6);
    }

    @Test
    void lexicalQueryUsesTheSameDocumentScopeAndBoundParameters() {
        String unusualDocumentId = "doc' OR 1=1 --";
        repository.findActiveByDocumentIds(Set.of("allowed", unusualDocumentId));
        var sql = ArgumentCaptor.forClass(String.class);
        var parameters = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).query(sql.capture(), any(RowMapper.class), parameters.capture());

        assertThat(sql.getValue()).contains("WHERE active = TRUE AND document_id IN (?, ?)")
                .doesNotContain(unusualDocumentId);
        assertThat(parameters.getValue()).containsExactly("allowed", unusualDocumentId);
    }

    @Test
    void emptyOrMissingScopeNeverExecutesAnUnrestrictedQuery() {
        assertThat(repository.searchSimilarInDocuments(Set.of(), new float[]{1, 0}, 5)).isEmpty();
        assertThat(repository.searchSimilarInDocuments(null, new float[]{1, 0}, 5)).isEmpty();
        assertThat(repository.searchSimilarInDocuments(Set.of(" "), new float[]{1, 0}, 5)).isEmpty();
        assertThat(repository.findActiveByDocumentIds(Set.of())).isEmpty();
        assertThat(repository.findActiveByDocumentIds(null)).isEmpty();
        assertThat(repository.findActiveByDocumentIds(Set.of(" "))).isEmpty();
        assertThat(repository.searchSimilarInDocument(null, new float[]{1, 0}, 5)).isEmpty();
        assertThat(repository.searchSimilarInDocument(" ", new float[]{1, 0}, 5)).isEmpty();
        verifyNoInteractions(jdbc);
    }

    @Test
    void singleDocumentSearchStillBindsOnlyThatDocument() {
        repository.searchSimilarInDocument("only-this", new float[]{1, 0}, 5);
        var sql = ArgumentCaptor.forClass(String.class);
        var parameters = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).query(sql.capture(), any(RowMapper.class), parameters.capture());

        assertThat(sql.getValue()).contains("WHERE active = TRUE AND document_id IN (?)");
        assertThat(parameters.getValue()).containsExactly("[1.0,0.0]", "only-this", "[1.0,0.0]", 5);
    }

    @Test
    void scopeDoesNotBypassEmbeddingDimensionValidation() {
        assertThatThrownBy(() -> repository.searchSimilarInDocuments(Set.of("allowed"), new float[]{1}, 5))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("维数");
        verifyNoInteractions(jdbc);
    }
}
