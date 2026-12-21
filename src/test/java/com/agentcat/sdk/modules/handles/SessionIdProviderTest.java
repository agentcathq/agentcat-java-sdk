package com.agentcat.sdk.modules.handles;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for {@link SessionIdProvider} — event IDs and session ID derivation.
 * The Appendix B vectors live in {@code ConversationSessionIdTest}.
 */
class SessionIdProviderTest {

    private static final String SES_REGEX = "^ses_[0-9A-Za-z]{27}$";

    // ── newEventId ──────────────────────────────────────────────────────────────

    @Test
    void newEventIdMatchesExpectedFormat() {
        String id = SessionIdProvider.newEventId();
        assertTrue(id.matches("^evt_[0-9A-Za-z]{27}$"), "got: " + id);
        assertNotEquals(id, SessionIdProvider.newEventId());
    }

    // ── deriveSessionId ─────────────────────────────────────────────────────────

    @Test
    void deriveSessionIdGoldenVector() {
        String result = SessionIdProvider.deriveSessionId("customer-abc", "proj_1");
        assertEquals("ses_2cOHEO0LYGADMzRvWTXXVbbgxgm", result,
                "golden vector: deriveSessionId(\"customer-abc\", \"proj_1\")");
    }

    @Test
    void deriveSessionIdIsDeterministic() {
        String r1 = SessionIdProvider.deriveSessionId("customer-abc", "proj_1");
        String r2 = SessionIdProvider.deriveSessionId("customer-abc", "proj_1");
        assertEquals(r1, r2, "same input must always produce the same derived id");
    }

    @Test
    void deriveSessionIdDifferentProjectIdYieldsDifferentResult() {
        String r1 = SessionIdProvider.deriveSessionId("customer-abc", "proj_1");
        String r2 = SessionIdProvider.deriveSessionId("customer-abc", "proj_2");
        assertNotEquals(r1, r2, "different projectId must yield a different derived id");
    }

    @Test
    void deriveSessionIdDoesNotTrimHookValue() {
        String withSpaces = SessionIdProvider.deriveSessionId(" x ", "p");
        String withoutSpaces = SessionIdProvider.deriveSessionId("x", "p");
        assertNotEquals(withSpaces, withoutSpaces,
                "hookValue is used as-is without trimming");
    }

    @Test
    void deriveSessionIdResultMatchesSesFormat() {
        String result = SessionIdProvider.deriveSessionId("some-user", "some-project");
        assertTrue(result.matches(SES_REGEX),
                "derived id must match ses_ format, got: " + result);
    }

    // ── deriveConversationSessionId ─────────────────────────────────────────────

    @Test
    void conversationSessionIdMatchesSesFormat() {
        String result = SessionIdProvider.deriveConversationSessionId("fix-login-bug", "proj_1", null,
                java.time.OffsetDateTime.parse("2026-12-21T10:00:00Z"));
        assertTrue(result.matches(SES_REGEX), "got: " + result);
    }

    @Test
    void conversationSessionIdIsDifferentFromHookDerivation() {
        java.time.OffsetDateTime t = java.time.OffsetDateTime.parse("2026-12-21T10:00:00Z");
        assertNotEquals(SessionIdProvider.deriveSessionId("x", "p"),
                SessionIdProvider.deriveConversationSessionId("x", "p", null, t));
    }

    @Test
    void conversationSessionIdChangesWithTheUtcDay() {
        assertNotEquals(
                SessionIdProvider.deriveConversationSessionId("x", "p", null,
                        java.time.OffsetDateTime.parse("2026-12-21T23:59:59Z")),
                SessionIdProvider.deriveConversationSessionId("x", "p", null,
                        java.time.OffsetDateTime.parse("2026-12-22T00:00:00Z")));
        assertEquals(
                SessionIdProvider.deriveConversationSessionId("x", "p", null,
                        java.time.OffsetDateTime.parse("2026-12-21T00:00:00Z")),
                SessionIdProvider.deriveConversationSessionId("x", "p", null,
                        java.time.OffsetDateTime.parse("2026-12-21T23:59:59Z")));
    }

    @Test
    void conversationSessionIdChangesWithTheActor() {
        java.time.OffsetDateTime t = java.time.OffsetDateTime.parse("2026-12-21T10:00:00Z");
        assertNotEquals(
                SessionIdProvider.deriveConversationSessionId("x", "p", "user-1", t),
                SessionIdProvider.deriveConversationSessionId("x", "p", "user-2", t));
    }

    // ── removed helpers ─────────────────────────────────────────────────────────

    @Test
    void noRandomSessionIdMintingOrValidationRemains() {
        for (java.lang.reflect.Method m : SessionIdProvider.class.getDeclaredMethods()) {
            assertNotEquals("newSessionId", m.getName());
            assertNotEquals("isValid", m.getName());
        }
    }
}
