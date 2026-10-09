package com.enterpriseqa.eval.dto;

import com.enterpriseqa.retrieval.RetrievalMode;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;

public record EvalBatchRequest(
        RetrievalMode retrievalMode,
        @Min(1) @Max(10) Integer topK,
        String testSetId
) {
    public EvalBatchRequest(RetrievalMode retrievalMode, Integer topK) {
        this(retrievalMode, topK, null);
    }
}
