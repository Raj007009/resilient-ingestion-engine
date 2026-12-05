package com.example.ingestion.retry;

import com.example.ingestion.exception.NetworkException;
import com.example.ingestion.exception.PermanentHttpException;
import com.example.ingestion.exception.RetryableHttpException;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RetryExecutorTest {

    private final List<Duration> sleeps = new ArrayList<>();

    private RetryExecutor executor(int maxRetries, Duration initialDelay) {
        return new RetryExecutor(maxRetries, initialDelay, new RetryPolicy(), sleeps::add);
    }

    @Test
    void returnsImmediatelyOnSuccess() {
        AtomicInteger calls = new AtomicInteger();

        String result = executor(3, Duration.ofMillis(100)).execute(() -> {
            calls.incrementAndGet();
            return "ok";
        });

        assertEquals("ok", result);
        assertEquals(1, calls.get());
        assertEquals(0, sleeps.size());
    }

    @Test
    void retriesRetryableFailuresUntilSuccess() {
        AtomicInteger calls = new AtomicInteger();

        String result = executor(3, Duration.ofMillis(100)).execute(() -> {
            if (calls.incrementAndGet() < 3) {
                throw new RetryableHttpException(503, "unavailable");
            }
            return "ok";
        });

        assertEquals("ok", result);
        assertEquals(3, calls.get());
        assertEquals(2, sleeps.size());
    }

    @Test
    void stopsAfterMaxRetriesAndRethrowsLastFailure() {
        AtomicInteger calls = new AtomicInteger();

        RetryableHttpException ex = assertThrows(RetryableHttpException.class,
                () -> executor(2, Duration.ofMillis(100)).execute(() -> {
                    calls.incrementAndGet();
                    throw new RetryableHttpException(500, "always failing");
                }));

        assertEquals(500, ex.getStatusCode());
        assertEquals(3, calls.get()); // 1 attempt + 2 retries
    }

    @Test
    void zeroRetriesMeansSingleAttempt() {
        AtomicInteger calls = new AtomicInteger();

        assertThrows(RetryableHttpException.class,
                () -> executor(0, Duration.ofMillis(100)).execute(() -> {
                    calls.incrementAndGet();
                    throw new RetryableHttpException(500, "fail");
                }));

        assertEquals(1, calls.get());
        assertEquals(0, sleeps.size());
    }

    @Test
    void networkFailuresAreRetried() {
        AtomicInteger calls = new AtomicInteger();

        String result = executor(2, Duration.ofMillis(100)).execute(() -> {
            if (calls.incrementAndGet() == 1) {
                throw new NetworkException("connection reset", new IOException("reset"));
            }
            return "recovered";
        });

        assertEquals("recovered", result);
        assertEquals(2, calls.get());
    }

    @Test
    void permanentFailuresAreNotRetried() {
        AtomicInteger calls = new AtomicInteger();

        assertThrows(PermanentHttpException.class,
                () -> executor(5, Duration.ofMillis(100)).execute(() -> {
                    calls.incrementAndGet();
                    throw new PermanentHttpException(404, "not found");
                }));

        assertEquals(1, calls.get());
        assertEquals(0, sleeps.size());
    }

    @Test
    void unexpectedRuntimeExceptionsPropagateWithoutRetry() {
        AtomicInteger calls = new AtomicInteger();

        assertThrows(IllegalStateException.class,
                () -> executor(5, Duration.ofMillis(100)).execute(() -> {
                    calls.incrementAndGet();
                    throw new IllegalStateException("bug");
                }));

        assertEquals(1, calls.get());
    }

    @Test
    void delayDoublesBetweenRetries() {
        assertThrows(RetryableHttpException.class,
                () -> executor(3, Duration.ofMillis(100)).execute(() -> {
                    throw new RetryableHttpException(500, "fail");
                }));

        assertEquals(List.of(Duration.ofMillis(100), Duration.ofMillis(200), Duration.ofMillis(400)), sleeps);
    }

    @Test
    void delayIsCappedAtThirtySeconds() {
        assertThrows(RetryableHttpException.class,
                () -> executor(3, Duration.ofSeconds(20)).execute(() -> {
                    throw new RetryableHttpException(500, "fail");
                }));

        assertEquals(List.of(Duration.ofSeconds(20), Duration.ofSeconds(30), Duration.ofSeconds(30)), sleeps);
    }
}
