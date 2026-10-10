package com.enterpriseqa.retrieval;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RetrievalModeTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void shouldDeserializeLowercaseJson() throws Exception {
        assertThat(objectMapper.readValue("\"hybrid\"", RetrievalMode.class)).isEqualTo(RetrievalMode.HYBRID);
        assertThat(objectMapper.readValue("\"vector\"", RetrievalMode.class)).isEqualTo(RetrievalMode.VECTOR);
        assertThat(objectMapper.readValue("\"bm25\"", RetrievalMode.class)).isEqualTo(RetrievalMode.BM25);
    }

    @Test
    void shouldSerializeLowercaseJson() throws Exception {
        assertThat(objectMapper.writeValueAsString(RetrievalMode.HYBRID)).isEqualTo("\"hybrid\"");
    }
}
