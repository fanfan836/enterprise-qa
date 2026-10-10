package com.enterpriseqa.retrieval;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public enum RetrievalMode {
    VECTOR,
    BM25,
    HYBRID;

    @JsonValue
    public String toJson() {
        return name().toLowerCase();
    }

    @JsonCreator
    public static RetrievalMode fromJson(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return valueOf(value.strip().toUpperCase());
    }
}
