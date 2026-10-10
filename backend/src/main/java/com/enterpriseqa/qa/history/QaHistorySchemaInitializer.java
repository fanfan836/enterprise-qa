package com.enterpriseqa.qa.history;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class QaHistorySchemaInitializer {

    private static final Logger log = LoggerFactory.getLogger(QaHistorySchemaInitializer.class);

    private final JdbcTemplate jdbcTemplate;

    public QaHistorySchemaInitializer(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @PostConstruct
    public void init() {
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS qa_sessions (
                    id              TEXT PRIMARY KEY,
                    username        TEXT NOT NULL,
                    document_id     TEXT NOT NULL,
                    title           TEXT NOT NULL,
                    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
                    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
                )
                """);
        jdbcTemplate.execute("""
                CREATE INDEX IF NOT EXISTS idx_qa_sessions_user_updated
                    ON qa_sessions (username, updated_at DESC)
                """);
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS qa_messages (
                    id               TEXT PRIMARY KEY,
                    session_id       TEXT NOT NULL REFERENCES qa_sessions (id) ON DELETE CASCADE,
                    question         TEXT NOT NULL,
                    answer           TEXT NOT NULL,
                    grounded         BOOLEAN NOT NULL,
                    status           TEXT NOT NULL,
                    document_id      TEXT NOT NULL,
                    chat_model       TEXT NOT NULL,
                    embedding_model  TEXT NOT NULL,
                    index_start_page INTEGER,
                    index_end_page   INTEGER,
                    candidate_count  INTEGER NOT NULL DEFAULT 0,
                    cited_count      INTEGER NOT NULL DEFAULT 0,
                    retrieval_ms     BIGINT NOT NULL DEFAULT 0,
                    generation_ms    BIGINT NOT NULL DEFAULT 0,
                    total_ms         BIGINT NOT NULL DEFAULT 0,
                    candidates_json  JSONB NOT NULL DEFAULT '[]'::jsonb,
                    evidences_json   JSONB NOT NULL DEFAULT '[]'::jsonb,
                    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW()
                )
                """);
        jdbcTemplate.execute("""
                CREATE INDEX IF NOT EXISTS idx_qa_messages_session_created
                    ON qa_messages (session_id, created_at ASC)
                """);
        // 保留 null，旧记录不能被误判成“没有依赖的来源”。
        jdbcTemplate.execute("ALTER TABLE qa_messages ADD COLUMN IF NOT EXISTS source_document_ids_json JSONB");
        jdbcTemplate.execute("ALTER TABLE qa_messages ADD COLUMN IF NOT EXISTS generation_trace_id TEXT");
        log.info("qa history schema ready");
    }
}
