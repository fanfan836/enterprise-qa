package com.enterpriseqa.qa.history;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.enterpriseqa.qa.dto.AskResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public class QaHistoryRepository {

    private static final TypeReference<List<AskResponse.Evidence>> EVIDENCE_LIST_TYPE =
            new TypeReference<>() {
            };

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public QaHistoryRepository(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    public void insertSession(String id, String username, String documentId, String title) {
        jdbcTemplate.update(
                """
                        INSERT INTO qa_sessions (id, username, document_id, title)
                        VALUES (?, ?, ?, ?)
                        """,
                id,
                username,
                documentId,
                title
        );
    }

    public void touchSession(String sessionId) {
        jdbcTemplate.update(
                "UPDATE qa_sessions SET updated_at = NOW() WHERE id = ?",
                sessionId
        );
    }

    public Optional<QaSessionRow> findSessionForUser(String sessionId, String username) {
        List<QaSessionRow> rows = jdbcTemplate.query(
                """
                        SELECT id, username, document_id, title, created_at, updated_at
                        FROM qa_sessions
                        WHERE id = ? AND username = ?
                        """,
                SESSION_ROW_MAPPER,
                sessionId,
                username
        );
        return rows.stream().findFirst();
    }

    public List<QaSessionRow> listSessionsForUser(String username, int limit) {
        return jdbcTemplate.query(
                """
                        SELECT id, username, document_id, title, created_at, updated_at
                        FROM qa_sessions
                        WHERE username = ?
                        ORDER BY updated_at DESC
                        LIMIT ?
                        """,
                SESSION_ROW_MAPPER,
                username,
                limit
        );
    }

    public int countMessages(String sessionId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM qa_messages WHERE session_id = ?",
                Integer.class,
                sessionId
        );
        return count == null ? 0 : count;
    }

    public void insertMessage(String messageId, String sessionId, AskResponse response) {
        try {
            String candidatesJson = objectMapper.writeValueAsString(response.candidates());
            String evidencesJson = objectMapper.writeValueAsString(response.evidences());
            String sourcesJson = response.sourceDocumentIds() == null ? null
                    : objectMapper.writeValueAsString(response.sourceDocumentIds());
            jdbcTemplate.update(
                    """
                            INSERT INTO qa_messages (
                                id, session_id, question, answer, grounded, status, document_id,
                                chat_model, embedding_model, index_start_page, index_end_page,
                                candidate_count, cited_count, retrieval_ms, generation_ms, total_ms,
                                candidates_json, evidences_json, source_document_ids_json, generation_trace_id
                            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, ?::jsonb, ?)
                            """,
                    messageId,
                    sessionId,
                    response.question(),
                    response.answer(),
                    response.grounded(),
                    response.status(),
                    response.documentId(),
                    response.chatModel(),
                    response.embeddingModel(),
                    response.indexStartPage(),
                    response.indexEndPage(),
                    response.candidateCount(),
                    response.citedCount(),
                    response.retrievalMs(),
                    response.generationMs(),
                    response.totalMs(),
                    candidatesJson,
                    evidencesJson,
                    sourcesJson,
                    response.generationTraceId()
            );
        } catch (Exception ex) {
            throw new IllegalStateException("保存问答消息失败", ex);
        }
    }

    public List<QaMessageRow> listMessages(String sessionId) {
        return jdbcTemplate.query(
                """
                        SELECT id, session_id, question, answer, grounded, status, document_id,
                               chat_model, embedding_model, index_start_page, index_end_page,
                               candidate_count, cited_count, retrieval_ms, generation_ms, total_ms,
                               candidates_json, evidences_json, created_at, source_document_ids_json, generation_trace_id
                        FROM qa_messages
                        WHERE session_id = ?
                        ORDER BY created_at ASC
                        """,
                messageRowMapper(),
                sessionId
        );
    }

    public Optional<QaMessageRow> findMessage(String sessionId, String messageId) {
        List<QaMessageRow> rows = jdbcTemplate.query(
                """
                        SELECT id, session_id, question, answer, grounded, status, document_id,
                               chat_model, embedding_model, index_start_page, index_end_page,
                               candidate_count, cited_count, retrieval_ms, generation_ms, total_ms,
                               candidates_json, evidences_json, created_at, source_document_ids_json, generation_trace_id
                        FROM qa_messages
                        WHERE session_id = ? AND id = ?
                        """,
                messageRowMapper(),
                sessionId,
                messageId
        );
        return rows.stream().findFirst();
    }

    private static final RowMapper<QaSessionRow> SESSION_ROW_MAPPER = (rs, rowNum) -> new QaSessionRow(
            rs.getString("id"),
            rs.getString("username"),
            rs.getString("document_id"),
            rs.getString("title"),
            rs.getTimestamp("created_at").toInstant(),
            rs.getTimestamp("updated_at").toInstant()
    );

    private RowMapper<QaMessageRow> messageRowMapper() {
        return (rs, rowNum) -> {
            try {
                List<AskResponse.Evidence> candidates = objectMapper.readValue(
                        rs.getString("candidates_json"),
                        EVIDENCE_LIST_TYPE
                );
                List<AskResponse.Evidence> evidences = objectMapper.readValue(
                        rs.getString("evidences_json"),
                        EVIDENCE_LIST_TYPE
                );
                return new QaMessageRow(
                        rs.getString("id"),
                        rs.getString("session_id"),
                        rs.getString("question"),
                        rs.getString("answer"),
                        rs.getBoolean("grounded"),
                        rs.getString("status"),
                        rs.getString("document_id"),
                        rs.getString("chat_model"),
                        rs.getString("embedding_model"),
                        (Integer) rs.getObject("index_start_page"),
                        (Integer) rs.getObject("index_end_page"),
                        rs.getInt("candidate_count"),
                        rs.getInt("cited_count"),
                        rs.getLong("retrieval_ms"),
                        rs.getLong("generation_ms"),
                        rs.getLong("total_ms"),
                        candidates,
                        evidences,
                        rs.getTimestamp("created_at").toInstant(),
                        readSources(rs.getString("source_document_ids_json")),
                        rs.getString("generation_trace_id")
                );
            } catch (Exception ex) {
                throw new IllegalStateException("读取问答消息失败", ex);
            }
        };
    }

    private List<String> readSources(String json) throws java.io.IOException {
        return json == null ? null : objectMapper.readValue(json, new TypeReference<List<String>>() {});
    }

    public record QaSessionRow(
            String id,
            String username,
            String documentId,
            String title,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record QaMessageRow(
            String id,
            String sessionId,
            String question,
            String answer,
            boolean grounded,
            String status,
            String documentId,
            String chatModel,
            String embeddingModel,
            Integer indexStartPage,
            Integer indexEndPage,
            int candidateCount,
            int citedCount,
            long retrievalMs,
            long generationMs,
            long totalMs,
            List<AskResponse.Evidence> candidates,
            List<AskResponse.Evidence> evidences,
            Instant createdAt,
            List<String> sourceDocumentIds,
            String generationTraceId
    ) {
        public QaMessageRow(String id, String sessionId, String question, String answer, boolean grounded,
                String status, String documentId, String chatModel, String embeddingModel,
                Integer indexStartPage, Integer indexEndPage, int candidateCount, int citedCount,
                long retrievalMs, long generationMs, long totalMs, List<AskResponse.Evidence> candidates,
                List<AskResponse.Evidence> evidences, Instant createdAt, List<String> sourceDocumentIds) {
            this(id, sessionId, question, answer, grounded, status, documentId, chatModel, embeddingModel,
                    indexStartPage, indexEndPage, candidateCount, citedCount, retrievalMs, generationMs,
                    totalMs, candidates, evidences, createdAt, sourceDocumentIds, null);
        }
    }
}
