package com.enterpriseqa.document.dto;

import com.enterpriseqa.document.model.DocumentIndexStatus;
import com.enterpriseqa.document.model.DocumentPage;
import com.enterpriseqa.document.model.DocumentParseStatus;
import com.enterpriseqa.document.model.DocumentRecord;

import java.time.Instant;
import java.util.List;

public record DocumentDetailResponse(
        String id,
        String knowledgeBaseId,
        String originalFilename,
        String storageFilename,
        String fileHash,
        long fileSizeBytes,
        DocumentParseStatus parseStatus,
        String parseMessage,
        int totalPages,
        List<DocumentPage> pages,
        Integer indexStartPage,
        Integer indexEndPage,
        DocumentIndexStatus indexStatus,
        String indexMessage,
        String indexVersionKey,
        int chunkCount,
        String embeddingModel,
        Integer embeddingDimensions,
        Instant indexedAt,
        Instant uploadedAt,
        Instant parsedAt
) {
    public static DocumentDetailResponse from(DocumentRecord record) {
        return new DocumentDetailResponse(
                record.getId(),
                record.getKnowledgeBaseId(),
                record.getOriginalFilename(),
                record.getStorageFilename(),
                record.getFileHash(),
                record.getFileSizeBytes(),
                record.getParseStatus(),
                record.getParseMessage(),
                record.getTotalPages(),
                record.getPages(),
                record.getIndexStartPage(),
                record.getIndexEndPage(),
                record.getIndexStatus(),
                record.getIndexMessage(),
                record.getIndexVersionKey(),
                record.getChunkCount(),
                record.getEmbeddingModel(),
                record.getEmbeddingDimensions(),
                record.getIndexedAt(),
                record.getUploadedAt(),
                record.getParsedAt()
        );
    }
}
