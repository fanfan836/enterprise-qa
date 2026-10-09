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

        AppRagProperties ragProperties = new AppRagProperties();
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
