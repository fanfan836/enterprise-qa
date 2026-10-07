package com.enterpriseqa.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 对已有数据卷补建表（init 脚本只在首次创建卷时执行）。
 * vector 列维数使用实测配置，禁止猜测。
 */
@Component
public class PgVectorSchemaInitializer {

    private static final Logger log = LoggerFactory.getLogger(PgVectorSchemaInitializer.class);

    private final JdbcTemplate jdbcTemplate;
    private final OllamaProperties ollamaProperties;

    public PgVectorSchemaInitializer(JdbcTemplate jdbcTemplate, OllamaProperties ollamaProperties) {
        this.jdbcTemplate = jdbcTemplate;
        this.ollamaProperties = ollamaProperties;
    }

    @PostConstruct
    public void init() {
        int dims = ollamaProperties.getEmbeddingDimensions();
        jdbcTemplate.execute("CREATE EXTENSION IF NOT EXISTS vector");
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS document_chunks (
                    id              VARCHAR(64) PRIMARY KEY,
                    document_id     VARCHAR(64) NOT NULL,
                    original_filename TEXT NOT NULL,
                    version_key     VARCHAR(128) NOT NULL,
                    chunk_index     INTEGER NOT NULL,
                    page_number     INTEGER NOT NULL,
                    title           TEXT NOT NULL,
                    content         TEXT NOT NULL,
                    content_hash    VARCHAR(64) NOT NULL,
                    embedding       vector(%d) NOT NULL,
                    active          BOOLEAN NOT NULL DEFAULT FALSE,
                    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
                )
                """.formatted(dims));
        jdbcTemplate.execute("""
                CREATE INDEX IF NOT EXISTS idx_document_chunks_doc_active
                    ON document_chunks (document_id, active)
                """);
        jdbcTemplate.execute("""
                CREATE INDEX IF NOT EXISTS idx_document_chunks_doc_version
                    ON document_chunks (document_id, version_key)
                """);
        jdbcTemplate.execute("""
                CREATE UNIQUE INDEX IF NOT EXISTS uq_document_chunks_active_identity
                    ON document_chunks (document_id, content_hash, chunk_index)
                    WHERE active = TRUE
                """);
        log.info("pgvector schema ready: document_chunks.embedding vector({})", dims);
    }
}
