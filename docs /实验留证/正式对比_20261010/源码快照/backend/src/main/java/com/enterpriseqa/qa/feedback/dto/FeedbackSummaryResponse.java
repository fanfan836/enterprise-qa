package com.enterpriseqa.qa.feedback.dto;

import com.enterpriseqa.qa.feedback.FeedbackCategory;
import com.enterpriseqa.qa.feedback.FeedbackStatus;
import com.enterpriseqa.qa.feedback.QaFeedbackRepository;

import java.time.Instant;

public record FeedbackSummaryResponse(
        String id,
        String username,
        String sessionId,
        String messageId,
        FeedbackCategory category,
        String description,
        FeedbackStatus status,
        Instant createdAt,
        Instant updatedAt
) {
    public static FeedbackSummaryResponse from(QaFeedbackRepository.QaFeedbackRow row) {
        return new FeedbackSummaryResponse(
                row.id(),
                row.username(),
                row.sessionId(),
                row.messageId(),
                row.category(),
                row.description(),
                row.status(),
                row.createdAt(),
                row.updatedAt()
        );
    }
}
