package com.enterpriseqa.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.ollama")
public class OllamaProperties {

    private String baseUrl = "http://127.0.0.1:11434";
    private String chatModel = "qwen3:4b";
    private String embeddingModel = "qwen3-embedding:0.6b";
    /** 由本机 Ollama 实测；当前 qwen3-embedding:0.6b = 1024 */
    private int embeddingDimensions = 1024;
    /** 限制生成长度，缩短本地模型响应时间（可在 .env 调大） */
    private int chatNumPredict = 384;
    /** JSON 结构化作答（RAG 结论）通常很短 */
    private int chatJsonNumPredict = 192;
    /**
     * Qwen3 等模型默认开启思考链，RAG 场景会明显拖慢首字与总耗时；默认关闭。
     */
    private boolean chatThinkEnabled = false;
    /** 生成温度，RAG 场景宜偏低以减少啰嗦与幻觉 */
    private double chatTemperature = 0.2;

    public int getChatNumPredict() {
        return chatNumPredict;
    }

    public void setChatNumPredict(int chatNumPredict) {
        this.chatNumPredict = chatNumPredict;
    }

    public int getChatJsonNumPredict() {
        return chatJsonNumPredict;
    }

    public void setChatJsonNumPredict(int chatJsonNumPredict) {
        this.chatJsonNumPredict = chatJsonNumPredict;
    }

    public boolean isChatThinkEnabled() {
        return chatThinkEnabled;
    }

    public void setChatThinkEnabled(boolean chatThinkEnabled) {
        this.chatThinkEnabled = chatThinkEnabled;
    }

    public double getChatTemperature() {
        return chatTemperature;
    }

    public void setChatTemperature(double chatTemperature) {
        this.chatTemperature = chatTemperature;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public String getChatModel() {
        return chatModel;
    }

    public void setChatModel(String chatModel) {
        this.chatModel = chatModel;
    }

    public String getEmbeddingModel() {
        return embeddingModel;
    }

    public void setEmbeddingModel(String embeddingModel) {
        this.embeddingModel = embeddingModel;
    }

    public int getEmbeddingDimensions() {
        return embeddingDimensions;
    }

    public void setEmbeddingDimensions(int embeddingDimensions) {
        this.embeddingDimensions = embeddingDimensions;
    }
}
