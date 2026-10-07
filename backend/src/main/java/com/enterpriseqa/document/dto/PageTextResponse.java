package com.enterpriseqa.document.dto;

import com.enterpriseqa.document.model.DocumentPage;

public record PageTextResponse(
        String documentId,
        int pageNumber,
        String text,
        boolean hasText
) {
    public static PageTextResponse from(String documentId, DocumentPage page) {
        return new PageTextResponse(documentId, page.pageNumber(), page.text(), page.hasText());
    }
}
