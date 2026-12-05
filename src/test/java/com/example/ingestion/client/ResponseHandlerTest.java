package com.example.ingestion.client;

import com.example.ingestion.exception.PermanentHttpException;
import com.example.ingestion.exception.RetryableHttpException;
import com.example.ingestion.model.ApiResponse;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResponseHandlerTest {

    private final ResponseHandler handler = new ResponseHandler();

    @Test
    void returnsBodyFor2xx() {
        assertEquals("{}", handler.requireSuccessBody(new ApiResponse(200, "{}")));
        assertEquals("", handler.requireSuccessBody(new ApiResponse(204, "")));
    }

    @Test
    void status429IsRetryable() {
        RetryableHttpException ex = assertThrows(RetryableHttpException.class,
                () -> handler.requireSuccessBody(new ApiResponse(429, "slow down")));

        assertEquals(429, ex.getStatusCode());
        assertTrue(ex.getMessage().contains("429"));
        assertTrue(ex.getMessage().contains("slow down"));
    }

    @Test
    void serverErrorsAreRetryable() {
        for (int status : new int[] {500, 502, 503, 504}) {
            RetryableHttpException ex = assertThrows(RetryableHttpException.class,
                    () -> handler.requireSuccessBody(new ApiResponse(status, "")));
            assertEquals(status, ex.getStatusCode());
        }
    }

    @Test
    void clientErrorsArePermanent() {
        for (int status : new int[] {400, 401, 403, 404, 422}) {
            PermanentHttpException ex = assertThrows(PermanentHttpException.class,
                    () -> handler.requireSuccessBody(new ApiResponse(status, "")));
            assertEquals(status, ex.getStatusCode());
        }
    }

    @Test
    void unexpectedRedirectIsPermanent() {
        assertThrows(PermanentHttpException.class,
                () -> handler.requireSuccessBody(new ApiResponse(302, "")));
    }

    @Test
    void errorMessagesAreHelpfulAndBodyIsTruncated() {
        PermanentHttpException unauthorized = assertThrows(PermanentHttpException.class,
                () -> handler.requireSuccessBody(new ApiResponse(401, "")));
        assertTrue(unauthorized.getMessage().contains("check username and password"));

        String hugeBody = "x".repeat(5000);
        PermanentHttpException ex = assertThrows(PermanentHttpException.class,
                () -> handler.requireSuccessBody(new ApiResponse(400, hugeBody)));
        assertTrue(ex.getMessage().length() < 500);
        assertFalse(ex.getMessage().contains("x".repeat(300)));
    }
}
