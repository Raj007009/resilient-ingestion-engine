package com.example.ingestion.client;

import com.example.ingestion.exception.NetworkException;
import com.example.ingestion.exception.PermanentHttpException;
import com.example.ingestion.exception.RetryableHttpException;
import com.example.ingestion.support.TestFixtures;
import com.example.ingestion.support.TestServer;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApiClientTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    private static URI uri(TestServer server) {
        return URI.create(server.baseUrl() + "/v1/records");
    }

    @Test
    void successfulResponseReturnsBodyAndSendsAuthAndAcceptHeaders() throws Exception {
        try (TestServer server = TestServer.start()) {
            server.enqueue(200, "{\"ok\":true}");

            String body = TestFixtures.apiClient(0, TIMEOUT).get(uri(server));

            assertEquals("{\"ok\":true}", body);
            assertEquals(1, server.requests().size());
            TestServer.RecordedRequest request = server.requests().get(0);
            assertEquals("/v1/records", request.pathAndQuery());
            assertEquals("Basic YWxpY2U6czNjcmV0", request.authorization());
            assertEquals("application/json", request.accept());
        }
    }

    @Test
    void retriesOn429ThenSucceeds() throws Exception {
        try (TestServer server = TestServer.start()) {
            server.enqueue(429, "{\"error\":\"rate limited\"}");
            server.enqueue(200, "{\"ok\":true}");

            String body = TestFixtures.apiClient(3, TIMEOUT).get(uri(server));

            assertEquals("{\"ok\":true}", body);
            assertEquals(2, server.requests().size());
        }
    }

    @Test
    void retriesOn5xxThenSucceeds() throws Exception {
        try (TestServer server = TestServer.start()) {
            server.enqueue(503, "");
            server.enqueue(502, "");
            server.enqueue(200, "{\"ok\":true}");

            String body = TestFixtures.apiClient(3, TIMEOUT).get(uri(server));

            assertEquals("{\"ok\":true}", body);
            assertEquals(3, server.requests().size());
        }
    }

    @Test
    void givesUpAfterMaxRetriesAndReportsLastStatus() throws Exception {
        try (TestServer server = TestServer.start()) {
            for (int i = 0; i < 5; i++) {
                server.enqueue(500, "{\"error\":\"boom\"}");
            }

            RetryableHttpException ex = assertThrows(RetryableHttpException.class,
                    () -> TestFixtures.apiClient(2, TIMEOUT).get(uri(server)));

            assertEquals(500, ex.getStatusCode());
            assertEquals(3, server.requests().size()); // 1 attempt + 2 retries, never more
        }
    }

    @Test
    void permanentClientErrorsAreNotRetried() throws Exception {
        try (TestServer server = TestServer.start()) {
            server.enqueue(404, "{\"error\":\"nope\"}");
            server.enqueue(200, "{\"ok\":true}");

            PermanentHttpException ex = assertThrows(PermanentHttpException.class,
                    () -> TestFixtures.apiClient(3, TIMEOUT).get(uri(server)));

            assertEquals(404, ex.getStatusCode());
            assertEquals(1, server.requests().size());
        }
    }

    @Test
    void unauthorizedIsNotRetried() throws Exception {
        try (TestServer server = TestServer.start()) {
            server.enqueue(401, "");

            PermanentHttpException ex = assertThrows(PermanentHttpException.class,
                    () -> TestFixtures.apiClient(3, TIMEOUT).get(uri(server)));

            assertEquals(401, ex.getStatusCode());
            assertEquals(1, server.requests().size());
        }
    }

    @Test
    void connectionFailureBecomesNetworkException() throws Exception {
        URI deadUri;
        try (TestServer server = TestServer.start()) {
            deadUri = uri(server);
        } // server is stopped here, so nothing listens on that port any more

        NetworkException ex = assertThrows(NetworkException.class,
                () -> TestFixtures.apiClient(1, TIMEOUT).get(deadUri));

        assertTrue(ex.getMessage().contains("Network failure"));
    }

    @Test
    void slowServerTriggersRequestTimeout() throws Exception {
        try (TestServer server = TestServer.start()) {
            server.enqueue(200, "{\"ok\":true}", 1500);

            NetworkException ex = assertThrows(NetworkException.class,
                    () -> TestFixtures.apiClient(0, Duration.ofMillis(300)).get(uri(server)));

            assertTrue(ex.getMessage().contains("timed out"));
        }
    }
}
