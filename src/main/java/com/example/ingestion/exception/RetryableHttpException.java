package com.example.ingestion.exception;

/** Temporary HTTP failure (429 or 5xx) that is worth retrying. */
public class RetryableHttpException extends IngestionException {
    private static final long serialVersionUID = 1L;

    private final int statusCode;

    public RetryableHttpException(int statusCode, String message) {
        super(message);
        this.statusCode = statusCode;
    }

    public int getStatusCode() {
        return statusCode;
    }
}
