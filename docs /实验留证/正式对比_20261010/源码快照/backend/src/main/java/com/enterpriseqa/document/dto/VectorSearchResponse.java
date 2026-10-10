package com.enterpriseqa.document.dto;

import java.util.List;

public record VectorSearchResponse(
        String query,
        String embeddingModel,
        int embeddingDimensions,
        List<Hit> hits
) {
    public record Hit(
            String chunkId,
            String documentId,
            String originalFilename,
            int chunkIndex,
            int pageNumber,
            String title,
            String text,
            double distance
    ) {
    }
}
