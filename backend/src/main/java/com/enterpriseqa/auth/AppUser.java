package com.enterpriseqa.auth;

public record AppUser(
        long id,
        String username,
        String passwordHash,
        String displayName,
        UserRole role,
        boolean enabled
) {
}
