package com.enterpriseqa.document.service;

import com.enterpriseqa.common.ApiException;
import com.enterpriseqa.document.dto.DocumentDetailResponse;
import com.enterpriseqa.document.model.DocumentIndexStatus;
import com.enterpriseqa.document.model.DocumentPublishStatus;
import com.enterpriseqa.document.model.DocumentRecord;
import com.enterpriseqa.document.repository.ChunkRepository;
import com.enterpriseqa.document.repository.DocumentRepository;
import com.enterpriseqa.knowledge.KnowledgeBaseAccessService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class DocumentPublishService {

    private final DocumentRepository documentRepository;
    private final ChunkRepository chunkRepository;
    private final KnowledgeBaseAccessService knowledgeBaseAccessService;

    public DocumentPublishService(
            DocumentRepository documentRepository,
            ChunkRepository chunkRepository,
            KnowledgeBaseAccessService knowledgeBaseAccessService
    ) {
        this.documentRepository = documentRepository;
        this.chunkRepository = chunkRepository;
        this.knowledgeBaseAccessService = knowledgeBaseAccessService;
    }

    public DocumentDetailResponse publish(String documentId) {
        knowledgeBaseAccessService.requireAdmin();
        DocumentRecord record = documentRepository.findById(documentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "文档不存在"));

        if (record.getIndexStatus() != DocumentIndexStatus.INDEXED
                || chunkRepository.countActiveByDocumentId(documentId) == 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "仅索引成功的文档可确认发布");
        }

        record.setPublishStatus(DocumentPublishStatus.PUBLISHED);
        record.setPublishedAt(Instant.now());
        record.setPublishedBy(knowledgeBaseAccessService.currentUsername());
        record.setUnpublishedAt(null);
        documentRepository.save(record);
        return DocumentDetailResponse.from(record);
    }

    public DocumentDetailResponse unpublish(String documentId) {
        knowledgeBaseAccessService.requireAdmin();
        DocumentRecord record = documentRepository.findById(documentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "文档不存在"));

        if (record.getPublishStatus() != DocumentPublishStatus.PUBLISHED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "仅已发布文档可下架");
        }

        record.setPublishStatus(DocumentPublishStatus.UNPUBLISHED);
        record.setUnpublishedAt(Instant.now());
        documentRepository.save(record);
        return DocumentDetailResponse.from(record);
    }

    public boolean isQueryable(DocumentRecord record) {
        return record != null
                && record.getPublishStatus() == DocumentPublishStatus.PUBLISHED
                && record.getIndexStatus() == DocumentIndexStatus.INDEXED
                && chunkRepository.countActiveByDocumentId(record.getId()) > 0;
    }

    public DocumentRecord requireQueryableDocument(String documentId) {
        DocumentRecord record = knowledgeBaseAccessService.requireAccessibleDocument(documentId);
        if (!isQueryable(record)) {
            String status = record.getPublishStatus() == null
                    ? DocumentPublishStatus.DRAFT.name()
                    : record.getPublishStatus().name();
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "该文档当前不可问答（发布状态：" + status + "，需已发布且索引有效）");
        }
        return record;
    }

    public void markDraftAfterContentChange(DocumentRecord record) {
        if (record.getPublishStatus() == DocumentPublishStatus.PUBLISHED
                || record.getPublishStatus() == DocumentPublishStatus.UNPUBLISHED) {
            record.setPublishStatus(DocumentPublishStatus.DRAFT);
            record.setPublishedAt(null);
            record.setPublishedBy(null);
            record.setUnpublishedAt(null);
        } else if (record.getPublishStatus() == null) {
            record.setPublishStatus(DocumentPublishStatus.DRAFT);
        }
    }
}
