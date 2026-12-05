package com.example.ingestion.config;

import com.example.ingestion.exception.ConfigurationException;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigLoaderTest {

    private static Properties validFileProperties() {
        Properties p = new Properties();
        p.setProperty("api.base.url", "https://api.test");
        p.setProperty("api.endpoint", "/v1/items");
        p.setProperty("api.username", "alice");
        p.setProperty("api.password", "s3cret");
        return p;
    }

    @Test
    void loadsRequiredValuesFromFileAndAppliesDefaults() {
        AppConfig config = new ConfigLoader(Map.of(), validFileProperties()).load();

        assertEquals("https://api.test", config.baseUrl());
        assertEquals("/v1/items", config.endpoint());
        assertEquals("alice", config.username());
        assertEquals(Duration.ofSeconds(10), config.connectTimeout());
        assertEquals(Duration.ofSeconds(30), config.requestTimeout());
        assertEquals(3, config.maxRetries());
        assertEquals(Duration.ofMillis(1000), config.retryDelay());
        assertEquals("cursor", config.cursorParam());
        assertEquals("next_cursor", config.nextCursorField());
        assertEquals("data", config.recordsField());
        assertEquals(Path.of("output/records.json"), config.outputFile());
    }

    @Test
    void environmentVariableOverridesFileValue() {
        Map<String, String> env = Map.of("API_PASSWORD", "from-env", "RETRY_MAX_RETRIES", "5");

        AppConfig config = new ConfigLoader(env, validFileProperties()).load();

        assertEquals("from-env", config.password());
        assertEquals(5, config.maxRetries());
    }

    @Test
    void blankEnvironmentValueFallsBackToFile() {
        Map<String, String> env = Map.of("API_USERNAME", "   ");

        AppConfig config = new ConfigLoader(env, validFileProperties()).load();

        assertEquals("alice", config.username());
    }

    @Test
    void missingRequiredSettingFailsFastWithHelpfulMessage() {
        Properties p = validFileProperties();
        p.remove("api.password");

        ConfigurationException ex = assertThrows(ConfigurationException.class,
                () -> new ConfigLoader(Map.of(), p).load());

        assertTrue(ex.getMessage().contains("api.password"));
        assertTrue(ex.getMessage().contains("API_PASSWORD"));
    }

    @Test
    void nonNumericTimeoutIsRejected() {
        Properties p = validFileProperties();
        p.setProperty("http.connect.timeout.seconds", "abc");

        ConfigurationException ex = assertThrows(ConfigurationException.class,
                () -> new ConfigLoader(Map.of(), p).load());

        assertTrue(ex.getMessage().contains("http.connect.timeout.seconds"));
    }

    @Test
    void negativeRetryCountIsRejectedButZeroIsAllowed() {
        Properties negative = validFileProperties();
        negative.setProperty("retry.max.retries", "-1");
        assertThrows(ConfigurationException.class, () -> new ConfigLoader(Map.of(), negative).load());

        Properties zero = validFileProperties();
        zero.setProperty("retry.max.retries", "0");
        assertEquals(0, new ConfigLoader(Map.of(), zero).load().maxRetries());
    }

    @Test
    void toStringMasksPassword() {
        AppConfig config = new ConfigLoader(Map.of(), validFileProperties()).load();

        assertFalse(config.toString().contains("s3cret"));
        assertTrue(config.toString().contains("****"));
    }
}
