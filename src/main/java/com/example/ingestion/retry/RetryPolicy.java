package com.example.ingestion.retry;

import com.example.ingestion.exception.NetworkException;
import com.example.ingestion.exception.RetryableHttpException;

/** The single place that decides which failures are temporary. */
public class RetryPolicy {

    public boolean isRetryable(Throwable failure) {
        return failure instanceof NetworkException || failure instanceof RetryableHttpException;
    }
}
