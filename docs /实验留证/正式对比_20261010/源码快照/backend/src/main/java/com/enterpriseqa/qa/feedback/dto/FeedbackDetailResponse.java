package com.enterpriseqa.qa.feedback.dto;

import com.enterpriseqa.qa.feedback.FeedbackCategory;
import com.enterpriseqa.qa.feedback.FeedbackStatus;
import com.enterpriseqa.qa.history.dto.QaMessageDetail;
import com.enterpriseqa.qa.history.dto.QaMessageEvidencesResponse;

import java.time.Instant;

public record FeedbackDetailResponse(
        String id,
        String username,
        String sessionId,
        String messageId,
        FeedbackCategory category,
        String description,
        FeedbackStatus status,
        String adminReply,
        String resolutionNote,
        String handledBy,
        Instant createdAt,
        Instant updatedAt,
        Instant repliedAt,
        Instant resolvedAt,
        QaMessageDetail linkedMessage,
        QaMessageEvidencesResponse linkedEvidences
) {
}
