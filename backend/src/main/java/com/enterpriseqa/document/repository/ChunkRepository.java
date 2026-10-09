package com.enterpriseqa.document.repository;

import com.enterpriseqa.document.model.TextChunk;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * 文本分块与向量存储接口。
 * 生产实现为 PostgreSQL + pgvector；单元测试可使用内存/JSON 实现。
 */
public interface ChunkRepository {

    /**
     * 写入一批待激活片段（active=false）。旧有效片段保持不变。
     */
    void insertPending(String documentId, String versionKey, List<TextChunk> chunks);

    /**
     * 新版本全部写入成功后切换：激活新版本，并使旧版本失效。
     */
    void activateVersion(String documentId, String versionKey);

    /**
     * 新版本写入失败时删除该 pending 版本，保留旧有效索引。
     */
    void deletePendingVersion(String documentId, String versionKey);

    List<TextChunk> findActiveByDocumentId(String documentId);

    /** 全部有效片段（跨文档 BM25 / 诊断检索用） */
    List<TextChunk> findAllActive();

    /** 仅读取允许文档的有效片段；空范围不读取任何文档。 */
    default List<TextChunk> findActiveByDocumentIds(Set<String> documentIds) {
        if (documentIds == null || documentIds.isEmpty()) {
            return List.of();
        }
        return documentIds.stream()
                .filter(id -> id != null && !id.isBlank())
                .sorted()
                .flatMap(id -> findActiveByDocumentId(id).stream())
                .toList();
    }

    Optional<String> findActiveVersionKey(String documentId);

    int countActiveByDocumentId(String documentId);

    /**
     * 页码范围变更等场景：删除该文档全部片段（含 pending）。
     */
    void deleteByDocumentId(String documentId);

    List<VectorSearchHit> searchSimilar(float[] queryEmbedding, int topK);

    /**
     * 仅在指定文档的当前有效索引中检索。
     */
    List<VectorSearchHit> searchSimilarInDocument(String documentId, float[] queryEmbedding, int topK);

    /**
     * 在完整允许文档范围内排序，再取 topK；不得先全库截断再过滤。
     * 默认实现对各允许文档分别召回并合并，数据库实现应将范围下推到查询。
     */
    default List<VectorSearchHit> searchSimilarInDocuments(
            Set<String> documentIds, float[] queryEmbedding, int topK
    ) {
        if (documentIds == null || documentIds.isEmpty() || topK <= 0) {
            return List.of();
        }
        return documentIds.stream()
                .filter(id -> id != null && !id.isBlank())
                .flatMap(id -> searchSimilarInDocument(id, queryEmbedding, topK).stream())
                .sorted(Comparator.comparingDouble(VectorSearchHit::distance)
                        .thenComparing(VectorSearchHit::chunkId))
                .limit(topK)
                .toList();
    }

    record VectorSearchHit(
            String chunkId,
            String documentId,
            String originalFilename,
            int chunkIndex,
            int pageNumber,
            String title,
            String text,
            double distance
    ) {
    }
}
