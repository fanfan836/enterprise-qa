package com.enterpriseqa.config;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class SchemaMigrationRepository {

    private final JdbcTemplate jdbcTemplate;

    public SchemaMigrationRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void ensureTable() {
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS app_schema_migrations (
                    id          TEXT PRIMARY KEY,
                    applied_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
                )
                """);
    }

    public boolean isApplied(String migrationId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM app_schema_migrations WHERE id = ?",
                Integer.class,
                migrationId
        );
        return count != null && count > 0;
    }

    public void markApplied(String migrationId) {
        jdbcTemplate.update(
                "INSERT INTO app_schema_migrations (id) VALUES (?) ON CONFLICT (id) DO NOTHING",
                migrationId
        );
    }
}
