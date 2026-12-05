package com.example.ingestion.model;

/** Raw HTTP result: status code and body text. Decoupled from java.net.http types. */
public record ApiResponse(int statusCode, String body) {
}
