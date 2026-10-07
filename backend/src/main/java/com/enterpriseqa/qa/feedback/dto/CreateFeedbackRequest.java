package com.enterpriseqa.qa.feedback.dto;

import com.enterpriseqa.qa.feedback.FeedbackCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record CreateFeedbackRequest(
        @NotBlank(message = "会话 ID 不能为空") String sessionId,
        @NotBlank(message = "消息 ID 不能为空") String messageId,
        @NotNull(message = "问题分类不能为空") FeedbackCategory category,
        String description
) {
}
