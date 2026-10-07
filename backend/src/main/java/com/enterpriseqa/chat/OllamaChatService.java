package com.enterpriseqa.chat;

import com.enterpriseqa.common.ApiException;
import com.enterpriseqa.config.OllamaProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

@Service
public class OllamaChatService {

    private final RestClient restClient;
    private final OllamaProperties ollamaProperties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient = HttpClient.newHttpClient();

    public OllamaChatService(OllamaProperties ollamaProperties, ObjectMapper objectMapper) {
        this.ollamaProperties = ollamaProperties;
        this.objectMapper = objectMapper;
        this.restClient = RestClient.builder()
                .baseUrl(ollamaProperties.getBaseUrl())
                .build();
    }

    public String streamChat(String systemPrompt, String userPrompt, Consumer<String> onDelta) {
        StringBuilder buffer = new StringBuilder();
        streamRaw(systemPrompt, userPrompt, delta -> {
            buffer.append(delta);
            onDelta.accept(delta);
        });
        return buffer.toString().strip();
    }

    public String chatOnce(String systemPrompt, String userPrompt) {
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

    private void streamRaw(String systemPrompt, String userPrompt, Consumer<String> onDelta) {
        try {
            String body = objectMapper.writeValueAsString(Map.of(
                    "model", ollamaProperties.getChatModel(),
                    "stream", true,
                    "messages", List.of(
                            Map.of("role", "system", "content", systemPrompt),
                            Map.of("role", "user", "content", userPrompt)
                    )
            ));
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(ollamaProperties.getBaseUrl() + "/api/chat"))
                    .header("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            HttpResponse<java.io.InputStream> response = httpClient.send(
                    request,
                    HttpResponse.BodyHandlers.ofInputStream()
            );
            if (response.statusCode() >= 400) {
                throw new ApiException(
                        HttpStatus.BAD_GATEWAY,
                        "Ollama 流式生成失败（HTTP " + response.statusCode() + "）"
                );
            }
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(response.body(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.isBlank()) {
                        continue;
                    }
                    JsonNode node = objectMapper.readTree(line);
                    String delta = node.path("message").path("content").asText("");
                    if (!delta.isEmpty()) {
                        onDelta.accept(delta);
                    }
                }
            }
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException(
                    HttpStatus.BAD_GATEWAY,
                    "无法调用 Ollama 流式生成（" + ollamaProperties.getBaseUrl()
                            + " / " + ollamaProperties.getChatModel() + "）：" + ex.getMessage()
            );
        }
    }

    private record ChatResponse(Message message) {
    }

    private record Message(String role, String content) {
    }
}
