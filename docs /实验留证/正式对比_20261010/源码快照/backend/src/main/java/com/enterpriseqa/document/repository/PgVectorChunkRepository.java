package com.enterpriseqa.document.repository;

import com.enterpriseqa.config.OllamaProperties;
import com.enterpriseqa.document.model.TextChunk;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Array;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Repository
@Primary
public class PgVectorChunkRepository implements ChunkRepository {

    private final JdbcTemplate jdbcTemplate;
    private final int embeddingDimensions;

    public PgVectorChunkRepository(JdbcTemplate jdbcTemplate, OllamaProperties ollamaProperties) {
        this.jdbcTemplate = jdbcTemplate;
        this.embeddingDimensions = ollamaProperties.getEmbeddingDimensions();
    }

    @Override
    @Transactional
    public void insertPending(String documentId, String versionKey, List<TextChunk> chunks) {
        deletePendingVersion(documentId, versionKey);
        String sql = """
                INSERT INTO document_chunks (
                    id, document_id, original_filename, version_key, chunk_index,
                    page_number, title, content, content_hash, embedding, active
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?::vector, FALSE)
                """;
        jdbcTemplate.batchUpdate(sql, chunks, chunks.size(), (PreparedStatement ps, TextChunk chunk) -> {
            ps.setString(1, chunk.id());
            ps.setString(2, chunk.documentId());
            ps.setString(3, chunk.originalFilename());
            ps.setString(4, chunk.versionKey());
            ps.setInt(5, chunk.chunkIndex());
            ps.setInt(6, chunk.pageNumber());
            ps.setString(7, chunk.title());
            ps.setString(8, chunk.text());
            ps.setString(9, chunk.contentHash());
            ps.setString(10, toVectorLiteral(chunk.embedding()));
        });
    }

    @Override
    @Transactional
    public void activateVersion(String documentId, String versionKey) {
        jdbcTemplate.update(
                "UPDATE document_chunks SET active = FALSE WHERE document_id = ? AND active = TRUE",
                documentId
        );
        int activated = jdbcTemplate.update(
                "UPDATE document_chunks SET active = TRUE WHERE document_id = ? AND version_key = ?",
                documentId,
                versionKey
        );
        if (activated <= 0) {
            throw new IllegalStateException("激活索引失败：未找到待激活片段 version=" + versionKey);
        }
        jdbcTemplate.update(
                "DELETE FROM document_chunks WHERE document_id = ? AND active = FALSE",
                documentId
        );
    }

    @Override
    public void deletePendingVersion(String documentId, String versionKey) {
        jdbcTemplate.update(
                "DELETE FROM document_chunks WHERE document_id = ? AND version_key = ? AND active = FALSE",
                documentId,
                versionKey
        );
    }

    @Override
    public List<TextChunk> findActiveByDocumentId(String documentId) {
        return jdbcTemplate.query(
                """
                SELECT id, document_id, original_filename, version_key, chunk_index,
                       page_number, title, content, content_hash, embedding, active
                FROM document_chunks
                WHERE document_id = ? AND active = TRUE
                ORDER BY chunk_index
                """,
                (rs, rowNum) -> mapChunk(rs),
                documentId
        );
    }

    @Override
    public List<TextChunk> findAllActive() {
        return jdbcTemplate.query(
                """
                SELECT id, document_id, original_filename, version_key, chunk_index,
                       page_number, title, content, content_hash, embedding, active
                FROM document_chunks
                WHERE active = TRUE
                ORDER BY document_id, chunk_index
                """,
                (rs, rowNum) -> mapChunk(rs)
        );
    }

    @Override
    public List<TextChunk> findActiveByDocumentIds(Set<String> documentIds) {
        List<String> ids = scopedDocumentIds(documentIds);
        if (ids.isEmpty()) {
            return List.of();
        }
        return jdbcTemplate.query(
                """
                SELECT id, document_id, original_filename, version_key, chunk_index,
                       page_number, title, content, content_hash, embedding, active
                FROM document_chunks
                WHERE active = TRUE AND document_id IN (%s)
                ORDER BY document_id, chunk_index
                """.formatted(placeholders(ids.size())),
                (rs, rowNum) -> mapChunk(rs),
                ids.toArray()
        );
    }

    @Override
    public Optional<String> findActiveVersionKey(String documentId) {
        List<String> keys = jdbcTemplate.query(
                """
                SELECT version_key FROM document_chunks
                WHERE document_id = ? AND active = TRUE
                LIMIT 1
                """,
                (rs, rowNum) -> rs.getString(1),
                documentId
        );
        return keys.stream().findFirst();
    }

    @Override
    public int countActiveByDocumentId(String documentId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM document_chunks WHERE document_id = ? AND active = TRUE",
                Integer.class,
                documentId
        );
        return count == null ? 0 : count;
    }

    @Override
    public void deleteByDocumentId(String documentId) {
        jdbcTemplate.update("DELETE FROM document_chunks WHERE document_id = ?", documentId);
    }

    @Override
    public List<VectorSearchHit> searchSimilar(float[] queryEmbedding, int topK) {
        return searchInternal(null, queryEmbedding, topK);
    }

    @Override
    public List<VectorSearchHit> searchSimilarInDocument(String documentId, float[] queryEmbedding, int topK) {
        if (documentId == null || documentId.isBlank()) {
            return List.of();
        }
        return searchInternal(List.of(documentId), queryEmbedding, topK);
    }

    @Override
    public List<VectorSearchHit> searchSimilarInDocuments(
            Set<String> documentIds, float[] queryEmbedding, int topK
    ) {
        List<String> ids = scopedDocumentIds(documentIds);
        if (ids.isEmpty()) {
            return List.of();
        }
        return searchInternal(ids, queryEmbedding, topK);
    }

    private List<VectorSearchHit> searchInternal(List<String> documentIds, float[] queryEmbedding, int topK) {
        if (topK <= 0) {
            return List.of();
        }
        if (queryEmbedding.length != embeddingDimensions) {
            throw new IllegalArgumentException(
                    "查询向量维数 " + queryEmbedding.length + " 与配置 " + embeddingDimensions + " 不一致"
            );
        }
        String vector = toVectorLiteral(toFloatList(queryEmbedding));
        List<Object> parameters = new ArrayList<>();
        parameters.add(vector);
        String scope = "";
        if (documentIds != null) {
            scope = " AND document_id IN (" + placeholders(documentIds.size()) + ")";
            parameters.addAll(documentIds);
        }
        parameters.add(vector);
        parameters.add(topK);
        return jdbcTemplate.query(
                """
                SELECT id, document_id, original_filename, chunk_index, page_number, title, content,
                       (embedding <=> ?::vector) AS distance
                FROM document_chunks
                WHERE active = TRUE%s
                ORDER BY embedding <=> ?::vector, id
                LIMIT ?
                """.formatted(scope),
                this::mapHit,
                parameters.toArray()
        );
    }

    private List<String> scopedDocumentIds(Set<String> documentIds) {
        return documentIds == null ? List.of() : documentIds.stream()
                .filter(id -> id != null && !id.isBlank())
                .sorted()
                .toList();
    }

    private String placeholders(int count) {
        return String.join(", ", java.util.Collections.nCopies(count, "?"));
    }

    private VectorSearchHit mapHit(ResultSet rs, int rowNum) throws SQLException {
        return new VectorSearchHit(
                rs.getString("id"),
                rs.getString("document_id"),
                rs.getString("original_filename"),
                rs.getInt("chunk_index"),
                rs.getInt("page_number"),
                rs.getString("title"),
                rs.getString("content"),
                rs.getDouble("distance")
        );
    }

    private TextChunk mapChunk(ResultSet rs) throws SQLException {
        return new TextChunk(
                rs.getString("id"),
                rs.getString("document_id"),
                rs.getString("original_filename"),
                rs.getString("version_key"),
                rs.getInt("chunk_index"),
                rs.getInt("page_number"),
                rs.getString("title"),
                rs.getString("content"),
                rs.getString("content_hash"),
                parseEmbedding(rs.getObject("embedding")),
                rs.getBoolean("active")
        );
    }

    private List<Float> parseEmbedding(Object raw) throws SQLException {
        if (raw == null) {
            return List.of();
        }
        if (raw instanceof Array array) {
            Object[] values = (Object[]) array.getArray();
            List<Float> result = new ArrayList<>(values.length);
            for (Object value : values) {
                result.add(((Number) value).floatValue());
            }
            return result;
        }
        String text = raw.toString().trim();
        if (text.startsWith("[") && text.endsWith("]")) {
            text = text.substring(1, text.length() - 1);
        }
        if (text.isBlank()) {
            return List.of();
        }
        return Arrays.stream(text.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(Float::valueOf)
                .collect(Collectors.toCollection(ArrayList::new));
    }

    private List<Float> toFloatList(float[] values) {
        List<Float> list = new ArrayList<>(values.length);
        for (float value : values) {
            list.add(value);
        }
        return list;
    }

    private String toVectorLiteral(List<Float> embedding) {
        if (embedding == null || embedding.isEmpty()) {
            throw new IllegalArgumentException("嵌入向量不能为空");
        }
        if (embedding.size() != embeddingDimensions) {
            throw new IllegalArgumentException(
                    "嵌入向量维数 " + embedding.size() + " 与配置 " + embeddingDimensions + " 不一致"
            );
        }
        return embedding.stream()
                .map(value -> Float.toString(value))
                .collect(Collectors.joining(",", "[", "]"));
    }
}
