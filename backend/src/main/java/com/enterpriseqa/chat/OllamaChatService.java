package com.enterpriseqa.chat;

import com.enterpriseqa.common.ApiException;
import com.enterpriseqa.config.OllamaProperties;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.List;
import java.util.Map;

@Service
public class OllamaChatService {

    private final RestClient restClient;
    private final OllamaProperties ollamaProperties;

    public OllamaChatService(OllamaProperties ollamaProperties) {
        this.ollamaProperties = ollamaProperties;
        this.restClient = RestClient.builder()
                .baseUrl(ollamaProperties.getBaseUrl())
                .build();
    }

    public String chat(String systemPrompt, String userPrompt) {
        try {
            ChatResponse response = restClient.post()
                    .uri("/api/chat")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of(
                            "model", ollamaProperties.getChatModel(),
                            "stream", false,
                            "messages", List.of(
                                    Map.of("role", "system", "content", systemPrompt),
                                    Map.of("role", "user", "content", userPrompt)
                            )
                    ))
                    .retrieve()
                    .body(ChatResponse.class);

            if (response == null || response.message() == null || response.message().content() == null
                    || response.message().content().isBlank()) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "Ollama 生成接口返回空结果");
            }
            return response.message().content().strip();
        } catch (ApiException ex) {
            throw ex;
        } catch (RestClientException ex) {
            throw new ApiException(
                    HttpStatus.BAD_GATEWAY,
                    "无法调用 Ollama 生成模型（" + ollamaProperties.getBaseUrl()
                            + " / " + ollamaProperties.getChatModel() + "）：" + ex.getMessage()
            );
        }
    }

    public String chatModel() {
        return ollamaProperties.getChatModel();
    }

    private record ChatResponse(Message message) {
    }

    private record Message(String role, String content) {
    }
}
