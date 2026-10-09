package com.enterpriseqa.eval;

import com.enterpriseqa.common.ApiException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

@Component
public class SealedTestSetLoader {
    private final ObjectMapper objectMapper;
    public SealedTestSetLoader(ObjectMapper objectMapper) { this.objectMapper = objectMapper; }
    public LoadedTestSet load() { return load("sealed-v1"); }

    public LoadedTestSet load(String setId) {
        String resource = switch (setId == null ? "sealed-v1" : setId) {
            case "sealed-v1" -> "eval/sealed-test-set-v1.json";
            case "dev-v1" -> "eval/development-set-v1.json";
            default -> throw new ApiException(HttpStatus.BAD_REQUEST, "未知评测集");
        };
        try (InputStream in = new ClassPathResource(resource).getInputStream()) {
            JsonNode root = objectMapper.readTree(in);
            String documentId = root.path("documentId").asText();
            List<EvalCase> cases = new ArrayList<>();
            for (JsonNode node : root.path("cases")) {
                List<List<String>> groups = new ArrayList<>();
                node.path("keywordGroups").forEach(group -> groups.add(strings(group)));
                List<Integer> pages = new ArrayList<>();
                node.path("evidencePages").forEach(page -> pages.add(page.asInt()));
                cases.add(new EvalCase(node.path("id").asText(), node.path("category").asText(),
                        node.path("question").asText(), node.path("expectGrounded").asBoolean(),
                        node.path("expectRefusal").asBoolean(), strings(node.path("keywords")),
                        node.path("documentId").asText(documentId), node.path("originalFilename").asText(),
                        node.path("standardAnswer").asText(), pages, node.path("sourceExcerpt").asText(),
                        groups, node.path("reviewNotes").asText()));
            }
            return new LoadedTestSet(root.path("version").asText("unknown"), documentId, cases,
                    root.path("split").asText("legacy"), root.path("description").asText());
        } catch (Exception ex) {
            throw new IllegalStateException("加载评测集失败：" + resource, ex);
        }
    }
    private static List<String> strings(JsonNode node) {
        List<String> result = new ArrayList<>(); node.forEach(value -> result.add(value.asText())); return result;
    }
    public record LoadedTestSet(String version, String documentId, List<EvalCase> cases,
            String split, String description) {}
    public record EvalCase(String id, String category, String question, boolean expectGrounded,
            boolean expectRefusal, List<String> keywords, String documentId, String originalFilename,
            String standardAnswer, List<Integer> evidencePages, String sourceExcerpt,
            List<List<String>> keywordGroups, String reviewNotes) {}
}
