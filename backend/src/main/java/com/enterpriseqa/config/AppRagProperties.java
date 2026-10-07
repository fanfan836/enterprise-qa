package com.enterpriseqa.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.rag")
public class AppRagProperties {

    private int topK = 5;
    /** 余弦距离上限；超过则视为依据不足（pgvector <=> 越小越相似） */
    private double maxDistance = 0.75;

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
}
