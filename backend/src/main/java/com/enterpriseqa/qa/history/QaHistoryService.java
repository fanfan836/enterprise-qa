package com.enterpriseqa.qa.history;

import com.enterpriseqa.common.ApiException;
import com.enterpriseqa.config.AppRagProperties;
import com.enterpriseqa.document.model.DocumentRecord;
import com.enterpriseqa.document.repository.DocumentRepository;
import com.enterpriseqa.knowledge.HistoricalContentAccess;
import com.enterpriseqa.knowledge.KnowledgeBaseAccessService;
import com.enterpriseqa.qa.conversation.ConversationTurn;
import com.enterpriseqa.qa.QaScope;
import com.enterpriseqa.qa.dto.AskRequest;
import com.enterpriseqa.qa.dto.AskResponse;
import com.enterpriseqa.qa.history.dto.QaMessageDetail;
import com.enterpriseqa.qa.history.dto.QaMessageEvidencesResponse;
import com.enterpriseqa.qa.history.dto.QaMessageSummary;
import com.enterpriseqa.qa.history.dto.QaSessionDetail;
import com.enterpriseqa.qa.history.dto.QaSessionSummary;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class QaHistoryService {

    private static final int MAX_SESSIONS = 50;
    private static final int TITLE_MAX_LEN = 80;

    private final QaHistoryRepository qaHistoryRepository;
    private final KnowledgeBaseAccessService knowledgeBaseAccessService;
    private final DocumentRepository documentRepository;
    private final AppRagProperties ragProperties;

    public QaHistoryService(
            QaHistoryRepository qaHistoryRepository,
            KnowledgeBaseAccessService knowledgeBaseAccessService,
            DocumentRepository documentRepository,
            AppRagProperties ragProperties
    ) {
        this.qaHistoryRepository = qaHistoryRepository;
        this.knowledgeBaseAccessService = knowledgeBaseAccessService;
        this.documentRepository = documentRepository;
        this.ragProperties = ragProperties;
    }

    public List<ConversationTurn> loadConversationContext(String sessionId, String documentId) {
        if (sessionId == null || sessionId.isBlank() || !ragProperties.isMultiTurnEnabled()) {
            return List.of();
        }
        QaHistoryRepository.QaSessionRow session = requireOwnedSession(sessionId);
        if (!documentScopeMatches(session.documentId(), documentId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "会话与所选文档不匹配，请新建会话");
        }
        List<QaHistoryRepository.QaMessageRow> messages = qaHistoryRepository.listMessages(sessionId);
        if (messages.isEmpty()) {
            return List.of();
        }
        int maxTurns = Math.max(1, ragProperties.getMaxContextTurns());
        int fromIndex = Math.max(0, messages.size() - maxTurns);
        return messages.subList(fromIndex, messages.size()).stream()
                .map(message -> new ConversationTurn(message.question(), message.answer()))
                .toList();
    }

    public AskResponse recordExchange(String documentId, AskRequest request, AskResponse response) {
        String username = knowledgeBaseAccessService.currentUsername();
        String sessionId = request.sessionId() == null ? "" : request.sessionId().strip();

        if (!sessionId.isEmpty()) {
            QaHistoryRepository.QaSessionRow session = qaHistoryRepository.findSessionForUser(sessionId, username)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "会话不存在或无权访问"));
            if (!documentScopeMatches(session.documentId(), documentId)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "会话与所选文档不匹配，请新建会话");
            }
        } else {
            sessionId = UUID.randomUUID().toString();
            String title = buildSessionTitle(request.question());
            qaHistoryRepository.insertSession(sessionId, username, documentId, title);
        }

        String messageId = UUID.randomUUID().toString();
        qaHistoryRepository.insertMessage(messageId, sessionId, response);
        qaHistoryRepository.touchSession(sessionId);

        return withHistoryIds(response, sessionId, messageId);
    }

    public List<QaSessionSummary> listMySessions() {
        String username = knowledgeBaseAccessService.currentUsername();
        return qaHistoryRepository.listSessionsForUser(username, MAX_SESSIONS).stream()
                .map(this::toSessionSummary)
                .toList();
    }

    public QaSessionDetail getMySession(String sessionId) {
        QaHistoryRepository.QaSessionRow session = requireOwnedSession(sessionId);
        List<QaMessageSummary> messages = qaHistoryRepository.listMessages(sessionId).stream()
                .map(message -> toMessageSummary(message, session.documentId()))
                .toList();
        return new QaSessionDetail(
                session.id(),
                session.title(),
                session.documentId(),
                resolveFilename(session.documentId()),
                session.createdAt(),
                session.updatedAt(),
                messages
        );
    }

    public QaMessageDetail getMyMessage(String sessionId, String messageId) {
        QaHistoryRepository.QaSessionRow session = requireOwnedSession(sessionId);
        QaHistoryRepository.QaMessageRow message = requireMessage(sessionId, messageId);
        HistoricalContentAccess access = evaluateAccess(message.documentId(), session.documentId());
        if (!access.permitted()) {
            return redactedMessageDetail(message, access.reason());
        }
        return fullMessageDetail(message, false, null);
    }

    public QaMessageEvidencesResponse getMyMessageEvidences(String sessionId, String messageId) {
        QaHistoryRepository.QaSessionRow session = requireOwnedSession(sessionId);
        QaHistoryRepository.QaMessageRow message = requireMessage(sessionId, messageId);
        HistoricalContentAccess access = evaluateAccess(message.documentId(), session.documentId());
        if (!access.permitted()) {
            return new QaMessageEvidencesResponse(
                    message.id(),
                    message.documentId(),
                    true,
                    access.reason(),
                    List.of(),
                    List.of()
            );
        }
        return new QaMessageEvidencesResponse(
                message.id(),
                message.documentId(),
                false,
                null,
                message.candidates(),
                message.evidences()
        );
    }

    public QaHistoryRepository.QaMessageRow requireOwnedMessage(String sessionId, String messageId) {
        requireOwnedSession(sessionId);
        return requireMessage(sessionId, messageId);
    }

    public QaMessageDetail getMessageForAdmin(String sessionId, String messageId) {
        knowledgeBaseAccessService.requireAdmin();
        QaHistoryRepository.QaMessageRow message = requireMessage(sessionId, messageId);
        HistoricalContentAccess access = evaluateAccess(message.documentId());
        if (!access.permitted()) {
            return redactedMessageDetail(message, access.reason());
        }
        return fullMessageDetail(message, false, null);
    }

    public QaMessageEvidencesResponse getMessageEvidencesForAdmin(String sessionId, String messageId) {
        knowledgeBaseAccessService.requireAdmin();
        QaHistoryRepository.QaMessageRow message = requireMessage(sessionId, messageId);
        HistoricalContentAccess access = evaluateAccess(message.documentId());
        if (!access.permitted()) {
            return new QaMessageEvidencesResponse(
                    message.id(),
                    message.documentId(),
                    true,
                    access.reason(),
                    List.of(),
                    List.of()
            );
        }
        return new QaMessageEvidencesResponse(
                message.id(),
                message.documentId(),
                false,
                null,
                message.candidates(),
                message.evidences()
        );
    }

    /** 反馈处理：展示归档快照，不因当前资料状态隐藏内容 */
    public QaMessageDetail getMessageSnapshotForFeedback(String sessionId, String messageId) {
        knowledgeBaseAccessService.requireAdmin();
        QaHistoryRepository.QaMessageRow message = requireMessage(sessionId, messageId);
        HistoricalContentAccess live = evaluateAccess(message.documentId());
        if (!live.permitted()) {
            return fullMessageDetail(
                    message,
                    true,
                    "以下为反馈关联的归档内容。当前资料状态：" + live.reason()
            );
        }
        return fullMessageDetail(message, false, null);
    }

    public QaMessageEvidencesResponse getEvidencesSnapshotForFeedback(String sessionId, String messageId) {
        knowledgeBaseAccessService.requireAdmin();
        QaHistoryRepository.QaMessageRow message = requireMessage(sessionId, messageId);
        HistoricalContentAccess live = evaluateAccess(message.documentId());
        String note = live.permitted()
                ? null
                : "以下为归档来源；当前资料状态：" + live.reason();
        return new QaMessageEvidencesResponse(
                message.id(),
                message.documentId(),
                !live.permitted(),
                note,
                message.candidates(),
                message.evidences()
        );
    }

    private QaHistoryRepository.QaSessionRow requireOwnedSession(String sessionId) {
        String username = knowledgeBaseAccessService.currentUsername();
        return qaHistoryRepository.findSessionForUser(sessionId, username)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "会话不存在或无权访问"));
    }

    private QaHistoryRepository.QaMessageRow requireMessage(String sessionId, String messageId) {
        return qaHistoryRepository.findMessage(sessionId, messageId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "消息不存在"));
    }

    private QaSessionSummary toSessionSummary(QaHistoryRepository.QaSessionRow session) {
        return new QaSessionSummary(
                session.id(),
                session.title(),
                session.documentId(),
                resolveFilename(session.documentId()),
                qaHistoryRepository.countMessages(session.id()),
                session.createdAt(),
                session.updatedAt()
        );
    }

    private QaMessageSummary toMessageSummary(
            QaHistoryRepository.QaMessageRow message,
            String sessionDocumentId
    ) {
        HistoricalContentAccess access = evaluateAccess(message.documentId(), sessionDocumentId);
        if (!access.permitted()) {
            return new QaMessageSummary(
                    message.id(),
                    message.question(),
                    "",
                    message.grounded(),
                    message.status(),
                    message.createdAt(),
                    true,
                    access.reason()
            );
        }
        return new QaMessageSummary(
                message.id(),
                message.question(),
                preview(message.answer()),
                message.grounded(),
                message.status(),
                message.createdAt(),
                false,
                null
        );
    }

    private QaMessageDetail fullMessageDetail(
            QaHistoryRepository.QaMessageRow message,
            boolean accessRestricted,
            String restrictionReason
    ) {
        return new QaMessageDetail(
                message.id(),
                message.sessionId(),
                message.documentId(),
                resolveFilename(message.documentId()),
                message.question(),
                message.answer(),
                message.grounded(),
                message.status(),
                message.chatModel(),
                message.embeddingModel(),
                message.indexStartPage(),
                message.indexEndPage(),
                message.candidateCount(),
                message.citedCount(),
                message.retrievalMs(),
                message.generationMs(),
                message.totalMs(),
                message.createdAt(),
                accessRestricted,
                restrictionReason
        );
    }

    private QaMessageDetail redactedMessageDetail(QaHistoryRepository.QaMessageRow message, String reason) {
        return new QaMessageDetail(
                message.id(),
                message.sessionId(),
                message.documentId(),
                resolveFilename(message.documentId()),
                message.question(),
                "",
                message.grounded(),
                message.status(),
                message.chatModel(),
                message.embeddingModel(),
                message.indexStartPage(),
                message.indexEndPage(),
                message.candidateCount(),
                message.citedCount(),
                message.retrievalMs(),
                message.generationMs(),
                message.totalMs(),
                message.createdAt(),
                true,
                reason
        );
    }

    private HistoricalContentAccess evaluateAccess(String documentId) {
        return evaluateAccess(documentId, null);
    }

    private HistoricalContentAccess evaluateAccess(String documentId, String sessionDocumentId) {
        if (QaScope.isAllAccessibleDocuments(documentId)
                || QaScope.isAllAccessibleDocuments(sessionDocumentId)) {
            return HistoricalContentAccess.permit();
        }
        DocumentRecord record = documentRepository.findById(documentId).orElse(null);
        return knowledgeBaseAccessService.evaluateHistoricalContentAccess(record);
    }

    private String resolveFilename(String documentId) {
        if (QaScope.isAllAccessibleDocuments(documentId)) {
            return "全部可访问资料";
        }
        return documentRepository.findById(documentId)
                .map(DocumentRecord::getOriginalFilename)
                .orElse("—");
    }

    private static AskResponse withHistoryIds(AskResponse response, String sessionId, String messageId) {
        return new AskResponse(
                response.documentId(),
                response.question(),
                response.answer(),
                response.grounded(),
                response.status(),
                response.chatModel(),
                response.embeddingModel(),
                response.indexStartPage(),
                response.indexEndPage(),
                response.candidateCount(),
                response.citedCount(),
                response.retrievalMs(),
                response.generationMs(),
                response.totalMs(),
                response.candidates(),
                response.evidences(),
                response.contextTurnCount(),
                sessionId,
                messageId
        );
    }

    private static boolean documentScopeMatches(String sessionDocumentId, String requestDocumentId) {
        if (QaScope.isAllAccessibleDocuments(sessionDocumentId)
                && QaScope.isAllAccessibleDocuments(requestDocumentId)) {
            return true;
        }
        return sessionDocumentId.equals(requestDocumentId);
    }

    private static String buildSessionTitle(String question) {
        String text = question == null ? "" : question.strip();
        if (text.isEmpty()) {
            return "未命名会话";
        }
        if (text.length() <= TITLE_MAX_LEN) {
            return text;
        }
        return text.substring(0, TITLE_MAX_LEN - 1) + "…";
    }

    private static String preview(String answer) {
        String text = answer == null ? "" : answer.strip();
        if (text.length() <= 120) {
            return text;
        }
        return text.substring(0, 119) + "…";
    }
}
