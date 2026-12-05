package com.example.ingestion.client;

import com.example.ingestion.exception.ConfigurationException;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

/** Builds request URIs from configured base URL and endpoint, adding the cursor when present. */
public final class EndpointUriBuilder {

    private final String url;
    private final String cursorParam;

    public EndpointUriBuilder(String baseUrl, String endpoint, String cursorParam) {
        String base = baseUrl;
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        String path = endpoint.startsWith("/") ? endpoint : "/" + endpoint;
        this.url = base + path;
        this.cursorParam = cursorParam;
        validate(url);
    }

    public URI build(Optional<String> cursor) {
        if (cursor.isEmpty()) {
            return URI.create(url);
        }
        String separator = url.contains("?") ? "&" : "?";
        return URI.create(url + separator
                + URLEncoder.encode(cursorParam, StandardCharsets.UTF_8) + "="
                + URLEncoder.encode(cursor.get(), StandardCharsets.UTF_8));
    }

    private static void validate(String url) {
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException e) {
            throw new ConfigurationException("Invalid URL from api.base.url and api.endpoint: '" + url + "'", e);
        }
        String scheme = uri.getScheme();
        boolean httpScheme = "http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme);
        if (!httpScheme || uri.getHost() == null) {
            throw new ConfigurationException(
                    "api.base.url and api.endpoint must form an absolute http(s) URL but gave '" + url + "'");
        }
    }
}
