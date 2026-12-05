package com.example.ingestion.auth;

import com.example.ingestion.exception.ConfigurationException;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Objects;

/** HTTP Basic authentication: "Basic " + Base64(UTF-8("username:password")). */
public final class BasicAuthProvider implements AuthProvider {

    private final String headerValue;

    public BasicAuthProvider(String username, String password) {
        Objects.requireNonNull(username, "username");
        Objects.requireNonNull(password, "password");
        if (username.contains(":")) {
            throw new ConfigurationException("Basic Auth usernames must not contain ':'");
        }
        String credentials = username + ":" + password;
        this.headerValue = "Basic " + Base64.getEncoder()
                .encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public String authorizationHeaderValue() {
        return headerValue;
    }
}
