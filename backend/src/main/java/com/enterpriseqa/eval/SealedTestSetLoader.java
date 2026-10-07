package com.enterpriseqa.eval;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

@Component
public class SealedTestSetLoader {

    private static final String RESOURCE = "eval/sealed-test-set-v1.json";

    private final ObjectMapper objectMapper;

    public SealedTestSetLoader(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public LoadedTestSet load() {
        try (InputStream in = new ClassPathResource(RESOURCE).getInputStream()) {
            JsonNode root = objectMapper.readTree(in);
            String version = root.path("version").asText("unknown");
            String documentId = root.path("documentId").asText();
            List<EvalCase> cases = new ArrayList<>();
            for (JsonNode node : root.path("cases")) {
                List<String> keywords = new ArrayList<>();
                node.path("keywords").forEach(k -> keywords.add(k.asText()));
                cases.add(new EvalCase(
                        node.path("id").asText(),
                        node.path("category").asText(),
                        node.path("question").asText(),
                        node.path("expectGrounded").asBoolean(),
                        node.path("expectRefusal").asBoolean(),
                        keywords
                ));
            }
            return new LoadedTestSet(version, documentId, cases);
        } catch (Exception ex) {
            throw new IllegalStateException("加载封存测试集失败：" + RESOURCE, ex);
        }
    }

    public record LoadedTestSet(String version, String documentId, List<EvalCase> cases) {
    }

    public record EvalCase(
            String id,
            String category,
            String question,
            boolean expectGrounded,
            boolean expectRefusal,
            List<String> keywords
    ) {
    }
}
