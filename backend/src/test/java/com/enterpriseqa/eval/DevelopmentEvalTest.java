package com.enterpriseqa.eval;

import com.enterpriseqa.chat.OllamaChatService;
import com.enterpriseqa.common.ApiException;
import com.enterpriseqa.config.AppRagProperties;
import com.enterpriseqa.embedding.OllamaEmbeddingService;
import com.enterpriseqa.eval.dto.EvalBatchRequest;
import com.enterpriseqa.qa.RagQaService;
import com.enterpriseqa.qa.dto.AskResponse;
import com.enterpriseqa.retrieval.RetrievalMode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DevelopmentEvalTest {
    private final SealedTestSetLoader loader = new SealedTestSetLoader(new ObjectMapper());

    @Test void developmentCasesHaveSourcesAndSeparateAnswerableFromAbsentRules() {
        var set = loader.load("dev-v1");
        assertThat(set.cases()).hasSize(20);
        assertThat(set.split()).isEqualTo("development");
        assertThat(set.cases()).extracting(SealedTestSetLoader.EvalCase::id).doesNotHaveDuplicates();
        assertThat(set.cases().stream().map(SealedTestSetLoader.EvalCase::documentId).distinct()).hasSize(4);
        assertThat(set.cases()).allSatisfy(c -> {
            assertThat(c.standardAnswer()).isNotBlank();
            assertThat(c.keywordGroups()).isNotEmpty();
            if (!c.expectRefusal()) {
                assertThat(c.evidencePages()).isNotEmpty();
                assertThat(c.sourceExcerpt()).isNotBlank();
            } else assertThat(c.evidencePages()).isEmpty();
        });
        assertThatThrownBy(() -> loader.load("../../etc/passwd")).isInstanceOf(ApiException.class);
    }

    @Test void alternativeKeywordsDoNotRequireEverySynonymAndConditionsStillUseAnd() {
        var groups = List.of(List.of("七日", "7天"), List.of("书面"));
        assertThat(EvalBatchService.checkKeywords("7 天内提交书面意见", List.of(), groups, false).pass()).isTrue();
        assertThat(EvalBatchService.checkKeywords("7天内口头提出", List.of(), groups, false).pass()).isFalse();
        assertThat(EvalBatchService.checkKeywords("扣减15％", List.of(), List.of(List.of("15%")), false).pass()).isTrue();
    }

    @Test void pageCoverageUsesDistinctExpectedPagesAndLeavesRefusalCasesUnscored() {
        var evidence = new AskResponse.Evidence(1, "c", 0, 70, "f", "t", "text", 0.1, "doc");
        assertThat(EvalBatchService.pageCoverage("doc", List.of(70, 71), List.of(evidence, evidence))).isEqualTo(0.5);
        assertThat(EvalBatchService.pageCoverage("doc", List.of(), List.of(evidence))).isNull();
    }

    @Test void batchRoutesEachQuestionToItsOwnDocumentWithoutChangingLiveMode() {
        var rag = mock(RagQaService.class);
        var props = new AppRagProperties(); props.setRetrievalMode(RetrievalMode.HYBRID);
        var chat = mock(OllamaChatService.class); var embed = mock(OllamaEmbeddingService.class);
        when(chat.chatModel()).thenReturn("test-chat"); when(embed.embeddingModel()).thenReturn("test-embed");
        when(rag.ask(anyString(), any(), anyList(), eq(RetrievalMode.BM25))).thenAnswer(inv -> {
            assertThat(props.getRetrievalMode()).isEqualTo(RetrievalMode.HYBRID);
            return new AskResponse(inv.getArgument(0), "q", "依据不足", false, "INSUFFICIENT_EVIDENCE",
                    "m", "e", null, null, 0, 0, 0, 0, 0, List.of(), List.of(), 0, null, null);
        });
        var service = new EvalBatchService(loader, rag, props, chat, embed);
        var response = service.runSealedSet(new EvalBatchRequest(RetrievalMode.BM25, 5, "dev-v1"));
        assertThat(response.totalCases()).isEqualTo(20);
        assertThat(response.retrievalMode()).isEqualTo(RetrievalMode.BM25);
        assertThat(response.topK()).isEqualTo(5);
        for (var c : loader.load("dev-v1").cases()) {
            verify(rag).ask(eq(c.documentId()), argThat(request -> request.question().equals(c.question())),
                    eq(List.of()), eq(RetrievalMode.BM25));
        }
        assertThat(props.getRetrievalMode()).isEqualTo(RetrievalMode.HYBRID);
        assertThat(response.results().get(0).standardAnswer()).isNotBlank();
    }

    @Test void failedBatchDoesNotChangeLiveMode() {
        var rag = mock(RagQaService.class); var props = new AppRagProperties();
        props.setRetrievalMode(RetrievalMode.HYBRID);
        when(rag.ask(anyString(), any(), anyList(), eq(RetrievalMode.VECTOR)))
                .thenThrow(new IllegalStateException("model unavailable"));
        var service = new EvalBatchService(loader, rag, props, mock(OllamaChatService.class), mock(OllamaEmbeddingService.class));
        assertThatThrownBy(() -> service.runSealedSet(new EvalBatchRequest(RetrievalMode.VECTOR, 5, "dev-v1")))
                .isInstanceOf(IllegalStateException.class);
        assertThat(props.getRetrievalMode()).isEqualTo(RetrievalMode.HYBRID);
    }
}
