package com.example.ingestion.parser;

import com.example.ingestion.exception.InvalidResponseException;
import com.example.ingestion.model.Page;
import com.example.ingestion.support.TestFixtures;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResponseParserTest {

    private final ResponseParser parser =
            new ResponseParser(TestFixtures.MAPPER, "data", "next_cursor");

    @Test
    void parsesRecordsAndNextCursor() {
        Page page = parser.parse("{\"data\":[{\"id\":1},{\"id\":2}],\"next_cursor\":\"abc\"}");

        assertEquals(2, page.records().size());
        assertEquals(1, page.records().get(0).get("id").asInt());
        assertEquals(Optional.of("abc"), page.nextCursor());
    }

    @Test
    void missingNextCursorMeansNoMorePages() {
        Page page = parser.parse("{\"data\":[{\"id\":1}]}");

        assertEquals(1, page.records().size());
        assertEquals(Optional.empty(), page.nextCursor());
    }

    @Test
    void nullOrBlankNextCursorMeansNoMorePages() {
        assertEquals(Optional.empty(), parser.parse("{\"data\":[],\"next_cursor\":null}").nextCursor());
        assertEquals(Optional.empty(), parser.parse("{\"data\":[],\"next_cursor\":\"\"}").nextCursor());
        assertEquals(Optional.empty(), parser.parse("{\"data\":[],\"next_cursor\":\"   \"}").nextCursor());
    }

    @Test
    void numericCursorIsConvertedToText() {
        assertEquals(Optional.of("42"), parser.parse("{\"data\":[],\"next_cursor\":42}").nextCursor());
    }

    @Test
    void nullRecordsFieldMeansEmptyPage() {
        Page page = parser.parse("{\"data\":null,\"next_cursor\":\"x\"}");

        assertTrue(page.records().isEmpty());
        assertEquals(Optional.of("x"), page.nextCursor());
    }

    @Test
    void missingRecordsFieldIsReportedClearly() {
        InvalidResponseException ex = assertThrows(InvalidResponseException.class,
                () -> parser.parse("{\"items\":[]}"));

        assertTrue(ex.getMessage().contains("data"));
    }

    @Test
    void recordsFieldThatIsNotAnArrayIsRejected() {
        assertThrows(InvalidResponseException.class, () -> parser.parse("{\"data\":\"oops\"}"));
        assertThrows(InvalidResponseException.class, () -> parser.parse("{\"data\":{\"id\":1}}"));
    }

    @Test
    void cursorThatIsAnObjectIsRejected() {
        assertThrows(InvalidResponseException.class,
                () -> parser.parse("{\"data\":[],\"next_cursor\":{\"a\":1}}"));
    }

    @Test
    void bareTopLevelArrayIsAcceptedWithoutPagination() {
        Page page = parser.parse("[{\"id\":1},{\"id\":2},{\"id\":3}]");

        assertEquals(3, page.records().size());
        assertEquals(Optional.empty(), page.nextCursor());
    }

    @Test
    void recordsKeepWhateverShapeTheApiSends() {
        Page page = parser.parse("{\"data\":[{\"id\":1},{\"name\":\"x\"},null,5]}");

        assertEquals(4, page.records().size());
        assertTrue(page.records().get(2).isNull());
    }

    @Test
    void supportsNestedFieldsViaJsonPointer() {
        ResponseParser nested = new ResponseParser(TestFixtures.MAPPER, "/payload/items", "/payload/paging/next");

        Page page = nested.parse("{\"payload\":{\"items\":[{\"id\":1}],\"paging\":{\"next\":\"n2\"}}}");

        assertEquals(1, page.records().size());
        assertEquals(Optional.of("n2"), page.nextCursor());
    }

    @Test
    void invalidJsonIsReportedAsInvalidResponse() {
        assertThrows(InvalidResponseException.class, () -> parser.parse("<html>Bad Gateway</html>"));
        assertThrows(InvalidResponseException.class, () -> parser.parse("{\"data\": [1, 2"));
        assertThrows(InvalidResponseException.class, () -> parser.parse("not json at all"));
    }

    @Test
    void emptyOrNullBodyIsRejected() {
        assertThrows(InvalidResponseException.class, () -> parser.parse(""));
        assertThrows(InvalidResponseException.class, () -> parser.parse("   "));
        assertThrows(InvalidResponseException.class, () -> parser.parse(null));
    }

    @Test
    void scalarTopLevelValuesAreRejected() {
        assertThrows(InvalidResponseException.class, () -> parser.parse("42"));
        assertThrows(InvalidResponseException.class, () -> parser.parse("\"text\""));
        assertThrows(InvalidResponseException.class, () -> parser.parse("null"));
    }
}
