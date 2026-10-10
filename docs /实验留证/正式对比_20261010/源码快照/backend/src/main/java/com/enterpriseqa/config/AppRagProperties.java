package com.enterpriseqa.config;

import com.enterpriseqa.retrieval.RetrievalMode;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.rag")
public class AppRagProperties {

    private int topK = 5;
    /** 余弦距离上限；超过则视为依据不足（pgvector <=> 越小越相似） */
    private double maxDistance = 0.75;
    /** 检索方式：vector / bm25 / hybrid（RRF 融合） */
    private RetrievalMode retrievalMode = RetrievalMode.HYBRID;
    /** RRF 常数 k，常见取 60 */
    private int rrfK = 60;
    /** 混合检索时每路召回候选倍数（相对 topK） */
    private int candidateMultiplier = 3;
    /** 多轮对话：带入上下文的最近轮数 */
    private int maxContextTurns = 3;
    /** 是否启用多轮（追问改写检索 query + 生成时带历史） */
    private boolean multiTurnEnabled = true;
    /** Research-only table family diversification; disabled for existing deployments. */
    private boolean tableDiversityEnabled = false;
    private boolean conditionQueryExpansionEnabled = false;
    private boolean conditionEvidenceAnchorEnabled = false;
    private boolean conditionAnswerFocusEnabled = false;
    private boolean documentIntentScopeEnabled = false;
    private boolean approvalAnswerFocusEnabled = false;
    private boolean approvalThresholdCheckEnabled = false;
    private boolean approvalCaseDecompositionEnabled = false;
    private boolean approvalConditionCheckEnabled = false;
    /** Opt-in local generation traces; empty disables storage of raw model responses. */
    private String generationTraceDirectory = "";

    public boolean isTableDiversityEnabled() { return tableDiversityEnabled; }
    public void setTableDiversityEnabled(boolean value) { tableDiversityEnabled = value; }
    public boolean isConditionQueryExpansionEnabled() { return conditionQueryExpansionEnabled; }
    public void setConditionQueryExpansionEnabled(boolean value) { conditionQueryExpansionEnabled = value; }
    public boolean isConditionEvidenceAnchorEnabled() { return conditionEvidenceAnchorEnabled; }
    public void setConditionEvidenceAnchorEnabled(boolean value) { conditionEvidenceAnchorEnabled = value; }
    public boolean isConditionAnswerFocusEnabled() { return conditionAnswerFocusEnabled; }
    public void setConditionAnswerFocusEnabled(boolean value) { conditionAnswerFocusEnabled = value; }
    public boolean isDocumentIntentScopeEnabled() { return documentIntentScopeEnabled; }
    public void setDocumentIntentScopeEnabled(boolean value) { documentIntentScopeEnabled = value; }
    public boolean isApprovalAnswerFocusEnabled() { return approvalAnswerFocusEnabled; }
    public void setApprovalAnswerFocusEnabled(boolean value) { approvalAnswerFocusEnabled = value; }
    public boolean isApprovalThresholdCheckEnabled() { return approvalThresholdCheckEnabled; }
    public void setApprovalThresholdCheckEnabled(boolean value) { approvalThresholdCheckEnabled = value; }
    public boolean isApprovalCaseDecompositionEnabled() { return approvalCaseDecompositionEnabled; }
    public void setApprovalCaseDecompositionEnabled(boolean value) { approvalCaseDecompositionEnabled = value; }
    public boolean isApprovalConditionCheckEnabled() { return approvalConditionCheckEnabled; }
    public void setApprovalConditionCheckEnabled(boolean value) { approvalConditionCheckEnabled = value; }
    public String getGenerationTraceDirectory() { return generationTraceDirectory; }
    public void setGenerationTraceDirectory(String value) { generationTraceDirectory = value; }

    public int getTopK() {
        return topK;
    }

    public void setTopK(int topK) {
        this.topK = topK;
    }

    public double getMaxDistance() {
        return maxDistance;
    }

    public void setMaxDistance(double maxDistance) {
        this.maxDistance = maxDistance;
    }

    public RetrievalMode getRetrievalMode() {
        return retrievalMode;
    }

    public void setRetrievalMode(RetrievalMode retrievalMode) {
        this.retrievalMode = retrievalMode;
    }

    public int getRrfK() {
        return rrfK;
    }

    public void setRrfK(int rrfK) {
        this.rrfK = rrfK;
    }

    public int getCandidateMultiplier() {
        return candidateMultiplier;
    }

    public void setCandidateMultiplier(int candidateMultiplier) {
        this.candidateMultiplier = candidateMultiplier;
    }

    public int getMaxContextTurns() {
        return maxContextTurns;
    }

    public void setMaxContextTurns(int maxContextTurns) {
        this.maxContextTurns = maxContextTurns;
    }

    public boolean isMultiTurnEnabled() {
        return multiTurnEnabled;
    }

    public void setMultiTurnEnabled(boolean multiTurnEnabled) {
        this.multiTurnEnabled = multiTurnEnabled;
    }
}
