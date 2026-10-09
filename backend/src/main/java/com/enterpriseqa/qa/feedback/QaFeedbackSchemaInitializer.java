package com.enterpriseqa.qa.feedback;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.context.annotation.DependsOn;

@Component
@DependsOn("qaHistorySchemaInitializer")
public class QaFeedbackSchemaInitializer {

    private static final Logger log = LoggerFactory.getLogger(QaFeedbackSchemaInitializer.class);

    private final JdbcTemplate jdbcTemplate;

    public QaFeedbackSchemaInitializer(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @PostConstruct
    public void init() {
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS qa_feedbacks (
                    id               TEXT PRIMARY KEY,
                    username         TEXT NOT NULL,
                    session_id       TEXT NOT NULL REFERENCES qa_sessions (id) ON DELETE CASCADE,
                    message_id       TEXT NOT NULL,
                    category         TEXT NOT NULL CHECK (category IN ('WRONG_ANSWER', 'INCOMPLETE', 'CITATION_MISMATCH', 'OTHER')),
                    description      TEXT NOT NULL DEFAULT '',
                    status           TEXT NOT NULL CHECK (status IN ('PENDING', 'IN_PROGRESS', 'RESOLVED', 'CLOSED')),
                    admin_reply      TEXT,
                    resolution_note  TEXT,
                    handled_by       TEXT,
                    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
                    updated_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
                    replied_at       TIMESTAMPTZ,
                    resolved_at      TIMESTAMPTZ,
                    UNIQUE (username, message_id)
                )
                """);
        jdbcTemplate.execute("""
                CREATE INDEX IF NOT EXISTS idx_qa_feedbacks_username
                    ON qa_feedbacks (username, created_at DESC)
                """);
        jdbcTemplate.execute("""
                CREATE INDEX IF NOT EXISTS idx_qa_feedbacks_status
                    ON qa_feedbacks (status, updated_at DESC)
                """);
        log.info("qa feedback schema ready");
    }
}
