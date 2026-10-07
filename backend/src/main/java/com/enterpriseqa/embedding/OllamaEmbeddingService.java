package com.enterpriseqa.embedding;

import com.enterpriseqa.common.ApiException;
import com.enterpriseqa.config.OllamaProperties;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class OllamaEmbeddingService {

    private final RestClient restClient;
    private final OllamaProperties ollamaProperties;

    public OllamaEmbeddingService(OllamaProperties ollamaProperties) {
        this.ollamaProperties = ollamaProperties;
        this.restClient = RestClient.builder()
                .baseUrl(ollamaProperties.getBaseUrl())
                .build();
    }

    public List<float[]> embedAll(List<String> inputs) {
        if (inputs.isEmpty()) {
            return List.of();
        }
        try {
            EmbedResponse response = restClient.post()
                    .uri("/api/embed")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of(
                            "model", ollamaProperties.getEmbeddingModel(),
                            "input", inputs
                    ))
                    .retrieve()
                    .body(EmbedResponse.class);

            if (response == null || response.embeddings() == null || response.embeddings().isEmpty()) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "Ollama 嵌入接口返回空结果");
            }
            if (response.embeddings().size() != inputs.size()) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "Ollama 嵌入结果数量与输入不一致");
            }

            int expectedDims = ollamaProperties.getEmbeddingDimensions();
            List<float[]> vectors = new ArrayList<>(response.embeddings().size());
            for (List<Double> embedding : response.embeddings()) {
                if (embedding.size() != expectedDims) {
                    throw new ApiException(
                            HttpStatus.BAD_GATEWAY,
                            "嵌入维数不匹配：实际 " + embedding.size() + "，配置 " + expectedDims
                                    + "。请按实测更新 OLLAMA_EMBEDDING_DIMENSIONS。"
                    );
                }
                float[] vector = new float[embedding.size()];
                for (int i = 0; i < embedding.size(); i++) {
                    vector[i] = embedding.get(i).floatValue();
                }
                vectors.add(vector);
            }
            return vectors;
        } catch (ApiException ex) {
            throw ex;
        } catch (RestClientException ex) {
            throw new ApiException(
                    HttpStatus.BAD_GATEWAY,
                    "无法连接 Ollama 嵌入服务（" + ollamaProperties.getBaseUrl()
                            + " / " + ollamaProperties.getEmbeddingModel() + "）：" + ex.getMessage()
            );
        }
    }

    public String embeddingModel() {
        return ollamaProperties.getEmbeddingModel();
    }

    public int embeddingDimensions() {
        return ollamaProperties.getEmbeddingDimensions();
    }

    private record EmbedResponse(List<List<Double>> embeddings) {
    }
}
