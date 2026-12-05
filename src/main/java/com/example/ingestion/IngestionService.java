package com.example.ingestion;

import com.example.ingestion.client.ApiClient;
import com.example.ingestion.client.EndpointUriBuilder;
import com.example.ingestion.model.Page;
import com.example.ingestion.pagination.CursorPaginator;
import com.example.ingestion.parser.ResponseParser;
import com.example.ingestion.storage.JsonFileStore;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;
import java.util.Optional;
import java.util.logging.Logger;

/** Orchestrates one extraction: fetch every page, parse it, then store everything at once. */
public final class IngestionService {

    private static final Logger LOG = Logger.getLogger(IngestionService.class.getName());

    private final ApiClient apiClient;
    private final EndpointUriBuilder uriBuilder;
    private final ResponseParser parser;
    private final CursorPaginator paginator;
    private final JsonFileStore store;

    public IngestionService(ApiClient apiClient,
                            EndpointUriBuilder uriBuilder,
                            ResponseParser parser,
                            CursorPaginator paginator,
                            JsonFileStore store) {
        this.apiClient = apiClient;
        this.uriBuilder = uriBuilder;
        this.parser = parser;
        this.paginator = paginator;
        this.store = store;
    }

    /** @return number of records saved. Nothing is written if any page fails. */
    public int run() {
        LOG.info("Starting ingestion");
        List<JsonNode> records = paginator.fetchAll(this::fetchPage);
        store.save(records);
        LOG.info("Saved " + records.size() + " records");
        return records.size();
    }

    private Page fetchPage(Optional<String> cursor) {
        String body = apiClient.get(uriBuilder.build(cursor));
        return parser.parse(body);
    }
}
