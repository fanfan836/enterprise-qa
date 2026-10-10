package com.enterpriseqa.qa.feedback;

import com.enterpriseqa.common.ApiException;
import com.enterpriseqa.knowledge.KnowledgeBaseAccessService;
import com.enterpriseqa.qa.feedback.dto.CreateFeedbackRequest;
import com.enterpriseqa.qa.feedback.dto.FeedbackDetailResponse;
import com.enterpriseqa.qa.feedback.dto.FeedbackSummaryResponse;
import com.enterpriseqa.qa.feedback.dto.UpdateFeedbackRequest;
import com.enterpriseqa.qa.history.QaHistoryRepository;
import com.enterpriseqa.qa.history.QaHistoryService;
import com.enterpriseqa.qa.history.dto.QaMessageDetail;
import com.enterpriseqa.qa.history.dto.QaMessageEvidencesResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class QaFeedbackService {

    private final QaFeedbackRepository qaFeedbackRepository;
    private final QaHistoryService qaHistoryService;
    private final KnowledgeBaseAccessService knowledgeBaseAccessService;

    public QaFeedbackService(
            QaFeedbackRepository qaFeedbackRepository,
            QaHistoryService qaHistoryService,
            KnowledgeBaseAccessService knowledgeBaseAccessService
    ) {
        this.qaFeedbackRepository = qaFeedbackRepository;
        this.qaHistoryService = qaHistoryService;
        this.knowledgeBaseAccessService = knowledgeBaseAccessService;
    }

    public FeedbackSummaryResponse create(CreateFeedbackRequest request) {
        String username = knowledgeBaseAccessService.currentUsername();
        QaHistoryRepository.QaMessageRow message = qaHistoryService.requireOwnedMessage(
                request.sessionId(),
                request.messageId()
        );

        String description = request.description() == null ? "" : request.description().strip();
        String id = UUID.randomUUID().toString();
        try {
            qaFeedbackRepository.insert(new QaFeedbackRepository.QaFeedbackRow(
                    id,
                    username,
                    request.sessionId(),
                    message.id(),
                    request.category(),
                    description,
                    FeedbackStatus.PENDING,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null
            ));
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.CONFLICT, "该问答已提交过反馈");
        }

        return FeedbackSummaryResponse.from(
                qaFeedbackRepository.findById(id).orElseThrow()
        );
    }

    public List<FeedbackSummaryResponse> listMine() {
        String username = knowledgeBaseAccessService.currentUsername();
        return qaFeedbackRepository.listByUsername(username).stream()
                .map(FeedbackSummaryResponse::from)
                .toList();
    }

    public FeedbackDetailResponse getMine(String feedbackId) {
        String username = knowledgeBaseAccessService.currentUsername();
        QaFeedbackRepository.QaFeedbackRow row = qaFeedbackRepository.findByIdAndUsername(feedbackId, username)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "反馈不存在或无权访问"));
        return toDetail(row, false);
    }

    public List<FeedbackSummaryResponse> listAllForAdmin() {
        knowledgeBaseAccessService.requireAdmin();
        return qaFeedbackRepository.listAll().stream()
                .map(FeedbackSummaryResponse::from)
                .toList();
    }

    public FeedbackDetailResponse getForAdmin(String feedbackId) {
        knowledgeBaseAccessService.requireAdmin();
        QaFeedbackRepository.QaFeedbackRow row = qaFeedbackRepository.findById(feedbackId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "反馈不存在"));
        return toDetail(row, true);
    }

    public FeedbackDetailResponse updateForAdmin(String feedbackId, UpdateFeedbackRequest request) {
        knowledgeBaseAccessService.requireAdmin();
        QaFeedbackRepository.QaFeedbackRow row = qaFeedbackRepository.findById(feedbackId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "反馈不存在"));

        if (request.status() == FeedbackStatus.RESOLVED) {
            String note = request.resolutionNote() == null ? "" : request.resolutionNote().strip();
            if (note.isEmpty()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "标记已解决时必须填写处理说明");
            }
        }

        String admin = knowledgeBaseAccessService.currentUsername();
        Instant now = Instant.now();
        Instant repliedAt = row.repliedAt();
        Instant resolvedAt = row.resolvedAt();
        String adminReply = request.adminReply() == null ? row.adminReply() : request.adminReply().strip();
        String resolutionNote = request.resolutionNote() == null ? row.resolutionNote() : request.resolutionNote().strip();

        if (adminReply != null && !adminReply.isBlank() && repliedAt == null) {
            repliedAt = now;
        }
        if (request.status() == FeedbackStatus.RESOLVED && resolvedAt == null) {
            resolvedAt = now;
        }

        qaFeedbackRepository.updateAdminAction(
                feedbackId,
                request.status(),
                adminReply,
                resolutionNote,
                admin,
                repliedAt,
                resolvedAt
        );

        return getForAdmin(feedbackId);
    }

    private FeedbackDetailResponse toDetail(QaFeedbackRepository.QaFeedbackRow row, boolean adminView) {
        QaMessageDetail message;
        QaMessageEvidencesResponse evidences;
        if (adminView) {
            message = qaHistoryService.getMessageSnapshotForFeedback(row.sessionId(), row.messageId());
            evidences = qaHistoryService.getEvidencesSnapshotForFeedback(row.sessionId(), row.messageId());
        } else {
            message = qaHistoryService.getMyMessage(row.sessionId(), row.messageId());
            evidences = qaHistoryService.getMyMessageEvidences(row.sessionId(), row.messageId());
        }
        return new FeedbackDetailResponse(
                row.id(),
                row.username(),
                row.sessionId(),
                row.messageId(),
                row.category(),
                row.description(),
                row.status(),
                row.adminReply(),
                row.resolutionNote(),
                row.handledBy(),
                row.createdAt(),
                row.updatedAt(),
                row.repliedAt(),
                row.resolvedAt(),
                message,
                evidences
        );
    }
}
