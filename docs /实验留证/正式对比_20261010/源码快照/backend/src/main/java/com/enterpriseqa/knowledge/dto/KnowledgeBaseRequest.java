package com.enterpriseqa.knowledge.dto;

import com.enterpriseqa.knowledge.KnowledgeBaseStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record KnowledgeBaseRequest(
        @NotBlank String name,
        String description,
        @NotNull KnowledgeBaseStatus status
) {
}
