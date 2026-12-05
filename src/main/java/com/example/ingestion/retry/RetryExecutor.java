package com.example.ingestion.retry;

import com.example.ingestion.exception.IngestionException;

import java.time.Duration;
import java.util.function.Supplier;
import java.util.logging.Logger;

/**
 * Runs an action, retrying retryable failures with exponential backoff.
 * Total attempts = maxRetries + 1, so it can never loop forever.
 */
public final class RetryExecutor {

    private static final Logger LOG = Logger.getLogger(RetryExecutor.class.getName());
    private static final Duration MAX_BACKOFF = Duration.ofSeconds(30);

    private final int maxRetries;
    private final Duration initialDelay;
    private final Duration maxDelay;
    private final RetryPolicy policy;
    private final Sleeper sleeper;

    public RetryExecutor(int maxRetries, Duration initialDelay, RetryPolicy policy) {
        this(maxRetries, initialDelay, policy, delay -> Thread.sleep(delay.toMillis()));
    }

    public RetryExecutor(int maxRetries, Duration initialDelay, RetryPolicy policy, Sleeper sleeper) {
        if (maxRetries < 0) {
            throw new IllegalArgumentException("maxRetries must not be negative");
        }
        if (initialDelay.isNegative()) {
            throw new IllegalArgumentException("initialDelay must not be negative");
        }
        this.maxRetries = maxRetries;
        this.initialDelay = initialDelay;
        this.maxDelay = initialDelay.compareTo(MAX_BACKOFF) > 0 ? initialDelay : MAX_BACKOFF;
        this.policy = policy;
        this.sleeper = sleeper;
    }

    public <T> T execute(Supplier<T> action) {
        Duration delay = initialDelay;
        int retriesDone = 0;
        while (true) {
            try {
                return action.get();
            } catch (IngestionException e) {
                if (!policy.isRetryable(e) || retriesDone >= maxRetries) {
                    throw e;
                }
                LOG.warning("Attempt " + (retriesDone + 1) + " of " + (maxRetries + 1) + " failed ("
                        + e.getMessage() + "); retrying in " + delay.toMillis() + " ms");
                pause(delay);
                delay = nextDelay(delay);
                retriesDone++;
            }
        }
    }

    private void pause(Duration delay) {
        try {
            sleeper.sleep(delay);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IngestionException("Interrupted while waiting to retry", e);
        }
    }

    private Duration nextDelay(Duration current) {
        Duration doubled = current.multipliedBy(2);
        return doubled.compareTo(maxDelay) > 0 ? maxDelay : doubled;
    }
}
