package com.enterpriseqa.auth;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class AppUserRepository {

    private static final RowMapper<AppUser> ROW_MAPPER = (rs, rowNum) -> new AppUser(
            rs.getLong("id"),
            rs.getString("username"),
            rs.getString("password_hash"),
            rs.getString("display_name"),
            UserRole.valueOf(rs.getString("role")),
            rs.getBoolean("enabled")
    );

    private final JdbcTemplate jdbcTemplate;

    public AppUserRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Optional<AppUser> findByUsername(String username) {
        var list = jdbcTemplate.query(
                """
                        SELECT id, username, password_hash, display_name, role, enabled
                        FROM app_users
                        WHERE username = ?
                        """,
                ROW_MAPPER,
                username
        );
        return list.stream().findFirst();
    }

    public long count() {
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM app_users", Long.class);
        return count == null ? 0L : count;
    }

    public void insert(String username, String passwordHash, String displayName, UserRole role) {
        jdbcTemplate.update(
                """
                        INSERT INTO app_users (username, password_hash, display_name, role, enabled)
                        VALUES (?, ?, ?, ?, TRUE)
                        """,
                username,
                passwordHash,
                displayName,
                role.name()
        );
    }
}
