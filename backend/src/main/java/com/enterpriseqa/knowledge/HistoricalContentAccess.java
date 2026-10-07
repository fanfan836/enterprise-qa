package com.enterpriseqa.knowledge;

public record HistoricalContentAccess(
        boolean permitted,
        String reason
) {
    public static HistoricalContentAccess permit() {
        return new HistoricalContentAccess(true, null);
    }

    public static HistoricalContentAccess deny(String reason) {
        return new HistoricalContentAccess(false, reason);
    }
}
