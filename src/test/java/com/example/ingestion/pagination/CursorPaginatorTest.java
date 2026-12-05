package com.example.ingestion.pagination;

import com.example.ingestion.exception.InvalidResponseException;
import com.example.ingestion.model.Page;
import com.example.ingestion.support.TestFixtures;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CursorPaginatorTest {

    private final CursorPaginator paginator = new CursorPaginator();

    private static Page page(String nextCursor, int... ids) {
        List<JsonNode> records = new ArrayList<>();
        for (int id : ids) {
            records.add(TestFixtures.json("{\"id\":" + id + "}"));
        }
        return new Page(records, Optional.ofNullable(nextCursor));
    }

    @Test
    void followsCursorsUntilNoneIsLeft() {
        Map<String, Page> pages = Map.of(
                "", page("c2", 1, 2),
                "c2", page("c3", 3, 4),
                "c3", page(null, 5));
        List<String> requestedCursors = new ArrayList<>();

        List<JsonNode> all = paginator.fetchAll(cursor -> {
            requestedCursors.add(cursor.orElse(""));
            return pages.get(cursor.orElse(""));
        });

        assertEquals(5, all.size());
        assertEquals(List.of("", "c2", "c3"), requestedCursors);
        assertEquals(5, all.get(4).get("id").asInt());
    }

    @Test
    void singlePageWithoutCursorFetchesOnce() {
        List<String> requestedCursors = new ArrayList<>();

        List<JsonNode> all = paginator.fetchAll(cursor -> {
            requestedCursors.add(cursor.orElse(""));
            return page(null, 1);
        });

        assertEquals(1, all.size());
        assertEquals(1, requestedCursors.size());
    }

    @Test
    void emptyFirstPageGivesEmptyResult() {
        List<JsonNode> all = paginator.fetchAll(cursor -> page(null));

        assertEquals(0, all.size());
    }

    @Test
    void repeatedCursorIsDetectedInsteadOfLoopingForever() {
        InvalidResponseException ex = assertThrows(InvalidResponseException.class,
                () -> paginator.fetchAll(cursor -> page("same", 1)));

        assertTrue(ex.getMessage().contains("same"));
    }
}
