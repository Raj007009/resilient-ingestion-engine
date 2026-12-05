package com.example.ingestion;

import com.example.ingestion.client.EndpointUriBuilder;
import com.example.ingestion.exception.InvalidResponseException;
import com.example.ingestion.exception.PermanentHttpException;
import com.example.ingestion.exception.RetryableHttpException;
import com.example.ingestion.parser.ResponseParser;
import com.example.ingestion.pagination.CursorPaginator;
import com.example.ingestion.storage.JsonFileStore;
import com.example.ingestion.support.TestFixtures;
import com.example.ingestion.support.TestServer;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.stream.Stream;

import static com.example.ingestion.support.TestFixtures.page;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** End-to-end tests: real HTTP against a local server, real file output. */
class IngestionServiceTest {

    private Path dir;
    private Path output;

    @BeforeEach
    void createTempDir() throws IOException {
        dir = Files.createTempDirectory("ingest-e2e");
        output = dir.resolve("records.json");
    }

    @AfterEach
    void removeTempDir() throws IOException {
        TestFixtures.deleteRecursively(dir);
    }

    private IngestionService service(TestServer server, int maxRetries) {
        return new IngestionService(
                TestFixtures.apiClient(maxRetries, Duration.ofSeconds(5)),
                new EndpointUriBuilder(server.baseUrl(), "/v1/records", "cursor"),
                new ResponseParser(TestFixtures.MAPPER, "data", "next_cursor"),
                new CursorPaginator(),
                new JsonFileStore(output, TestFixtures.MAPPER));
    }

    private long fileCount() throws IOException {
        try (Stream<Path> files = Files.list(dir)) {
            return files.count();
        }
    }

    @Test
    void fetchesAllPagesAndWritesOneJsonFile() throws Exception {
        try (TestServer server = TestServer.start()) {
            server.enqueue(200, page("c2", 1, 2));
            server.enqueue(200, page("c3", 3, 4));
            server.enqueue(200, page(null, 5));

            int saved = service(server, 3).run();

            assertEquals(5, saved);
            assertEquals(List.of("/v1/records", "/v1/records?cursor=c2", "/v1/records?cursor=c3"),
                    server.requests().stream().map(TestServer.RecordedRequest::pathAndQuery).toList());

            JsonNode written = TestFixtures.MAPPER.readTree(output.toFile());
            assertEquals(5, written.size());
            for (int i = 0; i < 5; i++) {
                assertEquals(i + 1, written.get(i).get("id").asInt());
            }
        }
    }

    @Test
    void retriesTheFailedPageWithoutRestartingFromThePageOne() throws Exception {
        try (TestServer server = TestServer.start()) {
            server.enqueue(200, page("c2", 1));
            server.enqueue(503, "");
            server.enqueue(200, page(null, 2));

            int saved = service(server, 3).run();

            assertEquals(2, saved);
            assertEquals(List.of("/v1/records", "/v1/records?cursor=c2", "/v1/records?cursor=c2"),
                    server.requests().stream().map(TestServer.RecordedRequest::pathAndQuery).toList());
        }
    }

    @Test
    void permanentErrorOnLaterPageKeepsPreviousOutputUntouched() throws Exception {
        String original = "[{\"id\":99}]";
        Files.writeString(output, original);

        try (TestServer server = TestServer.start()) {
            server.enqueue(200, page("c2", 1));
            server.enqueue(404, "{\"error\":\"gone\"}");

            assertThrows(PermanentHttpException.class, () -> service(server, 3).run());
        }

        assertEquals(original, Files.readString(output));
        assertEquals(1, fileCount()); // no leftover temp files
    }

    @Test
    void exhaustedRetriesKeepPreviousOutputUntouched() throws Exception {
        String original = "[{\"id\":99}]";
        Files.writeString(output, original);

        try (TestServer server = TestServer.start()) {
            for (int i = 0; i < 4; i++) {
                server.enqueue(500, "");
            }

            assertThrows(RetryableHttpException.class, () -> service(server, 2).run());
        }

        assertEquals(original, Files.readString(output));
    }

    @Test
    void invalidJsonKeepsPreviousOutputUntouched() throws Exception {
        String original = "[{\"id\":99}]";
        Files.writeString(output, original);

        try (TestServer server = TestServer.start()) {
            server.enqueue(200, "<html>Bad Gateway</html>");

            assertThrows(InvalidResponseException.class, () -> service(server, 3).run());
        }

        assertEquals(original, Files.readString(output));
    }

    @Test
    void emptyResultWritesEmptyArray() throws Exception {
        try (TestServer server = TestServer.start()) {
            server.enqueue(200, page(null));

            int saved = service(server, 0).run();

            assertEquals(0, saved);
            JsonNode written = TestFixtures.MAPPER.readTree(output.toFile());
            assertTrue(written.isArray());
            assertEquals(0, written.size());
        }
    }
}
