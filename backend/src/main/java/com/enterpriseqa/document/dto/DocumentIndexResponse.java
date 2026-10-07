package com.enterpriseqa.document.dto;

import com.enterpriseqa.document.model.DocumentIndexStatus;
import com.enterpriseqa.document.model.DocumentRecord;

import java.time.Instant;

public record DocumentIndexResponse(
        String documentId,
        DocumentIndexStatus indexStatus,
        String indexMessage,
        String indexVersionKey,
        int chunkCount,
        String embeddingModel,
        Integer embeddingDimensions,
        Instant indexedAt,
        boolean skipped
) {
    public static DocumentIndexResponse from(DocumentRecord record, boolean skipped) {
        return new DocumentIndexResponse(
                record.getId(),
                record.getIndexStatus(),
                record.getIndexMessage(),
                record.getIndexVersionKey(),
                record.getChunkCount(),
                record.getEmbeddingModel(),
                record.getEmbeddingDimensions(),
                record.getIndexedAt(),
                skipped
        );
    }
}
