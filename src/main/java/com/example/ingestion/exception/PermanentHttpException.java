package com.example.ingestion.exception;

/** Permanent HTTP failure (4xx other than 429, or an unexpected status). Retrying will not help. */
public class PermanentHttpException extends IngestionException {
    private static final long serialVersionUID = 1L;

    private final int statusCode;

    public PermanentHttpException(int statusCode, String message) {
        super(message);
        this.statusCode = statusCode;
    }

    public int getStatusCode() {
        return statusCode;
    }
}
