package com.enterpriseqa.eval;

import com.enterpriseqa.config.AppRagProperties;
import com.enterpriseqa.embedding.OllamaEmbeddingService;
import com.enterpriseqa.eval.dto.EvalBatchRequest;
import com.enterpriseqa.eval.dto.EvalBatchResponse;
import com.enterpriseqa.eval.dto.EvalCaseResult;
import com.enterpriseqa.qa.RagQaService;
import com.enterpriseqa.qa.dto.AskRequest;
import com.enterpriseqa.qa.dto.AskResponse;
import com.enterpriseqa.chat.OllamaChatService;
import com.enterpriseqa.retrieval.RetrievalMode;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
public class EvalBatchService {

    private final SealedTestSetLoader testSetLoader;
    private final RagQaService ragQaService;
    private final AppRagProperties ragProperties;
    private final OllamaChatService chatService;
    private final OllamaEmbeddingService embeddingService;

    public EvalBatchService(
            SealedTestSetLoader testSetLoader,
            RagQaService ragQaService,
            AppRagProperties ragProperties,
            OllamaChatService chatService,
            OllamaEmbeddingService embeddingService
    ) {
        this.testSetLoader = testSetLoader;
        this.ragQaService = ragQaService;
        this.ragProperties = ragProperties;
        this.chatService = chatService;
        this.embeddingService = embeddingService;
    }

    public EvalBatchResponse runSealedSet(EvalBatchRequest request) {
        SealedTestSetLoader.LoadedTestSet testSet = testSetLoader.load(request.testSetId());
        RetrievalMode mode = request.retrievalMode() == null ? ragProperties.getRetrievalMode() : request.retrievalMode();
        int topK = request.topK() == null ? ragProperties.getTopK() : request.topK();

        List<EvalCaseResult> results = new ArrayList<>();
        long sumRetrieval = 0;
        long sumGeneration = 0;
        long sumTotal = 0;
        int groundedMatch = 0;
        int refusalMatch = 0;
        int keywordPass = 0;

        for (SealedTestSetLoader.EvalCase evalCase : testSet.cases()) {
            AskResponse response = ragQaService.ask(
                    evalCase.documentId(),
                    new AskRequest(evalCase.question(), topK, null),
                    List.of(),
                    mode
            );
            boolean actualRefusal = isRefusal(response);
            boolean actualGrounded = response.grounded();
            boolean gMatch = actualGrounded == evalCase.expectGrounded();
            boolean rMatch = actualRefusal == evalCase.expectRefusal();
            KeywordCheck kw = checkKeywords(response.answer(), evalCase.keywords(), evalCase.keywordGroups(), evalCase.expectRefusal());

            if (gMatch) {
                groundedMatch++;
            }
            if (rMatch) {
                refusalMatch++;
            }
            if (kw.pass()) {
                keywordPass++;
            }

            sumRetrieval += response.retrievalMs();
            sumGeneration += response.generationMs();
            sumTotal += response.totalMs();

            results.add(new EvalCaseResult(
                    evalCase.id(),
                    evalCase.category(),
                    evalCase.question(),
                    evalCase.expectGrounded(),
                    evalCase.expectRefusal(),
                    evalCase.keywords(),
                    actualGrounded,
                    actualRefusal,
                    gMatch,
                    rMatch,
                    kw.pass(),
                    kw.missed(),
                    response.candidateCount(),
                    response.citedCount(),
                    response.retrievalMs(),
                    response.generationMs(),
                    response.totalMs(),
                    response.status(),
                    preview(response.answer()),
                    evalCase.documentId(), evalCase.standardAnswer(), evalCase.evidencePages(),
                    pages(response.candidates()), pages(response.evidences()),
                    pageCoverage(evalCase.documentId(), evalCase.evidencePages(), response.candidates()),
                    response.answer(), evalCase.sourceExcerpt(), evalCase.reviewNotes(),
                    response.candidates(), response.evidences()
            ));
        }

        int n = results.size();
        return new EvalBatchResponse(
                testSet.version(),
                testSet.documentId(),
                mode,
                chatService.chatModel(),
                embeddingService.embeddingModel(),
                Instant.now(),
                n,
                groundedMatch,
                refusalMatch,
                keywordPass,
                n == 0 ? 0 : (double) sumRetrieval / n,
                n == 0 ? 0 : (double) sumGeneration / n,
                n == 0 ? 0 : (double) sumTotal / n,
                results,
                topK, testSet.split(),
                results.stream().map(EvalCaseResult::evidencePageCoverage)
                        .filter(java.util.Objects::nonNull).mapToDouble(Double::doubleValue)
                        .average().stream().boxed().findFirst().orElse(null)
        );
    }

    private static boolean isRefusal(AskResponse response) {
        return !response.grounded()
                || response.status().contains("INSUFFICIENT")
                || response.status().contains("REFUSAL");
    }

    static KeywordCheck checkKeywords(String answer, List<String> keywords, List<List<String>> groups, boolean expectRefusal) {
        String normalized = normalize(answer);
        if (groups != null && !groups.isEmpty()) {
            List<String> missed = groups.stream()
                    .filter(group -> group.stream().noneMatch(word -> normalized.contains(normalize(word))))
                    .map(group -> String.join(" / ", group)).toList();
            return new KeywordCheck(missed.isEmpty(), missed);
        }
        if (keywords == null || keywords.isEmpty()) {
            return new KeywordCheck(true, List.of());
        }
        String text = answer == null ? "" : answer;
        List<String> missed = new ArrayList<>();
        for (String keyword : keywords) {
            if (!text.contains(keyword)) {
                missed.add(keyword);
            }
        }
        if (expectRefusal) {
            return new KeywordCheck(missed.size() < keywords.size(), missed);
        }
        return new KeywordCheck(missed.isEmpty(), missed);
    }

    private static String normalize(String text) {
        return text == null ? "" : text.replaceAll("\\s+", "").replace("％", "%");
    }

    private static List<Integer> pages(List<AskResponse.Evidence> evidence) {
        return evidence.stream().map(AskResponse.Evidence::pageNumber).distinct().sorted().toList();
    }

    static Double pageCoverage(String documentId, List<Integer> goldPages, List<AskResponse.Evidence> candidates) {
        if (goldPages.isEmpty()) return null;
        var retrieved = pages(candidates.stream().filter(e -> documentId.equals(e.documentId())).toList());
        var expected = goldPages.stream().distinct().toList();
        return (double) expected.stream().filter(retrieved::contains).count() / expected.size();
    }

    private static String preview(String answer) {
        if (answer == null) {
            return "";
        }
        String text = answer.strip();
        return text.length() <= 200 ? text : text.substring(0, 199) + "…";
    }

    record KeywordCheck(boolean pass, List<String> missed) {
    }
}
