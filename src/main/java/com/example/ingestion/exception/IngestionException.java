package com.example.ingestion.exception;

/** Base type for every failure this application raises on purpose. */
public class IngestionException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public IngestionException(String message) {
        super(message);
    }

    public IngestionException(String message, Throwable cause) {
        super(message, cause);
    }
}
