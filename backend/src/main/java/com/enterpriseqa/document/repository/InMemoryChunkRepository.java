package com.enterpriseqa.document.repository;

import com.enterpriseqa.document.model.TextChunk;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 单元测试用内存实现，不注册为 Spring Bean。
 */
public class InMemoryChunkRepository implements ChunkRepository {

    private final Map<String, TextChunk> store = new ConcurrentHashMap<>();

    @Override
    public void insertPending(String documentId, String versionKey, List<TextChunk> chunks) {
        deletePendingVersion(documentId, versionKey);
        for (TextChunk chunk : chunks) {
            store.put(chunk.id(), new TextChunk(
                    chunk.id(),
                    chunk.documentId(),
                    chunk.originalFilename(),
                    chunk.versionKey(),
                    chunk.chunkIndex(),
                    chunk.pageNumber(),
                    chunk.title(),
                    chunk.text(),
                    chunk.contentHash(),
                    chunk.embedding(),
                    false
            ));
        }
    }

    @Override
    public void activateVersion(String documentId, String versionKey) {
        store.values().stream()
                .filter(chunk -> chunk.documentId().equals(documentId) && chunk.active())
                .forEach(chunk -> store.put(chunk.id(), copy(chunk, false)));

        List<TextChunk> pending = store.values().stream()
                .filter(chunk -> chunk.documentId().equals(documentId) && versionKey.equals(chunk.versionKey()))
                .toList();
        if (pending.isEmpty()) {
            throw new IllegalStateException("激活索引失败：未找到待激活片段");
        }
        for (TextChunk chunk : pending) {
            store.put(chunk.id(), copy(chunk, true));
        }
        store.entrySet().removeIf(entry ->
                entry.getValue().documentId().equals(documentId) && !entry.getValue().active());
    }

    @Override
    public void deletePendingVersion(String documentId, String versionKey) {
        store.entrySet().removeIf(entry ->
                entry.getValue().documentId().equals(documentId)
                        && versionKey.equals(entry.getValue().versionKey())
                        && !entry.getValue().active());
    }

    @Override
    public List<TextChunk> findActiveByDocumentId(String documentId) {
        return store.values().stream()
                .filter(chunk -> chunk.documentId().equals(documentId) && chunk.active())
                .sorted(Comparator.comparingInt(TextChunk::chunkIndex))
                .collect(Collectors.toCollection(ArrayList::new));
    }

    @Override
    public List<TextChunk> findAllActive() {
        return store.values().stream()
                .filter(TextChunk::active)
                .sorted(Comparator.comparing(TextChunk::documentId).thenComparingInt(TextChunk::chunkIndex))
                .collect(Collectors.toCollection(ArrayList::new));
    }

    @Override
    public Optional<String> findActiveVersionKey(String documentId) {
        return findActiveByDocumentId(documentId).stream().findFirst().map(TextChunk::versionKey);
    }

    @Override
    public int countActiveByDocumentId(String documentId) {
        return findActiveByDocumentId(documentId).size();
    }

    @Override
    public void deleteByDocumentId(String documentId) {
        store.entrySet().removeIf(entry -> entry.getValue().documentId().equals(documentId));
    }

    @Override
    public List<VectorSearchHit> searchSimilar(float[] queryEmbedding, int topK) {
        return searchAll(null, queryEmbedding, topK);
    }

    @Override
    public List<VectorSearchHit> searchSimilarInDocument(String documentId, float[] queryEmbedding, int topK) {
        return searchAll(documentId, queryEmbedding, topK);
    }

    public List<VectorSearchHit> searchAll(String documentId, float[] queryEmbedding, int topK) {
        return store.values().stream()
                .filter(TextChunk::active)
                .filter(chunk -> documentId == null || documentId.equals(chunk.documentId()))
                .map(chunk -> new VectorSearchHit(
                        chunk.id(),
                        chunk.documentId(),
                        chunk.originalFilename(),
                        chunk.chunkIndex(),
                        chunk.pageNumber(),
                        chunk.title(),
                        chunk.text(),
                        distance(queryEmbedding, chunk.embedding())
                ))
                .sorted(Comparator.comparingDouble(VectorSearchHit::distance))
                .limit(topK)
                .toList();
    }

    private double distance(float[] query, List<Float> embedding) {
        double sum = 0;
        int n = Math.min(query.length, embedding.size());
        for (int i = 0; i < n; i++) {
            double diff = query[i] - embedding.get(i);
            sum += diff * diff;
        }
        return Math.sqrt(sum);
    }

    private TextChunk copy(TextChunk chunk, boolean active) {
        return new TextChunk(
                chunk.id(),
                chunk.documentId(),
                chunk.originalFilename(),
                chunk.versionKey(),
                chunk.chunkIndex(),
                chunk.pageNumber(),
                chunk.title(),
                chunk.text(),
                chunk.contentHash(),
                chunk.embedding(),
                active
        );
    }
}
