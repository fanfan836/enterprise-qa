package com.enterpriseqa.knowledge;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public class KnowledgeBaseRepository {

    private static final RowMapper<KnowledgeBaseRecord> ROW_MAPPER = (rs, rowNum) -> new KnowledgeBaseRecord(
            rs.getString("id"),
            rs.getString("name"),
            rs.getString("description"),
            KnowledgeBaseStatus.valueOf(rs.getString("status")),
            rs.getTimestamp("created_at").toInstant(),
            rs.getTimestamp("updated_at").toInstant()
    );

    private final JdbcTemplate jdbcTemplate;

    public KnowledgeBaseRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void ensureSchema() {
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS knowledge_bases (
                    id              TEXT PRIMARY KEY,
                    name            TEXT NOT NULL,
                    description     TEXT NOT NULL DEFAULT '',
                    status          TEXT NOT NULL CHECK (status IN ('ENABLED', 'DISABLED')),
                    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
                    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
                )
                """);
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS knowledge_base_grants (
                    knowledge_base_id TEXT NOT NULL REFERENCES knowledge_bases (id) ON DELETE CASCADE,
                    username          TEXT NOT NULL,
                    granted_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
                    PRIMARY KEY (knowledge_base_id, username)
                )
                """);
        jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_kb_grants_username ON knowledge_base_grants (username)");
    }

    public List<KnowledgeBaseRecord> findAll() {
        return jdbcTemplate.query(
                "SELECT id, name, description, status, created_at, updated_at FROM knowledge_bases ORDER BY created_at",
                ROW_MAPPER
        );
    }

    public Optional<KnowledgeBaseRecord> findById(String id) {
        var list = jdbcTemplate.query(
                "SELECT id, name, description, status, created_at, updated_at FROM knowledge_bases WHERE id = ?",
                ROW_MAPPER,
                id
        );
        return list.stream().findFirst();
    }

    public void insert(String id, String name, String description, KnowledgeBaseStatus status) {
        Instant now = Instant.now();
        jdbcTemplate.update(
                """
                        INSERT INTO knowledge_bases (id, name, description, status, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?)
                        """,
                id, name, description, status.name(), Timestamp.from(now), Timestamp.from(now)
        );
    }

    public void update(String id, String name, String description, KnowledgeBaseStatus status) {
        jdbcTemplate.update(
                """
                        UPDATE knowledge_bases
                        SET name = ?, description = ?, status = ?, updated_at = ?
                        WHERE id = ?
                        """,
                name, description, status.name(), Timestamp.from(Instant.now()), id
        );
    }

    public long count() {
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM knowledge_bases", Long.class);
        return count == null ? 0L : count;
    }

    public List<String> listGrantedUsernames(String knowledgeBaseId) {
        return jdbcTemplate.queryForList(
                "SELECT username FROM knowledge_base_grants WHERE knowledge_base_id = ? ORDER BY username",
                String.class,
                knowledgeBaseId
        );
    }

    public List<String> listGrantedKnowledgeBaseIds(String username) {
        return jdbcTemplate.queryForList(
                "SELECT knowledge_base_id FROM knowledge_base_grants WHERE username = ?",
                String.class,
                username
        );
    }

    public void replaceGrants(String knowledgeBaseId, List<String> usernames) {
        jdbcTemplate.update("DELETE FROM knowledge_base_grants WHERE knowledge_base_id = ?", knowledgeBaseId);
        for (String username : usernames) {
            jdbcTemplate.update(
                    "INSERT INTO knowledge_base_grants (knowledge_base_id, username) VALUES (?, ?)",
                    knowledgeBaseId,
                    username
            );
        }
    }

    public boolean hasGrant(String knowledgeBaseId, String username) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM knowledge_base_grants WHERE knowledge_base_id = ? AND username = ?",
                Integer.class,
                knowledgeBaseId,
                username
        );
        return count != null && count > 0;
    }
}
