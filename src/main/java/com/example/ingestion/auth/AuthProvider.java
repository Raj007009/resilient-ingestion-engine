package com.example.ingestion.auth;

/** Supplies the value of the HTTP Authorization header. Keeps auth separate from request logic. */
public interface AuthProvider {
    String authorizationHeaderValue();
}
