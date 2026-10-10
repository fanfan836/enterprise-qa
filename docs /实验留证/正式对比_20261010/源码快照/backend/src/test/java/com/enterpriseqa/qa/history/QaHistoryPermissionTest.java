package com.enterpriseqa.qa.history;

import com.enterpriseqa.common.ApiException;
import com.enterpriseqa.config.AppRagProperties;
import com.enterpriseqa.document.model.DocumentPublishStatus;
import com.enterpriseqa.document.model.DocumentRecord;
import com.enterpriseqa.document.repository.DocumentRepository;
import com.enterpriseqa.knowledge.*;
import com.enterpriseqa.qa.dto.AskResponse;
import com.enterpriseqa.qa.dto.AskRequest;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class QaHistoryPermissionTest {
    private final QaHistoryRepository history = mock(QaHistoryRepository.class);
    private final DocumentRepository documents = mock(DocumentRepository.class);
    private final KnowledgeBaseRepository bases = mock(KnowledgeBaseRepository.class);
    private QaHistoryService service;
    private final Map<String, DocumentRecord> records = new HashMap<>();
    private final Set<String> grants = new HashSet<>(List.of("a", "b"));
    private final Set<String> disabled = new HashSet<>();
    private final Instant now = Instant.now();

    @BeforeEach void setup() {
        login("employee", "ROLE_EMPLOYEE");
        for (String id : List.of("a", "b")) {
            DocumentRecord doc = new DocumentRecord();
            doc.setId(id); doc.setKnowledgeBaseId(id);
            doc.setPublishStatus(DocumentPublishStatus.PUBLISHED);
            records.put(id, doc);
        }
        when(documents.findById(anyString())).thenAnswer(i -> Optional.ofNullable(records.get(i.getArgument(0))));
        when(bases.findById(anyString())).thenAnswer(i -> {
            String id = i.getArgument(0);
            return Optional.of(new KnowledgeBaseRecord(id, id, "", disabled.contains(id)
                    ? KnowledgeBaseStatus.DISABLED : KnowledgeBaseStatus.ENABLED, now, now));
        });
        when(bases.hasGrant(anyString(), eq("employee"))).thenAnswer(i -> grants.contains(i.getArgument(0)));
        AppRagProperties properties = new AppRagProperties(); properties.setMultiTurnEnabled(true);
        service = new QaHistoryService(history, new KnowledgeBaseAccessService(bases, documents), documents, properties);
        when(history.findSessionForUser("s", "employee")).thenReturn(Optional.of(
                new QaHistoryRepository.QaSessionRow("s", "employee", "__ALL__", "t", now, now)));
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }
    private void login(String user, String role) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                user, "", List.of(new SimpleGrantedAuthority(role))));
    }
    private QaHistoryRepository.QaMessageRow message(String id, String scope, List<String> sources) {
        return new QaHistoryRepository.QaMessageRow(id, "s", "问题", "私有回答", true, "ANSWERED", scope,
                "m", "e", null, null, 1, 1, 1, 1, 1,
                List.of(new AskResponse.Evidence(1, "chunk", 1, 1, "制度.pdf", "条款", "私有证据", 0.1, "a")),
                List.of(new AskResponse.Evidence(1, "chunk", 1, 1, "制度.pdf", "条款", "私有证据", 0.1, "a")), now, sources, "private-trace-root");
    }
    private void seed(QaHistoryRepository.QaMessageRow message) {
        when(history.findMessage("s", message.id())).thenReturn(Optional.of(message));
        when(history.listMessages("s")).thenReturn(List.of(message));
    }
    private void assertHidden() {
        assertThat(service.getMyMessage("s", "m").answer()).isEmpty();
        assertThat(service.getMyMessage("s", "m").accessRestricted()).isTrue();
        assertThat(service.getMyMessageEvidences("s", "m").candidates()).isEmpty();
        assertThat(service.getMyMessageEvidences("s", "m").evidences()).isEmpty();
        assertThat(service.getMySession("s").messages().get(0).answerPreview()).isEmpty();
        assertThat(service.loadConversationContext("s", "__ALL__")).isEmpty();
    }
    @Test void authorizedAcrossDocumentsRemainsReadable() {
        seed(message("m", "__ALL__", List.of("a", "b")));
        assertThat(service.getMyMessage("s", "m").answer()).isEqualTo("私有回答");
        assertThat(service.getMyMessageEvidences("s", "m").evidences()).hasSize(1);
        assertThat(service.loadConversationContext("s", "__ALL__").get(0).sourceDocumentIds())
                .containsExactly("a", "b");
    }
    @ParameterizedTest @ValueSource(strings={"revoke", "disable", "unpublish", "delete"})
    void inaccessibleContextDependencyHidesAnswerEvenWhenCurrentCitationIsStillAllowed(String change) {
        seed(message("m", "__ALL__", List.of("a", "b")));
        switch(change) {
            case "revoke" -> grants.remove("b");
            case "disable" -> disabled.add("b");
            case "unpublish" -> records.get("b").setPublishStatus(DocumentPublishStatus.DRAFT);
            case "delete" -> records.remove("b");
        }
        assertHidden();
    }
    @Test void legacyAcrossDocumentsFailsClosed() {
        seed(message("m", "__ALL__", null)); assertHidden();
    }
    @Test void legacySingleDocumentStillChecksPermissionInsideAllScopeSession() {
        seed(message("m", "a", null)); grants.remove("a"); assertHidden();
    }
    @Test void legacySingleDocumentAllowedAndCarriesSourceToNextTurn() {
        seed(message("m", "a", null));
        assertThat(service.getMyMessage("s", "m").accessRestricted()).isFalse();
        assertThat(service.getMyMessage("s", "m").generationTraceId()).isEqualTo("private-trace-root");
        assertThat(service.loadConversationContext("s", "__ALL__").get(0).sourceDocumentIds()).containsExactly("a");
    }
    @Test void deniedTurnsAreExcludedWhileAllowedTurnsRemain() {
        var allowed = message("allowed", "__ALL__", List.of("a"));
        var denied = message("denied", "__ALL__", List.of("a", "b"));
        grants.remove("b"); when(history.listMessages("s")).thenReturn(List.of(allowed, denied));
        assertThat(service.loadConversationContext("s", "__ALL__")).hasSize(1);
    }
    @Test void sessionOwnershipCannotBeBypassed() {
        assertThatThrownBy(() -> service.getMyMessage("other", "m")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.loadConversationContext("other", "__ALL__")).isInstanceOf(ApiException.class);
        verify(history, never()).findMessage("other", "m");
    }
    @Test void feedbackSnapshotRemainsAdminOnly() {
        seed(message("m", "__ALL__", null));
        assertThatThrownBy(() -> service.getMessageSnapshotForFeedback("s", "m")).isInstanceOf(ApiException.class);
        login("admin", "ROLE_ADMIN");
        assertThat(service.getMessageSnapshotForFeedback("s", "m").answer()).isEqualTo("私有回答");
        assertThat(service.getMessageSnapshotForFeedback("s", "m").accessRestricted()).isTrue();
    }
    @Test void persistenceAndReturnedResponseKeepContextDependencies() {
        AskResponse response = new AskResponse("__ALL__", "问题", "回答", true, "ANSWERED", "m", "e",
                null, null, 0, 0, 0, 0, 0, List.of(), List.of(), 1, null, null)
                .withGenerationTraceId("root-for-history")
                .withSourceDocumentIds(List.of("a", "b"));
        AskResponse saved = service.recordExchange("__ALL__", new AskRequest("问题", 3, "s"), response);
        assertThat(saved.sourceDocumentIds()).containsExactly("a", "b");
        assertThat(saved.generationTraceId()).isEqualTo("root-for-history");
        verify(history).insertMessage(anyString(), eq("s"), same(response));
    }

    @Test void knowledgeBaseScopeRemainsReadableAndRevocationAlsoHidesRefusals() {
        when(history.findSessionForUser("s", "employee")).thenReturn(Optional.of(
                new QaHistoryRepository.QaSessionRow("s", "employee", "__KB__:a", "t", now, now)));
        seed(message("m", "__KB__:a", List.of("a")));
        assertThat(service.getMyMessage("s", "m").accessRestricted()).isFalse();
        assertThat(service.loadConversationContext("s", "__KB__:a")).hasSize(1);
        grants.remove("a");
        assertThat(service.getMyMessage("s", "m").answer()).isEmpty();
        assertThat(service.getMyMessage("s", "m").generationTraceId()).isNull();
        assertThat(service.loadConversationContext("s", "__KB__:a")).isEmpty();
    }

    @Test void knowledgeBaseHistoryCannotCarrySourcesFromAnotherAuthorizedCompany() {
        when(history.findSessionForUser("s", "employee")).thenReturn(Optional.of(
                new QaHistoryRepository.QaSessionRow("s", "employee", "__KB__:a", "t", now, now)));
        seed(message("m", "__KB__:a", List.of("a", "b")));
        assertThat(service.getMyMessage("s", "m").answer()).isEmpty();
        assertThat(service.getMyMessageEvidences("s", "m").evidences()).isEmpty();
        assertThat(service.loadConversationContext("s", "__KB__:a")).isEmpty();
        assertThatThrownBy(() -> service.loadConversationContext("s", "__KB__:b"))
                .isInstanceOf(ApiException.class).hasMessageContaining("不匹配");
    }

    @Test void mismatchedResponseScopeIsNeverSavedToHistory() {
        AskResponse response = new AskResponse("__KB__:b", "问题", "回答", true, "ANSWERED", "m", "e",
                null, null, 0, 0, 0, 0, 0, List.of(), List.of(), 0, null, null);
        assertThatThrownBy(() -> service.recordExchange("__KB__:a", new AskRequest("问题", 3, null), response))
                .isInstanceOf(ApiException.class).hasMessageContaining("范围不一致");
        verify(history, never()).insertSession(anyString(), anyString(), anyString(), anyString());
        verify(history, never()).insertMessage(anyString(), anyString(), any());
    }

    @Test void disablingMultiTurnStillValidatesSessionOwnerAndCompanyBeforeGeneration() {
        AppRagProperties properties = new AppRagProperties(); properties.setMultiTurnEnabled(false);
        var singleTurn = new QaHistoryService(history, new KnowledgeBaseAccessService(bases, documents), documents, properties);
        when(history.findSessionForUser("s", "employee")).thenReturn(Optional.of(
                new QaHistoryRepository.QaSessionRow("s", "employee", "__KB__:a", "t", now, now)));
        assertThatThrownBy(() -> singleTurn.loadConversationContext("other", "__KB__:a"))
                .isInstanceOf(ApiException.class).hasMessageContaining("无权访问");
        assertThatThrownBy(() -> singleTurn.loadConversationContext("s", "__KB__:b"))
                .isInstanceOf(ApiException.class).hasMessageContaining("不匹配");
        assertThat(singleTurn.loadConversationContext("s", "__KB__:a")).isEmpty();
        verify(history, never()).listMessages(anyString());
    }
}
