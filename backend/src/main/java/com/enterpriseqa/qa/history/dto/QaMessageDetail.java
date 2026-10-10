package com.enterpriseqa.qa.history.dto;

import java.time.Instant;

public record QaMessageDetail(
        String id,
        String sessionId,
        String documentId,
        String originalFilename,
        String question,
        String answer,
        boolean grounded,
        String status,
        String chatModel,
        String embeddingModel,
        Integer indexStartPage,
        Integer indexEndPage,
        int candidateCount,
        int citedCount,
        long retrievalMs,
        long generationMs,
        long totalMs,
        Instant createdAt,
        boolean accessRestricted,
        String restrictionReason,
        String generationTraceId
) {
}
