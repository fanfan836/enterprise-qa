package com.enterpriseqa.qa.dto;

import jakarta.validation.constraints.NotBlank;

public record AskRequest(
        @NotBlank(message = "问题不能为空") String question,
        Integer topK,
        /** 续写已有会话；为空则新建会话 */
        String sessionId
) {
}
