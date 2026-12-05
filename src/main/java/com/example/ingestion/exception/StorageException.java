package com.example.ingestion.exception;

/** Records could not be written to disk. */
public class StorageException extends IngestionException {
    private static final long serialVersionUID = 1L;

    public StorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
