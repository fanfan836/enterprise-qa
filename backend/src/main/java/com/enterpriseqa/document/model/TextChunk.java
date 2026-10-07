package com.enterpriseqa.document.model;

import java.util.List;

public record TextChunk(
        String id,
        String documentId,
        String originalFilename,
        String versionKey,
        int chunkIndex,
        int pageNumber,
        String title,
        String text,
        String contentHash,
        List<Float> embedding,
        boolean active
) {
}
