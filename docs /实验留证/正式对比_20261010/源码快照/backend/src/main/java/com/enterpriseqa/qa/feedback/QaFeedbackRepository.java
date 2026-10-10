package com.enterpriseqa.qa.feedback;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public class QaFeedbackRepository {

    private static final RowMapper<QaFeedbackRow> ROW_MAPPER = (rs, rowNum) -> new QaFeedbackRow(
            rs.getString("id"),
            rs.getString("username"),
            rs.getString("session_id"),
            rs.getString("message_id"),
            FeedbackCategory.valueOf(rs.getString("category")),
            rs.getString("description"),
            FeedbackStatus.valueOf(rs.getString("status")),
            rs.getString("admin_reply"),
            rs.getString("resolution_note"),
            rs.getString("handled_by"),
            rs.getTimestamp("created_at").toInstant(),
            rs.getTimestamp("updated_at").toInstant(),
            toInstant(rs.getTimestamp("replied_at")),
            toInstant(rs.getTimestamp("resolved_at"))
    );

    private final JdbcTemplate jdbcTemplate;

    public QaFeedbackRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void insert(QaFeedbackRow row) {
        jdbcTemplate.update(
                """
                        INSERT INTO qa_feedbacks (
                            id, username, session_id, message_id, category, description, status
                        ) VALUES (?, ?, ?, ?, ?, ?, ?)
                        """,
                row.id(),
                row.username(),
                row.sessionId(),
                row.messageId(),
                row.category().name(),
                row.description(),
                row.status().name()
        );
    }

    public Optional<QaFeedbackRow> findById(String id) {
        return queryOne("SELECT * FROM qa_feedbacks WHERE id = ?", id);
    }

    public Optional<QaFeedbackRow> findByIdAndUsername(String id, String username) {
        return queryOne("SELECT * FROM qa_feedbacks WHERE id = ? AND username = ?", id, username);
    }

    public List<QaFeedbackRow> listByUsername(String username) {
        return jdbcTemplate.query(
                "SELECT * FROM qa_feedbacks WHERE username = ? ORDER BY created_at DESC",
                ROW_MAPPER,
                username
        );
    }

    public List<QaFeedbackRow> listAll() {
        return jdbcTemplate.query(
                "SELECT * FROM qa_feedbacks ORDER BY updated_at DESC",
                ROW_MAPPER
        );
    }

    public void updateAdminAction(
            String id,
            FeedbackStatus status,
            String adminReply,
            String resolutionNote,
            String handledBy,
            Instant repliedAt,
            Instant resolvedAt
    ) {
        jdbcTemplate.update(
                """
                        UPDATE qa_feedbacks
                        SET status = ?, admin_reply = ?, resolution_note = ?, handled_by = ?,
                            replied_at = ?, resolved_at = ?, updated_at = NOW()
                        WHERE id = ?
                        """,
                status.name(),
                adminReply,
                resolutionNote,
                handledBy,
                repliedAt == null ? null : Timestamp.from(repliedAt),
                resolvedAt == null ? null : Timestamp.from(resolvedAt),
                id
        );
    }

    private Optional<QaFeedbackRow> queryOne(String sql, Object... args) {
        List<QaFeedbackRow> rows = jdbcTemplate.query(sql, ROW_MAPPER, args);
        return rows.stream().findFirst();
    }

    private static Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    public record QaFeedbackRow(
            String id,
            String username,
            String sessionId,
            String messageId,
            FeedbackCategory category,
            String description,
            FeedbackStatus status,
            String adminReply,
            String resolutionNote,
            String handledBy,
            Instant createdAt,
            Instant updatedAt,
            Instant repliedAt,
            Instant resolvedAt
    ) {
    }
}
