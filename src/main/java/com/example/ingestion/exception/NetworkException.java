package com.example.ingestion.exception;

/** The request never produced an HTTP response: I/O failure, refused connection, timeout. */
public class NetworkException extends IngestionException {
    private static final long serialVersionUID = 1L;

    public NetworkException(String message, Throwable cause) {
        super(message, cause);
    }
}
