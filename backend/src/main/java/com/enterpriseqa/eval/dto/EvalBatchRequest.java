package com.enterpriseqa.eval.dto;

import com.enterpriseqa.retrieval.RetrievalMode;

public record EvalBatchRequest(
        /** 可选：vector / bm25 / hybrid；为空则用当前配置 */
        RetrievalMode retrievalMode,
        Integer topK
) {
}
