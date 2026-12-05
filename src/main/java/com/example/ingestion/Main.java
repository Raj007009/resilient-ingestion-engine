package com.example.ingestion;

import com.example.ingestion.auth.AuthProvider;
import com.example.ingestion.auth.BasicAuthProvider;
import com.example.ingestion.client.ApiClient;
import com.example.ingestion.client.EndpointUriBuilder;
import com.example.ingestion.client.ResponseHandler;
import com.example.ingestion.config.AppConfig;
import com.example.ingestion.config.ConfigLoader;
import com.example.ingestion.exception.IngestionException;
import com.example.ingestion.pagination.CursorPaginator;
import com.example.ingestion.parser.ResponseParser;
import com.example.ingestion.retry.RetryExecutor;
import com.example.ingestion.retry.RetryPolicy;
import com.example.ingestion.storage.JsonFileStore;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.net.http.HttpClient;

/** Starts the application and wires the components together. No business logic lives here. */
public final class Main {

    private Main() {
    }

    public static void main(String[] args) {
        try {
            AppConfig config = ConfigLoader.loadDefault();
            int saved = buildService(config).run();
            System.out.println("Done: saved " + saved + " records to " + config.outputFile());
        } catch (IngestionException e) {
            System.err.println("Ingestion failed: " + e.getMessage());
            System.exit(1);
        }
    }

    static IngestionService buildService(AppConfig config) {
        ObjectMapper mapper = new ObjectMapper();

        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(config.connectTimeout())
                .build();
        AuthProvider auth = new BasicAuthProvider(config.username(), config.password());
        RetryExecutor retry = new RetryExecutor(config.maxRetries(), config.retryDelay(), new RetryPolicy());
        ApiClient apiClient = new ApiClient(httpClient, auth, new ResponseHandler(), retry, config.requestTimeout());

        return new IngestionService(
                apiClient,
                new EndpointUriBuilder(config.baseUrl(), config.endpoint(), config.cursorParam()),
                new ResponseParser(mapper, config.recordsField(), config.nextCursorField()),
                new CursorPaginator(),
                new JsonFileStore(config.outputFile(), mapper));
    }
}
