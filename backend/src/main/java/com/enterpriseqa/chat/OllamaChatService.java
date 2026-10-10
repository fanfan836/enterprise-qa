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
import java.util.LinkedHashMap;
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
        return chatOnce(systemPrompt, userPrompt, false);
    }

    /** 约束模型只返回 JSON，避免 Qwen3 等在正文里长篇“思考”占满 num_predict。 */
    public String chatOnceJson(String systemPrompt, String userPrompt) {
        return chatOnce(systemPrompt, userPrompt, true);
    }

    private String chatOnce(String systemPrompt, String userPrompt, boolean jsonFormat) {
        try {
            ChatResponse response = restClient.post()
                    .uri("/api/chat")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(chatPayload(false, systemPrompt, userPrompt, jsonFormat))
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

    public boolean isChatThinkEnabled() {
        return ollamaProperties.isChatThinkEnabled();
    }

    public Map<String, Object> jsonGenerationSettings() {
        return Map.of("num_predict", ollamaProperties.getChatJsonNumPredict(),
                "temperature", ollamaProperties.getChatTemperature(),
                "think_option", ollamaProperties.isChatThinkEnabled() ? "model_default" : false,
                "seed", "not_set");
    }

    private void streamRaw(String systemPrompt, String userPrompt, Consumer<String> onDelta) {
        try {
            String body = objectMapper.writeValueAsString(chatPayload(true, systemPrompt, userPrompt, false));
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

    private Map<String, Object> chatPayload(
            boolean stream,
            String systemPrompt,
            String userPrompt,
            boolean jsonFormat
    ) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", ollamaProperties.getChatModel());
        body.put("stream", stream);
        if (!ollamaProperties.isChatThinkEnabled()) {
            body.put("think", false);
        }
        if (jsonFormat) {
            body.put("format", "json");
        }
        body.put(
                "messages",
                List.of(
                        Map.of("role", "system", "content", systemPrompt),
                        Map.of("role", "user", "content", userPrompt)
                )
        );
        int numPredict = jsonFormat
                ? ollamaProperties.getChatJsonNumPredict()
                : ollamaProperties.getChatNumPredict();
        body.put(
                "options",
                Map.of(
                        "num_predict", numPredict,
                        "temperature", ollamaProperties.getChatTemperature()
                )
        );
        return body;
    }

    private record ChatResponse(Message message) {
    }

    private record Message(String role, String content) {
    }
}
