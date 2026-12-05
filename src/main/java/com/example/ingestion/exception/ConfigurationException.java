package com.example.ingestion.exception;

/** Required settings are missing or invalid. */
public class ConfigurationException extends IngestionException {
    private static final long serialVersionUID = 1L;

    public ConfigurationException(String message) {
        super(message);
    }

    public ConfigurationException(String message, Throwable cause) {
        super(message, cause);
    }
}
