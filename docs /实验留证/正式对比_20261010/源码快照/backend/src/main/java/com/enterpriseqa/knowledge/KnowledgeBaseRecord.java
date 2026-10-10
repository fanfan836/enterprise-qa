package com.enterpriseqa.knowledge;

import java.time.Instant;

public record KnowledgeBaseRecord(
        String id,
        String name,
        String description,
        KnowledgeBaseStatus status,
        Instant createdAt,
        Instant updatedAt
) {
}
