package com.enterpriseqa.qa.feedback.dto;

import com.enterpriseqa.qa.feedback.FeedbackStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateFeedbackRequest(
        @NotNull(message = "状态不能为空") FeedbackStatus status,
        String adminReply,
        String resolutionNote
) {
}
