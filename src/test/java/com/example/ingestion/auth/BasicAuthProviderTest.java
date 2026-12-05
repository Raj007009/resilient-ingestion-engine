package com.example.ingestion.auth;

import com.example.ingestion.exception.ConfigurationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BasicAuthProviderTest {

    @Test
    void buildsBasicHeaderFromBase64OfCredentials() {
        BasicAuthProvider provider = new BasicAuthProvider("alice", "s3cret");

        assertEquals("Basic YWxpY2U6czNjcmV0", provider.authorizationHeaderValue());
    }

    @Test
    void encodesNonAsciiCredentialsAsUtf8() {
        BasicAuthProvider provider = new BasicAuthProvider("zoë", "pässwörd");

        // Base64 of the UTF-8 bytes of "zoë:pässwörd" (Latin-1 would give a different value)
        assertEquals("Basic em/Dqzpww6Rzc3fDtnJk", provider.authorizationHeaderValue());
    }

    @Test
    void rejectsUsernameContainingColon() {
        assertThrows(ConfigurationException.class, () -> new BasicAuthProvider("ali:ce", "pw"));
    }
}
