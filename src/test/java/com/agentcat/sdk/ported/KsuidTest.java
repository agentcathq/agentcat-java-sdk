package com.agentcat.sdk.ported;

import com.agentcat.sdk.modules.handles.SessionIdProvider;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Ported from: src/tests/ksuid.test.ts
 *
 * The TypeScript SDK vendors a custom KSUID library. In Java the equivalent
 * is {@link SessionIdProvider} which implements the same KSUID-based encoding.
 * Tests that map 1:1 are ported directly; tests for TypeScript-specific KSUID
 * API surface (fromParts with Buffer, isValid(Buffer), etc.) are @Disabled.
 * Session IDs are always derived now, so random generation is checked on event IDs.
 */
class KsuidTest {

    private static final Pattern EVT_PATTERN = Pattern.compile("^evt_[0-9A-Za-z]{27}$");

    // ── Basic functionality ───────────────────────────────────────────────────

    @Test
    void newEventIdProducesValidFormat() {
        // Ported from: "should create a KSUID from randomSync"
        String id = SessionIdProvider.newEventId();
        assertNotNull(id);
        assertTrue(id.startsWith("evt_"), "Must start with evt_ prefix");
        assertEquals(31, id.length(), "evt_ (4) + 27 base-62 chars = 31");
        assertTrue(EVT_PATTERN.matcher(id).matches(), "Must match evt_[0-9A-Za-z]{27}");
    }

    @Test
    void consecutiveCallsProduceDifferentIds() {
        // Ported from: "should create a KSUID from random async"
        String id1 = SessionIdProvider.newEventId();
        String id2 = SessionIdProvider.newEventId();
        assertNotEquals(id1, id2, "Consecutive IDs must be distinct");
    }

    // ── Deterministic derivation (mirrors fromParts + sha256 logic) ───────────

    @Test
    void deriveSessionIdIsDeterministic() {
        // Ported from: "derives deterministic session ids from id+project"
        String a = SessionIdProvider.deriveSessionId("customer-abc", "proj_1");
        String b = SessionIdProvider.deriveSessionId("customer-abc", "proj_1");
        assertEquals(a, b, "Same input must always produce the same ses_ ID");
        assertTrue(a.startsWith("ses_"));
    }

    @Test
    void differentProjectYieldsDifferentId() {
        // Ported from: "different project yields a different derived id"
        String a = SessionIdProvider.deriveSessionId("customer-abc", "proj_1");
        String b = SessionIdProvider.deriveSessionId("customer-abc", "proj_2");
        assertNotEquals(a, b);
    }

    @Test
    void deriveWithoutProjectId() {
        // Ported from: "derives without a project id"
        // In Java, null projectId is handled by passing empty string or null — we use "" as equivalent.
        // TypeScript: deriveSessionId("customer-abc") === deriveSessionId("customer-abc", undefined)
        // Java maps: deriveSessionId("customer-abc", null) for the no-project overload.
        // Since Java SDK has only a two-arg overload, we use "" as the equivalent of undefined.
        // This test validates consistency only (same output on same input).
        String a = SessionIdProvider.deriveSessionId("customer-abc", "");
        String b = SessionIdProvider.deriveSessionId("customer-abc", "");
        assertEquals(a, b, "Same input must be deterministic");
        assertNotEquals(a, SessionIdProvider.deriveSessionId("customer-abc", "proj_1"),
                "No-project variant must differ from proj_1 variant");
    }

    // ── Uniqueness ─────────────────────────────────────────────────────────────

    @Test
    void createsUniqueIds() {
        // Ported from: "should create unique KSUIDs"
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < 100; i++) {
            ids.add(SessionIdProvider.newEventId());
        }
        assertEquals(100, ids.size(), "100 generated IDs must all be unique");
    }

    // ── Prefix functionality ──────────────────────────────────────────────────

    @Test
    void newEventIdHasEvtPrefix() {
        // Ported from: "should create prefixed KSUIDs with randomSync"
        // Session IDs are never random any more; event IDs are the random KSUIDs.
        String id = SessionIdProvider.newEventId();
        assertTrue(id.matches("^evt_[0-9A-Za-z]{27}$"),
                "evt_ is the built-in prefix for event IDs");
    }

    // ── Validation ─────────────────────────────────────────────────────────────
}
