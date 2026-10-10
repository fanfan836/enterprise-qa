package com.enterpriseqa.eval.dto;

import com.enterpriseqa.retrieval.RetrievalMode;

import java.time.Instant;
import java.util.List;

public record EvalBatchResponse(
        String testSetVersion,
        String documentId,
        RetrievalMode retrievalMode,
        String chatModel,
        String embeddingModel,
        Instant runAt,
        int totalCases,
        int groundedMatchCount,
        int refusalMatchCount,
        int keywordPassCount,
        double avgRetrievalMs,
        double avgGenerationMs,
        double avgTotalMs,
        List<EvalCaseResult> results,
        int topK,
        String split,
        Double avgEvidencePageCoverage
) {
}
