package com.example.ingestion.support;

import com.example.ingestion.auth.BasicAuthProvider;
import com.example.ingestion.client.ApiClient;
import com.example.ingestion.client.ResponseHandler;
import com.example.ingestion.retry.RetryExecutor;
import com.example.ingestion.retry.RetryPolicy;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.http.HttpClient;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Comparator;
import java.util.stream.Stream;

/** Shared helpers so individual tests stay short. */
public final class TestFixtures {

    public static final ObjectMapper MAPPER = new ObjectMapper();

    private TestFixtures() {
    }

    /** ApiClient with Basic auth alice/s3cret and a retry executor that never really sleeps. */
    public static ApiClient apiClient(int maxRetries, Duration requestTimeout) {
        HttpClient http = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(2))
                .build();
        RetryExecutor retry = new RetryExecutor(maxRetries, Duration.ofMillis(1), new RetryPolicy(), delay -> { });
        return new ApiClient(http, new BasicAuthProvider("alice", "s3cret"), new ResponseHandler(), retry,
                requestTimeout);
    }

    public static JsonNode json(String text) {
        try {
            return MAPPER.readTree(text);
        } catch (IOException e) {
            throw new IllegalStateException("Bad JSON in test: " + text, e);
        }
    }

    /** {"data":[{"id":..},..],"next_cursor":"..."} ; a null cursor produces "next_cursor":null. */
    public static String page(String nextCursor, int... ids) {
        StringBuilder records = new StringBuilder();
        for (int i = 0; i < ids.length; i++) {
            if (i > 0) {
                records.append(',');
            }
            records.append("{\"id\":").append(ids[i]).append('}');
        }
        String cursor = nextCursor == null ? "null" : "\"" + nextCursor + "\"";
        return "{\"data\":[" + records + "],\"next_cursor\":" + cursor + "}";
    }

    public static void deleteRecursively(Path root) throws IOException {
        if (root == null || !Files.exists(root)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(root)) {
            for (Path path : (Iterable<Path>) paths.sorted(Comparator.reverseOrder())::iterator) {
                Files.deleteIfExists(path);
            }
        }
    }
}
