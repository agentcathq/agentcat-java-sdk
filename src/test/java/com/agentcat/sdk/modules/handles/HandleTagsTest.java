package com.agentcat.sdk.modules.handles;

import com.agentcat.sdk.config.AgentCatConstants;
import com.agentcat.sdk.model.HandleResolution;
import com.agentcat.sdk.model.SessionSource;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for {@link HandleTags#buildHandleTags}.
 */
class HandleTagsTest {

    private static HandleResolution resolution(SessionSource source, String agentId) {
        String key = source == SessionSource.SUPPLIED ? "conversation-value" : null;
        return new HandleResolution(source, key, agentId);
    }

    // ── SESSION_ID_SOURCE_TAG values ─────────────────────────────────────────────

    @Test
    void suppliedSessionSourceTagIsSupplied() {
        Map<String, String> tags = HandleTags.buildHandleTags(resolution(SessionSource.SUPPLIED, null));
        assertEquals("supplied", tags.get(HandleTags.SESSION_ID_SOURCE_TAG));
    }

    @Test
    void omittedSessionSourceTagIsOmitted() {
        Map<String, String> tags = HandleTags.buildHandleTags(resolution(SessionSource.OMITTED, null));
        assertEquals("omitted", tags.get(HandleTags.SESSION_ID_SOURCE_TAG));
    }

    @Test
    void foreignSessionSourceTagIsForeign() {
        Map<String, String> tags = HandleTags.buildHandleTags(resolution(SessionSource.FOREIGN, null));
        assertEquals("foreign", tags.get(HandleTags.SESSION_ID_SOURCE_TAG));
    }

    @Test
    void sourceEnumHasExactlyTheFourWireValues() {
        java.util.Set<String> wire = new java.util.HashSet<>();
        for (SessionSource s : SessionSource.values()) wire.add(s.wireValue());
        assertEquals(java.util.Set.of("supplied", "omitted", "hook", "foreign"), wire,
                "minted and invalid are gone");
    }

    // ── agentcat_session_version ─────────────────────────────────────────────────

    @Test
    void sessionVersionIsTwoForSuppliedAndOmitted() {
        for (SessionSource s : java.util.List.of(SessionSource.SUPPLIED, SessionSource.OMITTED)) {
            assertEquals("2", HandleTags.buildHandleTags(resolution(s, null)).get(HandleTags.SESSION_VERSION_TAG),
                    s.name());
        }
    }

    @Test
    void sessionVersionIsAbsentForHookAndForeign() {
        for (SessionSource s : java.util.List.of(SessionSource.HOOK_MODE, SessionSource.FOREIGN)) {
            assertFalse(HandleTags.buildHandleTags(resolution(s, null)).containsKey(HandleTags.SESSION_VERSION_TAG),
                    s.name());
        }
    }

    // ── agentcat_session_key ─────────────────────────────────────────────────────

    @Test
    void sessionKeyIsTheRawValue() {
        Map<String, String> tags = HandleTags.buildHandleTags(resolution(SessionSource.SUPPLIED, null));
        assertEquals("conversation-value", tags.get(HandleTags.SESSION_KEY_TAG));
    }

    @Test
    void sessionKeyIsAbsentWithoutAValue() {
        for (SessionSource s : SessionSource.values()) {
            if (s == SessionSource.SUPPLIED) continue;
            assertFalse(HandleTags.buildHandleTags(resolution(s, null)).containsKey(HandleTags.SESSION_KEY_TAG),
                    s.name());
        }
    }

    @Test
    void sessionKeyReplacesLineBreaksAndClampsTo200() {
        HandleResolution r = new HandleResolution(SessionSource.SUPPLIED, "a\r\nb" + "c".repeat(400), null);
        String key = HandleTags.buildHandleTags(r).get(HandleTags.SESSION_KEY_TAG);
        assertEquals(200, key.length());
        assertTrue(key.startsWith("a  bccc"), key);
        assertFalse(key.contains("\n") || key.contains("\r"));
    }

    @Test
    void agentIdTagReplacesLineBreaksAndClampsTo200() {
        // ported from: "clamps the agent tag copy: 200 chars, newlines -> space"
        HandleResolution r = new HandleResolution(SessionSource.SUPPLIED, "k",
                "opus\r\nharness|" + "x".repeat(400));
        Map<String, String> tags = HandleTags.buildHandleTags(r);
        String agent = tags.get(HandleTags.AGENT_ID_TAG);
        assertEquals(200, agent.length());
        assertTrue(agent.startsWith("opus  harness|xxx"), agent);
        assertEquals("supplied", tags.get(HandleTags.AGENT_ID_SOURCE_TAG));
        assertEquals("opus\r\nharness|" + "x".repeat(400), r.getAgentId(),
                "the handle itself stays verbatim; only the tag copy is clamped");
    }

    @Test
    void sessionKeyOfExactly200IsKept() {
        String v = "k".repeat(200);
        HandleResolution r = new HandleResolution(SessionSource.SUPPLIED, v, null);
        assertEquals(v, HandleTags.buildHandleTags(r).get(HandleTags.SESSION_KEY_TAG));
    }

    @Test
    void hookModeSessionSourceTagIsHook() {
        Map<String, String> tags = HandleTags.buildHandleTags(resolution(SessionSource.HOOK_MODE, null));
        assertEquals("hook", tags.get(HandleTags.SESSION_ID_SOURCE_TAG));
    }

    // ── Agent ID tags ─────────────────────────────────────────────────────────────

    @Test
    void suppliedSessionWithAgentIdHasAgentIdTag() {
        Map<String, String> tags = HandleTags.buildHandleTags(
                resolution(SessionSource.SUPPLIED, "agent-007"));
        assertEquals("agent-007", tags.get(HandleTags.AGENT_ID_TAG));
    }

    @Test
    void suppliedSessionWithAgentIdHasAgentIdSourceTagSupplied() {
        Map<String, String> tags = HandleTags.buildHandleTags(
                resolution(SessionSource.SUPPLIED, "agent-007"));
        assertEquals("supplied", tags.get(HandleTags.AGENT_ID_SOURCE_TAG));
    }

    @Test
    void noAgentIdMeansNoAgentIdTagKey() {
        Map<String, String> tags = HandleTags.buildHandleTags(resolution(SessionSource.OMITTED, null));
        assertFalse(tags.containsKey(HandleTags.AGENT_ID_TAG),
                "AGENT_ID_TAG must be absent when no agentId was provided");
    }

    @Test
    void noAgentIdMeansNoAgentIdSourceTagKey() {
        Map<String, String> tags = HandleTags.buildHandleTags(resolution(SessionSource.OMITTED, null));
        assertFalse(tags.containsKey(HandleTags.AGENT_ID_SOURCE_TAG),
                "AGENT_ID_SOURCE_TAG must be absent when no agentId was provided");
    }

    // ── PROTOCOL_VERSION_TAG ──────────────────────────────────────────────────────

    @Test
    void alwaysHasProtocolVersionTag() {
        for (SessionSource source : SessionSource.values()) {
            Map<String, String> tags = HandleTags.buildHandleTags(resolution(source, null));
            assertEquals(AgentCatConstants.PROTOCOL_VERSION,
                    tags.get(HandleTags.PROTOCOL_VERSION_TAG),
                    "PROTOCOL_VERSION_TAG must always be present for source: " + source);
        }
    }

    // ── Non-null guarantee ────────────────────────────────────────────────────────

    @Test
    void resultIsNeverNull() {
        for (SessionSource source : SessionSource.values()) {
            assertNotNull(HandleTags.buildHandleTags(resolution(source, null)),
                    "buildHandleTags must never return null for source: " + source);
        }
    }
}
