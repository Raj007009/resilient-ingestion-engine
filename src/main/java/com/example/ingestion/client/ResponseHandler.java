package com.example.ingestion.client;

import com.example.ingestion.exception.PermanentHttpException;
import com.example.ingestion.exception.RetryableHttpException;
import com.example.ingestion.model.ApiResponse;

/** Checks the status code first and only then hands back the body. */
public final class ResponseHandler {

    private static final int MAX_BODY_SNIPPET = 200;

    /**
     * @return the body of a 2xx response
     * @throws RetryableHttpException for 429 and 5xx
     * @throws PermanentHttpException for every other status
     */
    public String requireSuccessBody(ApiResponse response) {
        int status = response.statusCode();
        if (status >= 200 && status < 300) {
            return response.body();
        }
        String message = "API returned HTTP " + status + hint(status) + bodySnippet(response.body());
        if (status == 429 || status >= 500) {
            throw new RetryableHttpException(status, message);
        }
        throw new PermanentHttpException(status, message);
    }

    private static String hint(int status) {
        if (status == 401) {
            return " (authentication failed, check username and password)";
        }
        if (status == 403) {
            return " (access denied)";
        }
        if (status == 404) {
            return " (not found, check api.base.url and api.endpoint)";
        }
        if (status == 429) {
            return " (rate limited)";
        }
        if (status >= 500) {
            return " (server error)";
        }
        return "";
    }

    private static String bodySnippet(String body) {
        if (body == null || body.isBlank()) {
            return "";
        }
        String trimmed = body.strip();
        String snippet = trimmed.length() > MAX_BODY_SNIPPET
                ? trimmed.substring(0, MAX_BODY_SNIPPET) + "..."
                : trimmed;
        return ", response body: " + snippet;
    }
}
