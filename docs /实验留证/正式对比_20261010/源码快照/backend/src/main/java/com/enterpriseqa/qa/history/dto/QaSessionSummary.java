package com.enterpriseqa.qa.history.dto;

import java.time.Instant;

public record QaSessionSummary(
        String id,
        String title,
        String documentId,
        String originalFilename,
        int messageCount,
        Instant createdAt,
        Instant updatedAt
) {
}
