package com.enterpriseqa.qa.history.dto;

import java.time.Instant;
import java.util.List;

public record QaSessionDetail(
        String id,
        String title,
        String documentId,
        String originalFilename,
        Instant createdAt,
        Instant updatedAt,
        List<QaMessageSummary> messages
) {
}
