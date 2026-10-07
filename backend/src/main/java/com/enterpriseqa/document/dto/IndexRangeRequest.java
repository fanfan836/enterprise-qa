package com.enterpriseqa.document.dto;

import jakarta.validation.constraints.Min;

public record IndexRangeRequest(
        @Min(1) int startPage,
        @Min(1) int endPage
) {
}
