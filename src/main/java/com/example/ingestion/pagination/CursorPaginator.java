package com.example.ingestion.pagination;

import com.example.ingestion.exception.InvalidResponseException;
import com.example.ingestion.model.Page;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.logging.Logger;

/**
 * Follows cursors until the API stops returning one. It knows nothing about HTTP or JSON layout:
 * the caller supplies a function that fetches one page for a given cursor.
 */
public final class CursorPaginator {

    private static final Logger LOG = Logger.getLogger(CursorPaginator.class.getName());

    public List<JsonNode> fetchAll(Function<Optional<String>, Page> pageFetcher) {
        List<JsonNode> allRecords = new ArrayList<>();
        Set<String> seenCursors = new HashSet<>();
        Optional<String> cursor = Optional.empty();
        int pageNumber = 0;

        do {
            Page page = pageFetcher.apply(cursor);
            pageNumber++;
            allRecords.addAll(page.records());
            LOG.info("Fetched page " + pageNumber + " (" + page.records().size() + " records)");

            cursor = page.nextCursor();
            if (cursor.isPresent() && !seenCursors.add(cursor.get())) {
                throw new InvalidResponseException("API returned cursor '" + cursor.get()
                        + "' more than once; stopping to avoid an infinite loop");
            }
        } while (cursor.isPresent());

        return allRecords;
    }
}
