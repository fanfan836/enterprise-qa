package com.enterpriseqa.knowledge.dto;

import com.enterpriseqa.knowledge.KnowledgeBaseRecord;
import com.enterpriseqa.knowledge.KnowledgeBaseStatus;

import java.time.Instant;

public record KnowledgeBaseResponse(
        String id,
        String name,
        String description,
        KnowledgeBaseStatus status,
        Instant createdAt,
        Instant updatedAt,
        int grantCount
) {
    public static KnowledgeBaseResponse from(KnowledgeBaseRecord record, int grantCount) {
        return new KnowledgeBaseResponse(
                record.id(),
                record.name(),
                record.description(),
                record.status(),
                record.createdAt(),
                record.updatedAt(),
                grantCount
        );
    }
}
