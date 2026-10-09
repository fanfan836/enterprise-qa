package com.enterpriseqa.eval.dto;

import java.util.List;

public record EvalCaseResult(
        String caseId,
        String category,
        String question,
        boolean expectGrounded,
        boolean expectRefusal,
        List<String> keywords,
        boolean actualGrounded,
        boolean actualRefusal,
        boolean groundedMatch,
        boolean refusalMatch,
        boolean keywordPass,
        List<String> missedKeywords,
        int candidateCount,
        int citedCount,
        long retrievalMs,
        long generationMs,
        long totalMs,
        String status,
        String answerPreview,
        String documentId,
        String standardAnswer,
        List<Integer> evidencePages,
        List<Integer> retrievedPages,
        List<Integer> citedPages,
        Double evidencePageCoverage,
        String answer,
        String sourceExcerpt,
        String reviewNotes,
        List<com.enterpriseqa.qa.dto.AskResponse.Evidence> candidates,
        List<com.enterpriseqa.qa.dto.AskResponse.Evidence> evidences
) {
}
