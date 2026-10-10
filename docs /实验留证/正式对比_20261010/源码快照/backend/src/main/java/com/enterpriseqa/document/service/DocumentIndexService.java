package com.enterpriseqa.document.service;

import com.enterpriseqa.common.ApiException;
import com.enterpriseqa.document.dto.ChunkSummaryResponse;
import com.enterpriseqa.document.dto.DocumentIndexResponse;
import com.enterpriseqa.document.dto.VectorSearchRequest;
import com.enterpriseqa.document.dto.VectorSearchResponse;
import com.enterpriseqa.document.model.DocumentIndexStatus;
import com.enterpriseqa.document.model.DocumentParseStatus;
import com.enterpriseqa.document.model.DocumentRecord;
import com.enterpriseqa.document.model.TextChunk;
import com.enterpriseqa.document.repository.ChunkRepository;
import com.enterpriseqa.document.repository.DocumentRepository;
import com.enterpriseqa.embedding.OllamaEmbeddingService;
import com.enterpriseqa.knowledge.KnowledgeBaseAccessService;
import com.enterpriseqa.retrieval.ChunkRetrievalService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

@Service
public class DocumentIndexService {

    private final DocumentRepository documentRepository;
    private final ChunkRepository chunkRepository;
    private final TextChunkerService textChunkerService;
    private final OllamaEmbeddingService ollamaEmbeddingService;
    private final KnowledgeBaseAccessService knowledgeBaseAccessService;
    private final DocumentPublishService documentPublishService;
    private final ChunkRetrievalService chunkRetrievalService;

    public DocumentIndexService(
            DocumentRepository documentRepository,
            ChunkRepository chunkRepository,
            TextChunkerService textChunkerService,
            OllamaEmbeddingService ollamaEmbeddingService,
            KnowledgeBaseAccessService knowledgeBaseAccessService,
            DocumentPublishService documentPublishService,
            ChunkRetrievalService chunkRetrievalService
    ) {
        this.documentRepository = documentRepository;
        this.chunkRepository = chunkRepository;
        this.textChunkerService = textChunkerService;
        this.ollamaEmbeddingService = ollamaEmbeddingService;
        this.knowledgeBaseAccessService = knowledgeBaseAccessService;
        this.documentPublishService = documentPublishService;
        this.chunkRetrievalService = chunkRetrievalService;
    }

    public DocumentIndexResponse indexDocument(String documentId) {
        return indexDocument(documentId, null);
    }

    public DocumentIndexResponse indexDocument(String documentId, String requestedMode) {
        DocumentRecord record = documentRepository.findById(documentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "文档不存在"));

        if (record.getParseStatus() != DocumentParseStatus.PARSED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "仅解析成功的文档可执行向量入库");
        }
        if (record.getIndexStartPage() == null || record.getIndexEndPage() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "请先设置入库页码范围");
        }

        String mode = requestedMode == null ? record.getChunkingMode() : requestedMode;
        if (mode == null) mode = "fixed";
        if (!mode.equals("fixed") && !mode.equals("policy") && !mode.equals("policy_table")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "分块方式仅支持 fixed、policy 或 policy_table");
        }
        String versionKey = buildVersionKey(record, mode);
        if (record.getIndexStatus() == DocumentIndexStatus.INDEXED
                && versionKey.equals(record.getIndexVersionKey())
                && chunkRepository.countActiveByDocumentId(documentId) > 0) {
            return DocumentIndexResponse.from(record, true);
        }

        record.setIndexStatus(DocumentIndexStatus.INDEXING);
        record.setIndexMessage("正在分块并调用嵌入模型…");
        documentRepository.save(record);

        try {
            List<TextChunkerService.ChunkDraft> drafts = textChunkerService.chunkDocument(record, mode);
            if (drafts.isEmpty()) {
                record.setIndexStatus(DocumentIndexStatus.INDEX_FAILED);
                record.setIndexMessage("选定页码范围内没有可入库文字，请调整页码范围或检查 PDF 是否为文字型。");
                record.setChunkCount(0);
                documentRepository.save(record);
                throw new ApiException(HttpStatus.BAD_REQUEST, record.getIndexMessage());
            }

            List<String> texts = drafts.stream().map(TextChunkerService.ChunkDraft::text).toList();
            List<float[]> embeddings = ollamaEmbeddingService.embedAll(texts);

            List<TextChunk> chunks = new ArrayList<>(drafts.size());
            for (int i = 0; i < drafts.size(); i++) {
                TextChunkerService.ChunkDraft draft = drafts.get(i);
                float[] vector = embeddings.get(i);
                List<Float> embedding = new ArrayList<>(vector.length);
                for (float value : vector) {
                    embedding.add(value);
                }
                chunks.add(new TextChunk(
                        buildChunkId(documentId, versionKey, draft.chunkIndex()),
                        documentId,
                        record.getOriginalFilename(),
                        versionKey,
                        draft.chunkIndex(),
                        draft.pageNumber(),
                        draft.title(),
                        draft.text(),
                        draft.contentHash(),
                        embedding,
                        false
                ));
            }

            // 先写入 pending，全部成功后再激活；失败保留旧有效索引
            chunkRepository.insertPending(documentId, versionKey, chunks);
            chunkRepository.activateVersion(documentId, versionKey);

            record.setIndexStatus(DocumentIndexStatus.INDEXED);
            record.setIndexMessage("向量入库完成，共 " + chunks.size() + " 个分块");
            record.setIndexVersionKey(versionKey);
            record.setChunkingMode(mode);
            record.setChunkCount(chunks.size());
            record.setEmbeddingModel(ollamaEmbeddingService.embeddingModel());
            record.setEmbeddingDimensions(embeddings.get(0).length);
            record.setIndexedAt(Instant.now());
            documentRepository.save(record);

            return DocumentIndexResponse.from(record, false);
        } catch (ApiException ex) {
            chunkRepository.deletePendingVersion(documentId, versionKey);
            if (record.getIndexStatus() == DocumentIndexStatus.INDEXING) {
                // 若此前已有有效索引，回退标注为需重试失败，但不删除旧向量
                boolean hasOld = chunkRepository.countActiveByDocumentId(documentId) > 0;
                record.setIndexStatus(hasOld ? DocumentIndexStatus.INDEXED : DocumentIndexStatus.INDEX_FAILED);
                record.setIndexMessage(hasOld
                        ? ("重新索引失败，已保留旧有效索引：" + ex.getMessage())
                        : ex.getMessage());
                if (!hasOld) {
                    record.setChunkCount(0);
                }
                documentRepository.save(record);
            }
            throw ex;
        } catch (RuntimeException ex) {
            chunkRepository.deletePendingVersion(documentId, versionKey);
            boolean hasOld = chunkRepository.countActiveByDocumentId(documentId) > 0;
            record.setIndexStatus(hasOld ? DocumentIndexStatus.INDEXED : DocumentIndexStatus.INDEX_FAILED);
            record.setIndexMessage(hasOld
                    ? ("重新索引失败，已保留旧有效索引：" + ex.getMessage())
                    : ("向量入库失败：" + ex.getMessage()));
            documentRepository.save(record);
            throw new ApiException(HttpStatus.BAD_GATEWAY, record.getIndexMessage());
        }
    }

    public List<ChunkSummaryResponse> listChunks(String documentId) {
        documentRepository.findById(documentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "文档不存在"));
        return chunkRepository.findActiveByDocumentId(documentId).stream()
                .map(ChunkSummaryResponse::from)
                .toList();
    }

    public VectorSearchResponse search(VectorSearchRequest request) {
        String query = request.query() == null ? "" : request.query().strip();
        if (query.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "检索问题不能为空");
        }
        int topK = request.topK() == null ? 5 : Math.max(1, Math.min(request.topK(), 20));

        var allowedDocIds = knowledgeBaseAccessService.accessibleDocumentIds();
        var retrieval = chunkRetrievalService.retrieveAcrossDocuments(query, topK, allowedDocIds);
        List<ChunkRepository.VectorSearchHit> hits = retrieval.hits().stream()
                .filter(hit -> documentRepository.findById(hit.documentId())
                        .map(documentPublishService::isQueryable)
                        .orElse(false))
                .toList();
        float[] queryVector = ollamaEmbeddingService.embedAll(List.of(query)).get(0);
        return new VectorSearchResponse(
                query,
                ollamaEmbeddingService.embeddingModel(),
                queryVector.length,
                hits.stream()
                        .map(hit -> new VectorSearchResponse.Hit(
                                hit.chunkId(),
                                hit.documentId(),
                                hit.originalFilename(),
                                hit.chunkIndex(),
                                hit.pageNumber(),
                                hit.title(),
                                hit.text(),
                                hit.distance()
                        ))
                        .toList()
        );
    }

    public void resetIndexStateIfRangeChanged(DocumentRecord record, int newStart, int newEnd) {
        Integer oldStart = record.getIndexStartPage();
        Integer oldEnd = record.getIndexEndPage();
        if (oldStart != null && oldEnd != null && oldStart == newStart && oldEnd == newEnd) {
            return;
        }
        record.setIndexStatus(DocumentIndexStatus.NOT_INDEXED);
        record.setIndexMessage("页码范围已变更，请重新建立索引");
        record.setIndexVersionKey(null);
        record.setChunkCount(0);
        record.setEmbeddingModel(null);
        record.setEmbeddingDimensions(null);
        record.setIndexedAt(null);
        documentPublishService.markDraftAfterContentChange(record);
        chunkRepository.deleteByDocumentId(record.getId());
    }

    private String buildVersionKey(DocumentRecord record, String mode) {
        String raw = record.getFileHash()
                + "|" + record.getIndexStartPage()
                + "|" + record.getIndexEndPage()
                + "|" + textChunkerService.chunkSize()
                + "|" + textChunkerService.chunkOverlap()
                + "|" + ollamaEmbeddingService.embeddingModel();
        // Preserve legacy fixed-mode keys, while making policy indexes independently versioned.
        if ("policy".equals(mode)) raw += "|policy-v1";
        if ("policy_table".equals(mode)) raw += "|policy-v1|reviewed-table-v1|"
                + ReviewedTableEvidence.versionFingerprint();
        return sha256Hex(raw);
    }

    private String buildChunkId(String documentId, String versionKey, int chunkIndex) {
        return sha256Hex(documentId + "|" + versionKey + "|" + chunkIndex).substring(0, 32);
    }

    private String sha256Hex(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 不可用", ex);
        }
    }
}
