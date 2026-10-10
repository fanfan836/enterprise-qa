package com.enterpriseqa.auth;

import com.enterpriseqa.config.AppAuthProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
@Order(20)
public class AuthUserSeedInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AuthUserSeedInitializer.class);

    private final JdbcTemplate jdbcTemplate;
    private final AppUserRepository appUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final AppAuthProperties appAuthProperties;

    public AuthUserSeedInitializer(
            JdbcTemplate jdbcTemplate,
            AppUserRepository appUserRepository,
            PasswordEncoder passwordEncoder,
            AppAuthProperties appAuthProperties
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.appUserRepository = appUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.appAuthProperties = appAuthProperties;
    }

    @Override
    public void run(ApplicationArguments args) {
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS app_users (
                    id              BIGSERIAL PRIMARY KEY,
                    username        TEXT NOT NULL UNIQUE,
                    password_hash   TEXT NOT NULL,
                    display_name    TEXT NOT NULL,
                    role            TEXT NOT NULL CHECK (role IN ('ADMIN', 'EMPLOYEE')),
                    enabled         BOOLEAN NOT NULL DEFAULT TRUE,
                    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
                )
                """);
        jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_app_users_username ON app_users (username)");

        if (!appAuthProperties.isSeedDemoUsers()) {
            log.info("Demo user seeding disabled (app.auth.seed-demo-users=false)");
            return;
        }

        if (appUserRepository.count() > 0) {
            return;
        }

        appUserRepository.insert(
                "admin",
                passwordEncoder.encode("admin123"),
                "系统管理员",
                UserRole.ADMIN
        );
        appUserRepository.insert(
                "employee",
                passwordEncoder.encode("employee123"),
                "普通员工",
                UserRole.EMPLOYEE
        );
        log.info("Seeded default users: admin / employee (change passwords before any non-local use)");
    }
}
