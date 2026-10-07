package com.enterpriseqa.document.dto;

import com.enterpriseqa.document.model.TextChunk;

public record ChunkSummaryResponse(
        String id,
        int chunkIndex,
        int pageNumber,
        String title,
        String text,
        String contentHash,
        boolean hasEmbedding,
        int embeddingDimensions
) {
    public static ChunkSummaryResponse from(TextChunk chunk) {
        return new ChunkSummaryResponse(
                chunk.id(),
                chunk.chunkIndex(),
                chunk.pageNumber(),
                chunk.title(),
                chunk.text(),
                chunk.contentHash(),
                chunk.embedding() != null && !chunk.embedding().isEmpty(),
                chunk.embedding() == null ? 0 : chunk.embedding().size()
        );
    }
}
