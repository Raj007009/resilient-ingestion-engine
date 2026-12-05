package com.example.ingestion.exception;

/** The API answered successfully but the body is not valid JSON or not shaped as expected. */
public class InvalidResponseException extends IngestionException {
    private static final long serialVersionUID = 1L;

    public InvalidResponseException(String message) {
        super(message);
    }

    public InvalidResponseException(String message, Throwable cause) {
        super(message, cause);
    }
}
