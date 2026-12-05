package com.example.ingestion.config;

import com.example.ingestion.exception.ConfigurationException;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;

/**
 * Builds an AppConfig from environment variables and a properties file.
 * Precedence: environment variable > properties file > default (optional keys only).
 */
public final class ConfigLoader {

    static final String DEFAULT_CONFIG_PATH = "config/application.properties";

    private final Map<String, String> environment;
    private final Properties fileProperties;

    /** Dependencies are injected so tests don't need real env vars or files. */
    public ConfigLoader(Map<String, String> environment, Properties fileProperties) {
        this.environment = environment;
        this.fileProperties = fileProperties;
    }

    /** Production entry point: real environment plus the config file, if present. */
    public static AppConfig loadDefault() {
        Map<String, String> env = System.getenv();
        Path configPath = Path.of(env.getOrDefault("CONFIG_FILE", DEFAULT_CONFIG_PATH));
        return new ConfigLoader(env, readProperties(configPath)).load();
    }

    public AppConfig load() {
        return new AppConfig(
                required("api.base.url"),
                required("api.endpoint"),
                required("api.username"),
                required("api.password"),
                seconds("http.connect.timeout.seconds", 10),
                seconds("http.request.timeout.seconds", 30),
                nonNegativeInt("retry.max.retries", 3),
                Duration.ofMillis(positiveLong("retry.delay.millis", 1000)),
                optional("pagination.cursor.param", "cursor"),
                optional("pagination.next.cursor.field", "next_cursor"),
                optional("pagination.records.field", "data"),
                Path.of(optional("output.file", "output/records.json")));
    }

    private static Properties readProperties(Path path) {
        Properties properties = new Properties();
        if (!Files.exists(path)) {
            return properties; // allowed: everything may come from env vars
        }
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            properties.load(reader);
        } catch (IOException e) {
            throw new ConfigurationException("Cannot read config file: " + path, e);
        }
        return properties;
    }

    /** api.base.url -> API_BASE_URL */
    private static String toEnvName(String key) {
        return key.toUpperCase().replace('.', '_');
    }

    private Optional<String> lookup(String key) {
        String fromEnv = environment.get(toEnvName(key));
        if (fromEnv != null && !fromEnv.isBlank()) {
            return Optional.of(fromEnv.trim());
        }
        String fromFile = fileProperties.getProperty(key);
        if (fromFile != null && !fromFile.isBlank()) {
            return Optional.of(fromFile.trim());
        }
        return Optional.empty();
    }

    private String required(String key) {
        return lookup(key).orElseThrow(() -> new ConfigurationException(
                "Missing required setting '" + key + "' (set it in the config file or as env var "
                        + toEnvName(key) + ")"));
    }

    private String optional(String key, String defaultValue) {
        return lookup(key).orElse(defaultValue);
    }

    private Duration seconds(String key, long defaultValue) {
        return Duration.ofSeconds(positiveLong(key, defaultValue));
    }

    private long positiveLong(String key, long defaultValue) {
        long value = parseLong(key, defaultValue);
        if (value <= 0) {
            throw new ConfigurationException("Setting '" + key + "' must be greater than 0 but was " + value);
        }
        return value;
    }

    private int nonNegativeInt(String key, int defaultValue) {
        long value = parseLong(key, defaultValue);
        if (value < 0 || value > Integer.MAX_VALUE) {
            throw new ConfigurationException("Setting '" + key + "' must be 0 or greater but was " + value);
        }
        return (int) value;
    }

    private long parseLong(String key, long defaultValue) {
        Optional<String> raw = lookup(key);
        if (raw.isEmpty()) {
            return defaultValue;
        }
        try {
            return Long.parseLong(raw.get());
        } catch (NumberFormatException e) {
            throw new ConfigurationException(
                    "Setting '" + key + "' must be a whole number but was '" + raw.get() + "'", e);
        }
    }
}
