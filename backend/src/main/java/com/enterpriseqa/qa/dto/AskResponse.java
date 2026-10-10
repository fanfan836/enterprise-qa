package com.enterpriseqa.qa.dto;

import java.util.List;

public record AskResponse(
        String documentId,
        String question,
        String answer,
        boolean grounded,
        String status,
        String chatModel,
        String embeddingModel,
        Integer indexStartPage,
        Integer indexEndPage,
        int candidateCount,
        int citedCount,
        long retrievalMs,
        long generationMs,
        long totalMs,
        /** 送入模型的检索候选（诊断用，不等于回答依据） */
        List<Evidence> candidates,
        /** 回答中实际引用到的证据；依据不足时为空 */
        List<Evidence> evidences,
        /** 本次带入的多轮上下文轮数（0 表示单轮） */
        int contextTurnCount,
        /** 持久化会话标识；未落库时为 null */
        String sessionId,
        String messageId,
        /** 回答及其多轮上下文依赖的文档；null 表示旧记录来源不完整 */
        List<String> sourceDocumentIds,
        /** Local diagnostic root ID; null when diagnostics are disabled or generation was skipped. */
        String generationTraceId
) {
    public AskResponse(String documentId, String question, String answer, boolean grounded,
            String status, String chatModel, String embeddingModel, Integer indexStartPage,
            Integer indexEndPage, int candidateCount, int citedCount, long retrievalMs,
            long generationMs, long totalMs, List<Evidence> candidates, List<Evidence> evidences,
            int contextTurnCount, String sessionId, String messageId) {
        this(documentId, question, answer, grounded, status, chatModel, embeddingModel,
                indexStartPage, indexEndPage, candidateCount, citedCount, retrievalMs,
                generationMs, totalMs, candidates, evidences, contextTurnCount, sessionId, messageId, null);
    }

    public AskResponse withSourceDocumentIds(List<String> sources) {
        return new AskResponse(documentId, question, answer, grounded, status, chatModel, embeddingModel,
                indexStartPage, indexEndPage, candidateCount, citedCount, retrievalMs,
                generationMs, totalMs, candidates, evidences, contextTurnCount, sessionId, messageId,
                List.copyOf(sources), generationTraceId);
    }

    public AskResponse(String documentId, String question, String answer, boolean grounded,
            String status, String chatModel, String embeddingModel, Integer indexStartPage,
            Integer indexEndPage, int candidateCount, int citedCount, long retrievalMs,
            long generationMs, long totalMs, List<Evidence> candidates, List<Evidence> evidences,
            int contextTurnCount, String sessionId, String messageId, List<String> sourceDocumentIds) {
        this(documentId, question, answer, grounded, status, chatModel, embeddingModel,
                indexStartPage, indexEndPage, candidateCount, citedCount, retrievalMs,
                generationMs, totalMs, candidates, evidences, contextTurnCount, sessionId, messageId,
                sourceDocumentIds, null);
    }

    public AskResponse withGenerationTraceId(String id) {
        return new AskResponse(documentId, question, answer, grounded, status, chatModel, embeddingModel,
                indexStartPage, indexEndPage, candidateCount, citedCount, retrievalMs,
                generationMs, totalMs, candidates, evidences, contextTurnCount, sessionId, messageId,
                sourceDocumentIds, id);
    }

    public record Evidence(
            int citation,
            String chunkId,
            int chunkIndex,
            int pageNumber,
            String originalFilename,
            String title,
            String text,
            double distance,
            String documentId
    ) {
        public Evidence(int citation, String chunkId, int chunkIndex, int pageNumber,
                String originalFilename, String title, String text, double distance) {
            this(citation, chunkId, chunkIndex, pageNumber, originalFilename, title, text, distance, null);
        }
    }
}
