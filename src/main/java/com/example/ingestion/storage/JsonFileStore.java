package com.example.ingestion.storage;

import com.example.ingestion.exception.StorageException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

/**
 * Writes records as a JSON array. Data goes to a temp file first and is then moved over the target,
 * so a crash or error mid-write can never destroy a previously valid output file.
 */
public final class JsonFileStore {

    private final Path target;
    private final ObjectMapper mapper;

    public JsonFileStore(Path target, ObjectMapper mapper) {
        this.target = target.toAbsolutePath();
        this.mapper = mapper;
    }

    public void save(List<JsonNode> records) {
        Path temp = null;
        try {
            Files.createDirectories(target.getParent());
            temp = Files.createTempFile(target.getParent(), "ingest-", ".tmp");

            ArrayNode array = mapper.createArrayNode();
            array.addAll(records);
            mapper.writerWithDefaultPrettyPrinter().writeValue(temp.toFile(), array);

            moveIntoPlace(temp);
            temp = null; // moved, nothing left to clean up
        } catch (IOException e) {
            throw new StorageException("Failed to write output file " + target + ": " + e.getMessage(), e);
        } finally {
            deleteQuietly(temp);
        }
    }

    private void moveIntoPlace(Path temp) throws IOException {
        try {
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void deleteQuietly(Path file) {
        if (file == null) {
            return;
        }
        try {
            Files.deleteIfExists(file);
        } catch (IOException ignored) {
            // best effort: the original failure is the one worth reporting
        }
    }
}
