package com.example.ingestion.config;

import java.nio.file.Path;
import java.time.Duration;

/** Immutable application settings. Built once at startup by ConfigLoader. */
public record AppConfig(
        String baseUrl,
        String endpoint,
        String username,
        String password,
        Duration connectTimeout,
        Duration requestTimeout,
        int maxRetries,
        Duration retryDelay,
        String cursorParam,
        String nextCursorField,
        String recordsField,
        Path outputFile) {

    /** Overridden so the password can never leak into logs. */
    @Override
    public String toString() {
        return "AppConfig[baseUrl=" + baseUrl
                + ", endpoint=" + endpoint
                + ", username=" + username
                + ", password=****"
                + ", connectTimeout=" + connectTimeout
                + ", requestTimeout=" + requestTimeout
                + ", maxRetries=" + maxRetries
                + ", retryDelay=" + retryDelay
                + ", cursorParam=" + cursorParam
                + ", nextCursorField=" + nextCursorField
                + ", recordsField=" + recordsField
                + ", outputFile=" + outputFile + "]";
    }
}
