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
);

CREATE INDEX IF NOT EXISTS idx_qa_feedbacks_username ON qa_feedbacks (username, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_qa_feedbacks_status ON qa_feedbacks (status, updated_at DESC);
