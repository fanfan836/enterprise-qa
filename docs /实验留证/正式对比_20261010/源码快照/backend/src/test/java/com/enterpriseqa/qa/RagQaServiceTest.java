package com.enterpriseqa.qa;

import com.enterpriseqa.chat.OllamaChatService;
import com.enterpriseqa.common.ApiException;
import com.enterpriseqa.config.AppRagProperties;
import com.enterpriseqa.document.model.DocumentIndexStatus;
import com.enterpriseqa.document.model.DocumentParseStatus;
import com.enterpriseqa.document.model.DocumentRecord;
import com.enterpriseqa.document.model.TextChunk;
import com.enterpriseqa.document.repository.InMemoryChunkRepository;
import com.enterpriseqa.document.repository.JsonDocumentRepository;
import com.enterpriseqa.embedding.OllamaEmbeddingService;
import com.enterpriseqa.document.service.DocumentPublishService;
import com.enterpriseqa.qa.dto.AskRequest;
import com.enterpriseqa.config.AppStorageProperties;
import com.enterpriseqa.qa.conversation.ConversationQueryRewriter;
import com.enterpriseqa.qa.conversation.ConversationTurn;
import com.enterpriseqa.retrieval.ChunkRetrievalService;
import com.enterpriseqa.retrieval.RetrievalMode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.function.Consumer;

class RagQaServiceTest {

    @TempDir
    Path tempDir;

    private JsonDocumentRepository documentRepository;
    private InMemoryChunkRepository chunkRepository;
    private OllamaEmbeddingService embeddingService;
    private OllamaChatService chatService;
    private DocumentPublishService documentPublishService;
    private RagQaService ragQaService;
    private AppRagProperties ragProperties;

    @BeforeEach
    void setUp() throws Exception {
        AppStorageProperties storage = new AppStorageProperties();
        storage.setBaseDir(tempDir.toString());
        documentRepository = new JsonDocumentRepository(storage);
        documentRepository.init();
        chunkRepository = new InMemoryChunkRepository();
        embeddingService = mock(OllamaEmbeddingService.class);
        chatService = mock(OllamaChatService.class);
        documentPublishService = mock(DocumentPublishService.class);

        ragProperties = new AppRagProperties();
        ragProperties.setTopK(3);
        ragProperties.setMaxDistance(0.9);
        ragProperties.setRetrievalMode(RetrievalMode.VECTOR);
        ChunkRetrievalService chunkRetrievalService = new ChunkRetrievalService(
                chunkRepository, embeddingService, ragProperties);

        when(embeddingService.embeddingModel()).thenReturn("test-embed");
        when(chatService.chatModel()).thenReturn("test-chat");
        when(embeddingService.embedAll(anyList())).thenAnswer(inv -> {
            List<String> inputs = inv.getArgument(0);
            float[] v = new float[8];
            v[0] = 1f;
            return inputs.stream().map(t -> v.clone()).toList();
        });

        org.mockito.Mockito.when(documentPublishService.requireQueryableDocument(org.mockito.ArgumentMatchers.anyString()))
                .thenAnswer(invocation -> documentRepository.findById(invocation.getArgument(0))
                        .orElseThrow(() -> new com.enterpriseqa.common.ApiException(
                                org.springframework.http.HttpStatus.NOT_FOUND, "文档不存在")));

        ConversationQueryRewriter queryRewriter = mock(ConversationQueryRewriter.class);
        org.mockito.Mockito.when(queryRewriter.rewriteForRetrieval(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyList()
        )).thenAnswer(invocation -> invocation.getArgument(0));

        com.enterpriseqa.knowledge.KnowledgeBaseAccessService kbaseAccess =
                mock(com.enterpriseqa.knowledge.KnowledgeBaseAccessService.class);

        ragQaService = new RagQaService(
                documentRepository, chunkRepository, embeddingService, chatService, ragProperties,
                documentPublishService, chunkRetrievalService, queryRewriter, kbaseAccess
        );
    }

    @Test
    void shouldAnswerWithCitationsWhenEvidenceExists() {
        DocumentRecord record = indexedDocument();
        documentRepository.save(record);
        seedChunk(record.getId(), "出差人员需在出差返回 10 个工作日内办理报销手续");

        mockStreamAnswer("应在出差返回后 10 个工作日内办理报销手续。[1]");

        var response = ragQaService.ask(record.getId(), new AskRequest("出差回来几天内报销？", 3, null), List.of());

        assertThat(response.grounded()).isTrue();
        assertThat(response.answer()).contains("10");
        assertThat(response.candidates()).hasSize(1);
        assertThat(response.evidences()).hasSize(1);
        assertThat(response.evidences().get(0).citation()).isEqualTo(1);
        assertThat(response.evidences().get(0).pageNumber()).isEqualTo(33);
        assertThat(response.indexStartPage()).isEqualTo(31);
        assertThat(response.indexEndPage()).isEqualTo(33);
        assertThat(response.citedCount()).isEqualTo(1);
    }

    @Test
    void shouldNotTreatCandidatesAsCitedWhenModelRefuses() {
        DocumentRecord record = indexedDocument();
        documentRepository.save(record);
        seedChunk(record.getId(), "与年终奖无关的条款内容");

        mockStreamAnswer("依据不足，未找到足够制度依据");

        var response = ragQaService.ask(record.getId(), new AskRequest("年终奖怎么算？", 3, null), List.of());

        assertThat(response.grounded()).isFalse();
        assertThat(response.candidates()).hasSize(1);
        assertThat(response.evidences()).isEmpty();
        assertThat(response.citedCount()).isEqualTo(0);
        assertThat(response.candidateCount()).isEqualTo(1);
    }

    @Test
    void shouldIgnoreEvidenceBracketMentionsWhenCollectingCitations() {
        DocumentRecord record = indexedDocument();
        documentRepository.save(record);
        seedChunk(record.getId(), "出差人员凭考勤审批结果、出差审批单及有效差旅费发票办理核销");

        mockStreamAnswer("需提交考勤审批结果、出差审批单及有效差旅费发票。[1]\n证据[3]不适用于本问题。");

        var response = ragQaService.ask(record.getId(), new AskRequest("报销提交什么？", 3, null), List.of());

        assertThat(response.evidences()).hasSize(1);
        assertThat(response.evidences().get(0).citation()).isEqualTo(1);
    }

    @Test
    void shouldRejectWhenDocumentNotIndexed() {
        DocumentRecord record = indexedDocument();
        record.setIndexStatus(DocumentIndexStatus.NOT_INDEXED);
        documentRepository.save(record);

        assertThatThrownBy(() -> ragQaService.ask(record.getId(), new AskRequest("问题", 3, null), List.of()))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("尚未建立有效索引");
    }

    @Test
    void shouldReturnStandardRefusalWhenModelKeepsRejecting() {
        DocumentRecord record = indexedDocument();
        documentRepository.save(record);
        seedChunk(record.getId(), "出差人员需在出差返回 10 个工作日内办理报销手续");

        mockChatOnce("依据不足，未找到足够制度依据");

        var response = ragQaService.ask(record.getId(), new AskRequest("出差几天报销", 3, null), List.of());

        assertThat(response.grounded()).isFalse();
        assertThat(response.answer()).isEqualTo("依据不足，未找到足够制度依据");
    }

    @Test
    void optInTraceShouldDistinguishZeroCitationFromExplicitModelRefusal() throws Exception {
        var record = indexedDocument();
        documentRepository.save(record);
        seedChunk(record.getId(), "境外出差按照公司相关规定执行。");
        var traceDirectory = tempDir.resolve("traces");
        ragProperties.setGenerationTraceDirectory(traceDirectory.toString());
        when(chatService.chatOnceJson(anyString(), anyString())).thenReturn(
                "{\"answer\":\"境外出差应另按公司相关规定执行\",\"cite\":0}",
                "{\"answer\":\"依据不足，未找到足够制度依据\",\"cite\":0}");
        var response = ragQaService.ask(record.getId(), new AskRequest("境外如何办理？", 3, null), List.of());
        assertThat(response.grounded()).isFalse();
        try (var files = java.nio.file.Files.list(traceDirectory)) {
            var traces = files.toList();
            assertThat(traces).hasSize(1);
            var json = new com.fasterxml.jackson.databind.ObjectMapper().readTree(traces.get(0).toFile());
            assertThat(json.get("attempts").get(0).get("assessment").asText()).isEqualTo("MODEL_ZERO_CITATION");
            assertThat(json.get("attempts").get(1).get("assessment").asText()).isEqualTo("MODEL_EXPLICIT_REFUSAL");
            assertThat(json.get("attempts").get(0).get("raw_response").asText()).contains("境外出差");
            assertThat(json.get("final_answer").asText()).isEqualTo(response.answer());
        }
    }

    @Test
    void shouldRefineWhenFirstDraftIsMetaCommentary() {
        DocumentRecord record = indexedDocument();
        documentRepository.save(record);
        seedChunk(record.getId(), "凭考勤审批结果、出差审批单及有效差旅费发票办理核销");

        org.mockito.Mockito.when(chatService.chatOnceJson(anyString(), anyString()))
                .thenReturn(
                        "{\"answer\":\"依据不足，未找到足够制度依据\",\"cite\":0}",
                        "{\"answer\":\"需提交考勤审批结果、出差审批单及有效差旅费发票\",\"cite\":1}"
                );

        var response = ragQaService.ask(record.getId(), new AskRequest("需要啥材料？", 3, null), List.of());

        assertThat(response.answer()).contains("考勤审批结果");
        assertThat(response.answer()).doesNotContain("我应该");
    }

    @Test
    void shouldNotConcatenateEvidenceCommentaryAsAnswer() {
        DocumentRecord record = indexedDocument();
        documentRepository.save(record);
        seedChunk(record.getId(), "凭考勤审批结果、出差审批单及有效差旅费发票办理核销");

        mockJsonAnswer("需提交考勤审批结果、出差审批单及有效差旅费发票。[1]");

        var response = ragQaService.ask(record.getId(), new AskRequest("需要啥材料？", 3, null), List.of());

        assertThat(response.answer()).contains("考勤审批结果");
        assertThat(response.answer()).doesNotContain("其他证据");
        assertThat(response.answer()).doesNotContain("似乎不直接相关");
    }

    @Test
    void shouldStripLeadingDiscourseConnectors() {
        DocumentRecord record = indexedDocument();
        documentRepository.save(record);
        seedChunk(record.getId(), "出差人员需在出差返回 10 个工作日内办理报销手续");

        mockJsonAnswer("所以，报销时限是出差返回后 10 个工作日内。[1]");

        var response = ragQaService.ask(record.getId(), new AskRequest("出差回来几天报销？", 3, null), List.of());

        assertThat(response.answer()).startsWith("报销时限");
        assertThat(response.answer()).doesNotStartWith("所以");
    }

    @Test
    void shouldNotTreatQuotedRefusalInstructionAsAnswer() {
        DocumentRecord record = indexedDocument();
        documentRepository.save(record);
        seedChunk(record.getId(), "出差人员需在出差返回 10 个工作日内办理报销手续");

        mockJsonAnswer("出差报销需在出差返回10个工作日内办理。[1]");

        var response = ragQaService.ask(record.getId(), new AskRequest("出差几天报销", 3, null), List.of());

        assertThat(response.grounded()).isTrue();
        assertThat(response.answer()).contains("10");
        assertThat(response.answer()).contains("[1]");
        assertThat(response.answer()).doesNotContain("依据不足");
    }

    @Test
    void shouldStripModelReasoningAndKeepCitedConclusion() {
        DocumentRecord record = indexedDocument();
        documentRepository.save(record);
        seedChunk(record.getId(), "出差人员需在出差返回 10 个工作日内办理报销手续");

        mockJsonAnswer("出差人员需在出差返回 10 个工作日内办理报销手续。[1]");

        var response = ragQaService.ask(record.getId(), new AskRequest("出差回来几天报销？", 3, null), List.of());

        assertThat(response.answer()).doesNotContain("首先");
        assertThat(response.answer()).contains("10");
        assertThat(response.answer()).contains("[1]");
        assertThat(response.grounded()).isTrue();
    }

    @Test
    void shouldIncludeContextTurnCountForFollowUpQuestion() {
        DocumentRecord record = indexedDocument();
        documentRepository.save(record);
        seedChunk(record.getId(), "出差人员凭考勤审批结果、出差审批单及有效差旅费发票办理核销");

        mockStreamAnswer("需提交考勤审批结果、出差审批单及有效差旅费发票。[1]");

        var response = ragQaService.ask(
                record.getId(),
                new AskRequest("那需要提交什么材料？", 3, "session-1"),
                List.of(new ConversationTurn("出差回来几天内报销？", "10 个工作日内办理报销手续。[1]", List.of("prior-source")))
        );

        assertThat(response.contextTurnCount()).isEqualTo(1);
        assertThat(response.sourceDocumentIds()).containsExactly(record.getId(), "prior-source");
        assertThat(response.candidates().get(0).documentId()).isEqualTo(record.getId());
        assertThat(response.grounded()).isTrue();
    }

    @Test
    void shouldProvideLaterRetrievedQualifyingClauseToAnswerModel() {
        DocumentRecord record = indexedDocument();
        documentRepository.save(record);
        var chunks = new java.util.ArrayList<TextChunk>();
        for (int i = 1; i <= 5; i++) {
            String text = i == 5 ? "各单位须制定实施细则，不得简单执行标准上限" : "差旅费用和住宿标准";
            chunks.add(new TextChunk("c" + i, record.getId(), "policy.pdf", "v1", i, 33,
                    "policy.pdf · 第33页", text, "hash" + i,
                    List.of(1f, 0f, 0f, 0f, 0f, 0f, 0f, 0f), false));
        }
        chunkRepository.insertPending(record.getId(), "v1", chunks);
        chunkRepository.activateVersion(record.getId(), "v1");
        when(chatService.chatOnceJson(anyString(), anyString())).thenAnswer(inv -> {
            String prompt = inv.getArgument(1);
            assertThat(prompt).contains("[5] 来源：policy.pdf · 第33页", "不得简单执行标准上限");
            return "{\"answer\":\"须按单位实施细则办理，不能简单执行上限\",\"cite\":5}";
        });

        var response = ragQaService.ask(record.getId(), new AskRequest("能按上限全额报销吗？", 5, null), List.of());

        assertThat(response.candidates()).hasSize(5);
        assertThat(response.evidences()).extracting(e -> e.citation()).containsExactly(5);
    }

    @Test
    void approvalGuidanceIsOptInAndDoesNotChangeRetrievedEvidence() {
        DocumentRecord record = indexedDocument();
        documentRepository.save(record);
        seedChunk(record.getId(), "副职休假在三天以内由主管批准，超过三天还须经理批准。");
        var prompts = new java.util.ArrayList<String>();
        when(chatService.chatOnceJson(anyString(), anyString())).thenAnswer(inv -> {
            prompts.add(inv.getArgument(1));
            return "{\"answer\":\"请假2天由主管批准，4天由主管批准后还须经理批准\",\"cite\":1}";
        });
        var request = new AskRequest("请假2天与4天的审批有什么不同？", 3, null);
        var baseline = ragQaService.ask(record.getId(), request, List.of());
        ragProperties.setApprovalAnswerFocusEnabled(true);
        var focused = ragQaService.ask(record.getId(), request, List.of());
        assertThat(prompts.get(0)).doesNotContain("【审批条件回答重点】");
        assertThat(prompts.get(1)).contains("【审批条件回答重点】", "追加审批", "个案天数不是制度阈值");
        assertThat(focused.candidates()).isEqualTo(baseline.candidates());
    }

    @Test
    void unsupportedApprovalBoundRetriesWithoutChangingEvidence() {
        DocumentRecord record = indexedDocument();
        documentRepository.save(record);
        seedChunk(record.getId(), "副职休假在三天以内由主管批准，超过三天还须经理批准。");
        ragProperties.setApprovalThresholdCheckEnabled(true);
        when(chatService.chatOnceJson(anyString(), anyString()))
                .thenReturn("{\"answer\":\"请假2天以内由主管批准，超过2天由经理批准\",\"cite\":1}")
                .thenReturn("{\"answer\":\"三天以内由主管批准，超过三天还须经理批准；2天由主管批准，4天还须经理批准\",\"cite\":1}");
        var response = ragQaService.ask(record.getId(), new AskRequest("请假2天与4天的审批有什么不同？",3,null),List.of());
        assertThat(response.answer()).contains("三天以内", "还须经理").doesNotContain("2天以内");
        org.mockito.Mockito.verify(chatService,org.mockito.Mockito.times(2)).chatOnceJson(anyString(),anyString());
    }

    @Test
    void persistentUnsupportedApprovalBoundsFailClosed() {
        DocumentRecord record = indexedDocument();
        documentRepository.save(record);
        seedChunk(record.getId(), "副职休假在三天以内由主管批准，超过三天还须经理批准。");
        ragProperties.setApprovalThresholdCheckEnabled(true);
        when(chatService.chatOnceJson(anyString(), anyString()))
                .thenReturn("{\"answer\":\"请假2天以内由主管批准，超过2天由经理批准\",\"cite\":1}");
        var response = ragQaService.ask(record.getId(), new AskRequest("请假2天与4天的审批有什么不同？",3,null),List.of());
        assertThat(response.grounded()).isFalse();
        assertThat(response.evidences()).isEmpty();
        assertThat(response.answer()).contains("未通过制度条件核验");
        assertThat(response.status()).isEqualTo("ANSWER_VALIDATION_FAILED");
        org.mockito.Mockito.verify(chatService,org.mockito.Mockito.times(2)).chatOnceJson(anyString(),anyString());
    }

    @Test
    void decomposedCasesShareEvidenceAndEmitOneCombinedAnswer() {
        DocumentRecord record = indexedDocument();
        documentRepository.save(record);
        seedChunk(record.getId(), "副职休假在三天以内由主管副总经理批准，超过三天还须总经理批准。");
        ragProperties.setApprovalCaseDecompositionEnabled(true);
        ragProperties.setApprovalThresholdCheckEnabled(true);
        when(chatService.chatOnceJson(anyString(), anyString())).thenAnswer(inv -> {
            String prompt = inv.getArgument(1);
            assertThat(prompt).contains("[1] 来源：policy.pdf", "三天以内");
            assertThat(prompt).doesNotContain("【问题】\n中层副职请假2天与4天");
            return prompt.contains("【问题】\n中层副职请假2天")
                    ? "{\"answer\":\"请假2天，须主管副总经理批准\",\"cite\":1}"
                    : "{\"answer\":\"请假4天，须主管副总经理批准，超过三天还须总经理批准\",\"cite\":1}";
        });
        var deltas = new java.util.ArrayList<String>();
        var response = ragQaService.streamAsk(record.getId(),
                new AskRequest("中层副职请假2天与4天的审批有什么不同？",3,null),List.of(),deltas::add);
        assertThat(response.answer()).contains("2天：", "4天：", "还须总经理");
        assertThat(response.candidates()).hasSize(1);
        assertThat(response.evidences()).hasSize(1);
        assertThat(deltas).containsExactly(response.answer());
        org.mockito.Mockito.verify(chatService,org.mockito.Mockito.times(2)).chatOnceJson(anyString(),anyString());
    }

    @Test
    void oneFailedCaseDoesNotExposeAnApparentlyCompleteComparison() {
        DocumentRecord record = indexedDocument();
        documentRepository.save(record);
        seedChunk(record.getId(), "副职休假在三天以内由主管批准，超过三天还须经理批准。");
        ragProperties.setApprovalCaseDecompositionEnabled(true);
        when(chatService.chatOnceJson(anyString(), anyString())).thenAnswer(inv -> {
            String prompt = inv.getArgument(1);
            return prompt.contains("【问题】\n请假2天")
                    ? "{\"answer\":\"请假2天，须主管领导批准\",\"cite\":1}"
                    : "{\"answer\":\"依据不足，未找到足够制度依据\",\"cite\":0}";
        });
        var response = ragQaService.ask(record.getId(),new AskRequest("请假2天与4天的审批有什么不同？",3,null),List.of());
        assertThat(response.grounded()).isFalse();
        assertThat(response.answer()).doesNotContain("2天：");
        assertThat(response.evidences()).isEmpty();
    }

    @Test
    void filingConditionFailurePropagatesFromChildToOriginalComparison() {
        DocumentRecord record = indexedDocument();
        documentRepository.save(record);
        seedChunk(record.getId(), "副职三天以内由主管批准；超过三天以上的事假的还须经行政部门审批备案。");
        ragProperties.setApprovalCaseDecompositionEnabled(true);
        ragProperties.setApprovalConditionCheckEnabled(true);
        when(chatService.chatOnceJson(anyString(),anyString()))
                .thenReturn("{\"answer\":\"须主管批准并经行政部门审批备案\",\"cite\":1}");
        var response = ragQaService.ask(record.getId(),new AskRequest("请事假2天与4天的审批和备案有什么不同？",3,null),List.of());
        assertThat(response.status()).isEqualTo("ANSWER_VALIDATION_FAILED");
        assertThat(response.answer()).contains("未通过制度条件核验").doesNotContain("依据不足");
        assertThat(response.grounded()).isFalse();
        assertThat(response.evidences()).isEmpty();
    }

    @Test
    void omittedActorApprovalRetriesWithSourceBeforePublishing() {
        DocumentRecord record = indexedDocument();
        documentRepository.save(record);
        seedChunk(record.getId(), "超过三天以上的事假的还须经行政部门审批备案。");
        ragProperties.setApprovalConditionCheckEnabled(true);
        when(chatService.chatOnceJson(anyString(),anyString()))
                .thenReturn("{\"answer\":\"需主管批准；行政部门备案\",\"cite\":1}",
                        "{\"answer\":\"需行政部门审批备案\",\"cite\":1}");
        var response = ragQaService.ask(record.getId(),new AskRequest("请事假4天需要哪些审批和备案？",3,null),List.of());
        assertThat(response.status()).isEqualTo("ANSWERED");
        assertThat(response.answer()).contains("行政部门审批备案");
        var prompts = org.mockito.ArgumentCaptor.forClass(String.class);
        org.mockito.Mockito.verify(chatService,org.mockito.Mockito.times(2)).chatOnceJson(anyString(),prompts.capture());
        assertThat(prompts.getAllValues().get(1)).contains("遗漏原文同一主体的审批行为", "超过三天以上的事假");
    }

    @Test
    void repeatedComparisonsHaveUnambiguousParentChildTraces() throws Exception {
        DocumentRecord record = indexedDocument();
        documentRepository.save(record);
        seedChunk(record.getId(), "副职休假在三天以内由主管批准，超过三天还须经理批准。");
        ragProperties.setApprovalCaseDecompositionEnabled(true);
        Path directory = tempDir.resolve("traces");
        ragProperties.setGenerationTraceDirectory(directory.toString());
        when(chatService.chatOnceJson(anyString(),anyString()))
                .thenReturn("{\"answer\":\"请假须按照制度由主管批准\",\"cite\":1}");
        for (int i = 0; i < 2; i++) ragQaService.ask(record.getId(),
                new AskRequest("副职请假2天与4天的审批有什么不同？",3,null),List.of());
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        var records = new java.util.HashMap<String, com.fasterxml.jackson.databind.JsonNode>();
        try (var files = java.nio.file.Files.list(directory)) {
            for (Path file : files.toList()) {
                var trace = mapper.readTree(file.toFile());
                assertThat(file.getFileName().toString()).isEqualTo(trace.path("trace_id").asText() + ".json");
                assertThat(trace.path("schema_version").asInt()).isEqualTo(2);
                records.put(trace.path("trace_id").asText(),trace);
            }
        }
        assertThat(records).hasSize(6);
        var roots = records.values().stream().filter(t -> t.path("parent_trace_id").isNull()).toList();
        assertThat(roots).hasSize(2);
        for (var root : roots) {
            assertThat(root.path("record_type").asText()).isEqualTo("comparison");
            assertThat(root.path("root_trace_id").asText()).isEqualTo(root.path("trace_id").asText());
            for (var item : root.path("attempts")) {
                var child = records.get(item.path("child_trace_id").asText());
                assertThat(child).isNotNull();
                assertThat(child.path("parent_trace_id").asText()).isEqualTo(root.path("trace_id").asText());
                assertThat(child.path("root_trace_id").asText()).isEqualTo(root.path("trace_id").asText());
                assertThat(child.path("case_index").asInt()).isEqualTo(item.path("case_index").asInt());
                assertThat(child.path("question").asText()).isEqualTo(item.path("subquestion").asText());
                assertThat(child.path("final_answer").asText()).isEqualTo(item.path("answer").asText());
                assertThat(child.path("candidates")).isEqualTo(root.path("candidates"));
            }
        }
    }

    @Test
    void traceKeepsRetryOrderAndDisabledDiagnosticsWriteNothing() throws Exception {
        DocumentRecord record = indexedDocument();
        documentRepository.save(record);
        seedChunk(record.getId(), "超过三天以上的事假的还须经行政部门审批备案。");
        ragProperties.setApprovalConditionCheckEnabled(true);
        Path directory = tempDir.resolve("retry-traces");
        ragProperties.setGenerationTraceDirectory(directory.toString());
        when(chatService.chatOnceJson(anyString(),anyString()))
                .thenReturn("{\"answer\":\"需主管批准；行政部门备案\",\"cite\":1}",
                        "{\"answer\":\"需行政部门审批备案\",\"cite\":1}");
        var response = ragQaService.ask(record.getId(),new AskRequest("请事假4天需要哪些审批和备案？",3,null),List.of());
        try (var files = java.nio.file.Files.list(directory)) {
            var traces = files.toList();
            assertThat(traces).hasSize(1);
            var trace = new com.fasterxml.jackson.databind.ObjectMapper().readTree(traces.get(0).toFile());
            assertThat(trace.path("record_type").asText()).isEqualTo("generation");
            assertThat(trace.path("parent_trace_id").isNull()).isTrue();
            assertThat(trace.path("attempts").size()).isEqualTo(2);
            assertThat(trace.path("attempts").get(0).path("attempt_index").asInt()).isEqualTo(1);
            assertThat(trace.path("attempts").get(0).path("approval_validation_problem").asText()).contains("同一主体");
            assertThat(trace.path("attempts").get(1).path("attempt_index").asInt()).isEqualTo(2);
            assertThat(trace.path("final_answer").asText()).isEqualTo(response.answer());
            assertThat(response.generationTraceId()).isEqualTo(trace.path("root_trace_id").asText());
            assertThat(trace.path("research_flags").path("approval_condition_check").asBoolean()).isTrue();
            assertThat(trace.path("configured_retrieval").path("mode").asText()).isEqualTo("VECTOR");
        }
        ragProperties.setGenerationTraceDirectory("");
        var withoutDiagnostics = ragQaService.ask(record.getId(),new AskRequest("请事假4天需要哪些审批和备案？",3,null),List.of());
        assertThat(withoutDiagnostics.generationTraceId()).isNull();
        try (var files = java.nio.file.Files.list(directory)) {
            assertThat(files.count()).isEqualTo(1);
        }
    }

    private DocumentRecord indexedDocument() {
        DocumentRecord record = new DocumentRecord();
        record.setId("doc-qa-1");
        record.setOriginalFilename("policy.pdf");
        record.setStorageFilename("doc-qa-1.pdf");
        record.setFileHash("hash");
        record.setFileSizeBytes(10);
        record.setParseStatus(DocumentParseStatus.PARSED);
        record.setParseMessage("ok");
        record.setTotalPages(33);
        record.setIndexStartPage(31);
        record.setIndexEndPage(33);
        record.setIndexStatus(DocumentIndexStatus.INDEXED);
        record.setChunkCount(1);
        record.setUploadedAt(Instant.now());
        record.setParsedAt(Instant.now());
        return record;
    }

    private void mockChatOnce(String answer) {
        mockJsonAnswer(answer);
    }

    private void mockJsonAnswer(String visibleAnswer) {
        if (visibleAnswer.strip().equals("依据不足，未找到足够制度依据")) {
            org.mockito.Mockito.when(chatService.chatOnceJson(anyString(), anyString()))
                    .thenReturn("{\"answer\":\"" + visibleAnswer + "\",\"cite\":0}");
            return;
        }
        int cite = 1;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\[(\\d+)]").matcher(visibleAnswer);
        String body = visibleAnswer;
        if (m.find()) {
            cite = Integer.parseInt(m.group(1));
            body = visibleAnswer.substring(0, m.start()).strip();
            if (body.endsWith("。")) {
                body = body.substring(0, body.length() - 1).strip();
            }
        }
        String json = "{\"answer\":\"" + body.replace("\"", "\\\"") + "\",\"cite\":" + cite + "}";
        org.mockito.Mockito.when(chatService.chatOnceJson(anyString(), anyString())).thenReturn(json);
    }

    private void mockStreamAnswer(String answer) {
        mockChatOnce(answer);
    }

    private void seedChunk(String documentId, String text) {
        float[] vector = new float[8];
        vector[0] = 1f;
        List<Float> embedding = new java.util.ArrayList<>();
        for (float v : vector) {
            embedding.add(v);
        }
        TextChunk chunk = new TextChunk(
                "c1", documentId, "policy.pdf", "v1", 1, 33,
                "policy.pdf · 第33页", text, "hash1", embedding, false
        );
        chunkRepository.insertPending(documentId, "v1", List.of(chunk));
        chunkRepository.activateVersion(documentId, "v1");
    }
}
