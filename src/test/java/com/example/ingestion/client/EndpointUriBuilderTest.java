package com.example.ingestion.client;

import com.example.ingestion.exception.ConfigurationException;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EndpointUriBuilderTest {

    @Test
    void buildsFirstPageWithoutCursor() {
        EndpointUriBuilder builder = new EndpointUriBuilder("https://api.test", "/v1/items", "cursor");

        assertEquals(URI.create("https://api.test/v1/items"), builder.build(Optional.empty()));
    }

    @Test
    void appendsEncodedCursor() {
        EndpointUriBuilder builder = new EndpointUriBuilder("https://api.test", "/v1/items", "cursor");

        URI uri = builder.build(Optional.of("a b&c=d"));

        assertEquals("https://api.test/v1/items?cursor=a+b%26c%3Dd", uri.toString());
    }

    @Test
    void normalisesSlashesBetweenBaseAndEndpoint() {
        assertEquals("https://api.test/v1/items",
                new EndpointUriBuilder("https://api.test/", "v1/items", "cursor").build(Optional.empty()).toString());
        assertEquals("https://api.test/v1/items",
                new EndpointUriBuilder("https://api.test//", "/v1/items", "cursor").build(Optional.empty()).toString());
    }

    @Test
    void usesAmpersandWhenEndpointAlreadyHasQuery() {
        EndpointUriBuilder builder = new EndpointUriBuilder("https://api.test", "/v1/items?limit=50", "after");

        assertEquals("https://api.test/v1/items?limit=50&after=xyz", builder.build(Optional.of("xyz")).toString());
    }

    @Test
    void rejectsUrlsThatAreNotAbsoluteHttp() {
        assertThrows(ConfigurationException.class, () -> new EndpointUriBuilder("api.test", "/v1", "cursor"));
        assertThrows(ConfigurationException.class, () -> new EndpointUriBuilder("ftp://api.test", "/v1", "cursor"));
        assertThrows(ConfigurationException.class, () -> new EndpointUriBuilder("http://bad host", "/v1", "cursor"));
    }
}
