package com.example.ingestion.storage;

import com.example.ingestion.exception.StorageException;
import com.example.ingestion.support.TestFixtures;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JsonFileStoreTest {

    private Path dir;

    @BeforeEach
    void createTempDir() throws IOException {
        dir = Files.createTempDirectory("store-test");
    }

    @AfterEach
    void removeTempDir() throws IOException {
        TestFixtures.deleteRecursively(dir);
    }

    private static List<JsonNode> records(int... ids) {
        return java.util.Arrays.stream(ids).mapToObj(id -> TestFixtures.json("{\"id\":" + id + "}")).toList();
    }

    private long fileCount(Path directory) throws IOException {
        try (Stream<Path> files = Files.list(directory)) {
            return files.count();
        }
    }

    @Test
    void writesRecordsAsJsonArrayAndCreatesParentDirectories() throws Exception {
        Path target = dir.resolve("nested/out/records.json");

        new JsonFileStore(target, TestFixtures.MAPPER).save(records(1, 2, 3));

        JsonNode written = TestFixtures.MAPPER.readTree(target.toFile());
        assertTrue(written.isArray());
        assertEquals(3, written.size());
        assertEquals(2, written.get(1).get("id").asInt());
    }

    @Test
    void replacesExistingFileOnSuccess() throws Exception {
        Path target = dir.resolve("records.json");
        Files.writeString(target, "[{\"id\":99}]");

        new JsonFileStore(target, TestFixtures.MAPPER).save(records(1));

        JsonNode written = TestFixtures.MAPPER.readTree(target.toFile());
        assertEquals(1, written.size());
        assertEquals(1, written.get(0).get("id").asInt());
    }

    @Test
    void leavesNoTemporaryFilesBehindOnSuccess() throws Exception {
        Path target = dir.resolve("records.json");

        new JsonFileStore(target, TestFixtures.MAPPER).save(records(1));

        assertEquals(1, fileCount(dir));
    }

    @Test
    void failureToWriteThrowsStorageExceptionAndCleansUpTempFile() throws Exception {
        // Target path is an existing non-empty directory, so the final move must fail.
        Path target = dir.resolve("records.json");
        Files.createDirectory(target);
        Files.writeString(target.resolve("keep.txt"), "x");

        assertThrows(StorageException.class,
                () -> new JsonFileStore(target, TestFixtures.MAPPER).save(records(1)));

        assertEquals(1, fileCount(dir)); // only the directory; the temp file was removed
        assertTrue(Files.exists(target.resolve("keep.txt")));
    }
}
