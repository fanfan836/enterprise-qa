package com.enterpriseqa.qa.history.dto;

import java.time.Instant;

public record QaMessageSummary(
        String id,
        String question,
        String answerPreview,
        boolean grounded,
        String status,
        Instant createdAt,
        boolean accessRestricted,
        String restrictionReason
) {
}
