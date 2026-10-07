package com.enterpriseqa.retrieval;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class Bm25ScorerTest {

    @Test
    void shouldRankMatchingDocumentHigher() {
        List<Bm25Scorer.Document> docs = List.of(
                new Bm25Scorer.Document("a", ChineseTokenizer.tokenize("出差报销 10 个工作日")),
                new Bm25Scorer.Document("b", ChineseTokenizer.tokenize("年终奖金发放办法"))
        );
        Map<String, Double> scores = Bm25Scorer.score(docs, ChineseTokenizer.tokenize("出差报销工作日"));
        assertThat(scores).containsKey("a");
        assertThat(scores.get("a")).isPositive();
        assertThat(scores.getOrDefault("b", 0.0)).isLessThan(scores.get("a"));
    }
}
