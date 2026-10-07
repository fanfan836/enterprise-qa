-- 片段与向量表：维数与本机实测 qwen3-embedding:0.6b = 1024 对齐
-- 文档元数据仍由 JSON 管理，本表仅存片段/向量，通过 document_id 关联。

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
    embedding       vector(1024) NOT NULL,
    active          BOOLEAN NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_document_chunks_doc_active
    ON document_chunks (document_id, active);

CREATE INDEX IF NOT EXISTS idx_document_chunks_doc_version
    ON document_chunks (document_id, version_key);

CREATE UNIQUE INDEX IF NOT EXISTS uq_document_chunks_active_identity
    ON document_chunks (document_id, content_hash, chunk_index)
    WHERE active = TRUE;
