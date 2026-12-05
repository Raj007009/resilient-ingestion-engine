package com.example.ingestion.client;

import com.example.ingestion.auth.AuthProvider;
import com.example.ingestion.exception.IngestionException;
import com.example.ingestion.exception.NetworkException;
import com.example.ingestion.model.ApiResponse;
import com.example.ingestion.retry.RetryExecutor;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/** Sends authenticated GET requests, retrying temporary failures, and returns the body of successful ones. */
public final class ApiClient {

    private final HttpClient httpClient;
    private final AuthProvider authProvider;
    private final ResponseHandler responseHandler;
    private final RetryExecutor retryExecutor;
    private final Duration requestTimeout;

    public ApiClient(HttpClient httpClient,
                     AuthProvider authProvider,
                     ResponseHandler responseHandler,
                     RetryExecutor retryExecutor,
                     Duration requestTimeout) {
        this.httpClient = httpClient;
        this.authProvider = authProvider;
        this.responseHandler = responseHandler;
        this.retryExecutor = retryExecutor;
        this.requestTimeout = requestTimeout;
    }

    /** Retries wrap exactly one HTTP call, so a failure on page 7 never restarts at page 1. */
    public String get(URI uri) {
        return retryExecutor.execute(() -> responseHandler.requireSuccessBody(send(uri)));
    }

    private ApiResponse send(URI uri) {
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(requestTimeout)
                .header("Authorization", authProvider.authorizationHeaderValue())
                .header("Accept", "application/json")
                .GET()
                .build();
        try {
            HttpResponse<String> response =
                    httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            return new ApiResponse(response.statusCode(), response.body());
        } catch (HttpTimeoutException e) {
            throw new NetworkException("Request to " + describe(uri) + " timed out after "
                    + requestTimeout.toMillis() + " ms", e);
        } catch (IOException e) {
            String detail = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
            throw new NetworkException("Network failure calling " + describe(uri) + ": " + detail, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IngestionException("Request to " + describe(uri) + " was interrupted", e);
        }
    }

    /** URI without the query string, so cursors and tokens stay out of error messages. */
    private static String describe(URI uri) {
        return uri.getScheme() + "://" + uri.getAuthority() + (uri.getPath() == null ? "" : uri.getPath());
    }
}
