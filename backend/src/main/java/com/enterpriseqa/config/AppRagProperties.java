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
}
