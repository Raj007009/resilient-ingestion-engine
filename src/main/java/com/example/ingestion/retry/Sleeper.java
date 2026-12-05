package com.example.ingestion.retry;

import java.time.Duration;

/** Abstraction over sleeping so tests can run instantly and record the delays. */
@FunctionalInterface
public interface Sleeper {
    void sleep(Duration duration) throws InterruptedException;
}
