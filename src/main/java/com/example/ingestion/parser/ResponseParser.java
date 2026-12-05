package com.example.ingestion.parser;

import com.example.ingestion.exception.InvalidResponseException;
import com.example.ingestion.model.Page;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Turns a response body into a Page without assuming a fixed JSON structure.
 * The records and next-cursor locations come from configuration: a plain name for a top-level
 * field, or a JSON Pointer (starting with "/") for a nested one.
 */
public final class ResponseParser {

    private final ObjectMapper mapper;
    private final String recordsField;
    private final String nextCursorField;

    public ResponseParser(ObjectMapper mapper, String recordsField, String nextCursorField) {
        this.mapper = Objects.requireNonNull(mapper, "mapper");
        this.recordsField = Objects.requireNonNull(recordsField, "recordsField");
        this.nextCursorField = Objects.requireNonNull(nextCursorField, "nextCursorField");
    }

    public Page parse(String body) {
        JsonNode root = readTree(body);

        if (root.isArray()) { // some APIs return a bare array and never paginate
            return new Page(toList(root), Optional.empty());
        }
        if (!root.isObject()) {
            throw new InvalidResponseException("Expected a JSON object or array at the top level");
        }
        return new Page(extractRecords(root), extractNextCursor(root));
    }

    private JsonNode readTree(String body) {
        if (body == null || body.isBlank()) {
            throw new InvalidResponseException("Response body is empty");
        }
        JsonNode root;
        try {
            root = mapper.readTree(body);
        } catch (JsonProcessingException e) {
            throw new InvalidResponseException("Response is not valid JSON: " + e.getOriginalMessage(), e);
        }
        if (root == null || root.isMissingNode()) {
            throw new InvalidResponseException("Response body is empty");
        }
        return root;
    }

    private List<JsonNode> extractRecords(JsonNode root) {
        JsonNode node = lookup(root, recordsField);
        if (node.isMissingNode()) {
            throw new InvalidResponseException("Response has no '" + recordsField
                    + "' field (check pagination.records.field)");
        }
        if (node.isNull()) {
            return List.of();
        }
        if (!node.isArray()) {
            throw new InvalidResponseException("Field '" + recordsField + "' is not a JSON array");
        }
        return toList(node);
    }

    private Optional<String> extractNextCursor(JsonNode root) {
        JsonNode node = lookup(root, nextCursorField);
        if (node.isMissingNode() || node.isNull()) {
            return Optional.empty();
        }
        if (!node.isValueNode()) {
            throw new InvalidResponseException("Field '" + nextCursorField + "' must be a simple value");
        }
        String cursor = node.asText().strip();
        return cursor.isEmpty() ? Optional.empty() : Optional.of(cursor);
    }

    private static JsonNode lookup(JsonNode root, String field) {
        return field.startsWith("/") ? root.at(field) : root.path(field);
    }

    private static List<JsonNode> toList(JsonNode arrayNode) {
        List<JsonNode> items = new ArrayList<>();
        for (JsonNode item : arrayNode) {
            items.add(item);
        }
        return items;
    }
}
