package com.enterpriseqa.document.dto;

import com.enterpriseqa.document.model.DocumentIndexStatus;
import com.enterpriseqa.document.model.DocumentParseStatus;
import com.enterpriseqa.document.model.DocumentPublishStatus;
import com.enterpriseqa.document.model.DocumentRecord;

import java.time.Instant;

public record DocumentSummaryResponse(
        String id,
        String knowledgeBaseId,
        String originalFilename,
        String fileHash,
        long fileSizeBytes,
        DocumentParseStatus parseStatus,
        String parseMessage,
        int totalPages,
        Integer indexStartPage,
        Integer indexEndPage,
        DocumentIndexStatus indexStatus,
        DocumentPublishStatus publishStatus,
        int chunkCount,
        Instant uploadedAt,
        Instant publishedAt
) {
    public static DocumentSummaryResponse from(DocumentRecord record) {
        return new DocumentSummaryResponse(
                record.getId(),
                record.getKnowledgeBaseId(),
                record.getOriginalFilename(),
                record.getFileHash(),
                record.getFileSizeBytes(),
                record.getParseStatus(),
                record.getParseMessage(),
                record.getTotalPages(),
                record.getIndexStartPage(),
                record.getIndexEndPage(),
                record.getIndexStatus(),
                record.getPublishStatus(),
                record.getChunkCount(),
                record.getUploadedAt(),
                record.getPublishedAt()
        );
    }
}
