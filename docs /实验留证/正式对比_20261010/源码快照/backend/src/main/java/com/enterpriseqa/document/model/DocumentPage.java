package com.enterpriseqa.document.model;

public record DocumentPage(
        int pageNumber,
        String text,
        boolean hasText
) {
}
