package com.enterpriseqa.retrieval;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Okapi BM25 打分（内存实现，适用于单文档或中小规模片段集）。
 */
public final class Bm25Scorer {

    private static final double K1 = 1.2;
    private static final double B = 0.75;

    private Bm25Scorer() {
    }

    public static Map<String, Double> score(List<Document> documents, List<String> queryTokens) {
        if (documents.isEmpty() || queryTokens.isEmpty()) {
            return Map.of();
        }
        int docCount = documents.size();
        double avgDocLen = documents.stream().mapToInt(Document::length).average().orElse(0.0);
        if (avgDocLen <= 0) {
            avgDocLen = 1.0;
        }

        Map<String, Integer> docFreq = new HashMap<>();
        for (String token : queryTokens) {
            int count = 0;
            for (Document doc : documents) {
                if (doc.termFrequency(token) > 0) {
                    count++;
                }
            }
            docFreq.put(token, count);
        }

        Map<String, Double> scores = new HashMap<>();
        for (Document doc : documents) {
            double score = 0.0;
            for (String token : queryTokens) {
                int tf = doc.termFrequency(token);
                if (tf == 0) {
                    continue;
                }
                int df = docFreq.getOrDefault(token, 0);
                double idf = Math.log(1.0 + (docCount - df + 0.5) / (df + 0.5));
                double denom = tf + K1 * (1.0 - B + B * doc.length() / avgDocLen);
                score += idf * (tf * (K1 + 1.0)) / denom;
            }
            if (score > 0) {
                scores.put(doc.id(), score);
            }
        }
        return scores;
    }

    public record Document(String id, List<String> tokens) {

        int length() {
            return tokens.size();
        }

        int termFrequency(String token) {
            int count = 0;
            for (String t : tokens) {
                if (t.equals(token)) {
                    count++;
                }
            }
            return count;
        }
    }
}
