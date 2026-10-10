package com.enterpriseqa.qa;

import com.enterpriseqa.chat.OllamaChatService;
import com.enterpriseqa.common.ApiException;
import com.enterpriseqa.config.AppRagProperties;
import com.enterpriseqa.document.model.*;
import com.enterpriseqa.document.repository.*;
import com.enterpriseqa.document.service.DocumentPublishService;
import com.enterpriseqa.embedding.OllamaEmbeddingService;
import com.enterpriseqa.knowledge.KnowledgeBaseAccessService;
import com.enterpriseqa.qa.conversation.ConversationQueryRewriter;
import com.enterpriseqa.qa.dto.AskRequest;
import com.enterpriseqa.retrieval.ChunkRetrievalService;
import com.enterpriseqa.retrieval.RetrievalMode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class WorkspaceKnowledgeBaseScopeTest {
    private final DocumentRepository documents = mock(DocumentRepository.class);
    private final ChunkRepository chunks = mock(ChunkRepository.class);
    private final KnowledgeBaseAccessService access = mock(KnowledgeBaseAccessService.class);
    private final DocumentPublishService publish = mock(DocumentPublishService.class);
    private final ChunkRetrievalService retrieval = mock(ChunkRetrievalService.class);
    private final OllamaChatService chat = mock(OllamaChatService.class);
    private RagQaService service;
    private AppRagProperties properties;

    @BeforeEach void setup() {
        var rewriter = mock(ConversationQueryRewriter.class);
        when(rewriter.rewriteForRetrieval(anyString(), anyList())).thenAnswer(i -> i.getArgument(0));
        when(publish.isQueryable(any())).thenAnswer(i ->
                ((DocumentRecord) i.getArgument(0)).getPublishStatus() == DocumentPublishStatus.PUBLISHED);
        when(chunks.countActiveByDocumentId(anyString())).thenReturn(1);
        when(retrieval.retrieveAcrossDocuments(anyString(), anyInt(), anySet()))
                .thenReturn(new ChunkRetrievalService.RetrievalResult(RetrievalMode.HYBRID, List.of()));
        properties = new AppRagProperties();
        service = new RagQaService(documents, chunks, mock(OllamaEmbeddingService.class), chat,
                properties, publish, retrieval, rewriter, access);
    }

    private DocumentRecord document(String id, String kb) {
        var doc = new DocumentRecord();
        doc.setId(id); doc.setKnowledgeBaseId(kb);
        doc.setIndexStatus(DocumentIndexStatus.INDEXED);
        doc.setPublishStatus(DocumentPublishStatus.PUBLISHED);
        return doc;
    }

    private void seed(DocumentRecord... docs) {
        when(documents.findAll()).thenReturn(List.of(docs));
        for (var doc : docs) when(documents.findById(doc.getId())).thenReturn(Optional.of(doc));
        when(access.accessibleDocumentIds()).thenReturn(
                java.util.Arrays.stream(docs).map(DocumentRecord::getId).collect(java.util.stream.Collectors.toSet()));
    }

    @Test void selectedCompanyIncludesItsMultipleDocumentsAndExcludesOtherCompaniesAndDrafts() {
        var a = document("a", "company-a");
        var audit = document("audit", "company-a");
        var other = document("other", "company-b");
        var draft = document("draft", "company-a"); draft.setPublishStatus(DocumentPublishStatus.DRAFT);
        seed(a, audit, other, draft);
        var response = service.streamAskAcrossAccessible(
                new AskRequest("流程是什么？", 5, null, "company-a"), List.of(), delta -> {});
        verify(retrieval).retrieveAcrossDocuments("流程是什么？", 5, Set.of("a", "audit"));
        assertThat(response.documentId()).isEqualTo(QaScope.forKnowledgeBase("company-a"));
        assertThat(response.sourceDocumentIds()).isEmpty(); // scope IDs must not become document dependencies
    }

    @Test void multipleCompaniesCannotSilentlyUseAllAccessibleDocuments() {
        seed(document("a", "company-a"), document("b", "company-b"));
        assertThatThrownBy(() -> service.resolveWorkspaceScope(null)).isInstanceOf(ApiException.class)
                .hasMessageContaining("请选择");
        verifyNoInteractions(retrieval, chat);
    }

    @Test void explicitPolicyScopeIsResolvedOnlyInsideSelectedPublishedKnowledgeBase() {
        properties.setDocumentIntentScopeEnabled(true);
        var hr = document("hr", "company-a"); hr.setOriginalFilename("A_劳动人事管理制度.pdf");
        var pay = document("pay", "company-a"); pay.setOriginalFilename("A_工资管理制度.pdf");
        var foreign = document("foreign", "company-b"); foreign.setOriginalFilename("B_劳动人事管理制度.pdf");
        var draft = document("draft", "company-a"); draft.setOriginalFilename("A_劳动人事管理制度草案.pdf");
        draft.setPublishStatus(DocumentPublishStatus.DRAFT);
        seed(hr, pay, foreign, draft);
        service.streamAskAcrossAccessible(new AskRequest("该劳动人事制度只适用于母公司吗？", 5, null, "company-a"),
                List.of(), delta -> {});
        verify(retrieval).retrieveAcrossDocuments("该劳动人事制度只适用于母公司吗？", 5, Set.of("hr"));
    }

    @Test void policyNameOutsideSelectedKnowledgeBaseCannotBroadenScope() {
        properties.setDocumentIntentScopeEnabled(true);
        var pay = document("pay", "company-a"); pay.setOriginalFilename("A_工资管理制度.pdf");
        var travel = document("travel", "company-b"); travel.setOriginalFilename("B_差旅管理办法.pdf");
        seed(pay, travel);
        service.streamAskAcrossAccessible(new AskRequest("差旅管理办法有哪些要求？", 5, null, "company-a"),
                List.of(), delta -> {});
        verify(retrieval).retrieveAcrossDocuments("差旅管理办法有哪些要求？", 5, Set.of("pay"));
    }

    @Test void oldClientWithOnlyOneCompanyResolvesToThatCompany() {
        seed(document("a", "company-a"), document("audit", "company-a"));
        assertThat(service.resolveWorkspaceScope(null)).isEqualTo(QaScope.forKnowledgeBase("company-a"));
        verify(access).requireQueryableKnowledgeBase("company-a");
    }

    @Test void unauthorizedSelectedKnowledgeBaseFailsBeforeRetrievalOrGeneration() {
        when(access.requireQueryableKnowledgeBase("denied"))
                .thenThrow(new ApiException(HttpStatus.FORBIDDEN, "无权访问该知识库"));
        assertThatThrownBy(() -> service.streamAskAcrossAccessible(
                new AskRequest("问题", 5, null, "denied"), List.of(), delta -> {}))
                .isInstanceOf(ApiException.class).hasMessageContaining("无权");
        verifyNoInteractions(retrieval, chat);
    }

    @Test void emptySelectedCompanyDoesNotFallBackToAnotherCompany() {
        seed(document("b", "company-b"));
        assertThatThrownBy(() -> service.streamAskAcrossAccessible(
                new AskRequest("问题", 5, null, "company-a"), List.of(), delta -> {}))
                .isInstanceOf(ApiException.class).hasMessageContaining("暂无可问答");
        verifyNoInteractions(retrieval, chat);
    }
}
