package com.enterpriseqa.auth.dto;

public record AuthUserResponse(
        String username,
        String displayName,
        String role
) {
}
