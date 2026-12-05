package com.example.ingestion.model;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;
import java.util.Optional;

/** One page of results plus the cursor for the next page, if there is one. */
public record Page(List<JsonNode> records, Optional<String> nextCursor) {
    public Page {
        records = List.copyOf(records);
    }
}
