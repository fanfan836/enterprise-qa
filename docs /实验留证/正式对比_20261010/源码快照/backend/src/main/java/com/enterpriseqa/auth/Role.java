package com.enterpriseqa.auth;

public enum Role {
    ADMIN,
    EMPLOYEE;

    public String authority() {
        return "ROLE_" + name();
    }
}
