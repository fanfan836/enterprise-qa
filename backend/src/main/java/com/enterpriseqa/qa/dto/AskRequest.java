package com.enterpriseqa.qa.dto;

import jakarta.validation.constraints.NotBlank;

public record AskRequest(
        @NotBlank(message = "问题不能为空") String question,
        Integer topK,
        /** 续写已有会话；为空则新建会话 */
        String sessionId,
        /** 工作区问答限定到所选企业知识库，单文档接口忽略此字段。 */
        String knowledgeBaseId
) {
    public AskRequest(String question, Integer topK, String sessionId) {
        this(question, topK, sessionId, null);
    }
}
