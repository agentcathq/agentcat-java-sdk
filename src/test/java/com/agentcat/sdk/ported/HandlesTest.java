package com.agentcat.sdk.ported;

import com.agentcat.sdk.AgentCatOptions;
import com.agentcat.sdk.model.HandleResolution;
import com.agentcat.sdk.model.SessionSource;
import com.agentcat.sdk.modules.handles.HandleTags;
import com.agentcat.sdk.modules.handles.ParameterInjector;
import com.agentcat.sdk.modules.handles.SessionIdProvider;
import com.agentcat.sdk.modules.handles.SessionManager;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Ported from: src/tests/handles.test.ts
 *
 * <h3>API mapping (TypeScript → Java)</h3>
 * <ul>
 *   <li>{@code deriveSessionId(id, proj)} → {@link SessionIdProvider#deriveSessionId(String, String)}</li>
 *   <li>{@code deriveConversationSessionId(value, parts)} → {@link SessionIdProvider#deriveConversationSessionId}
 *       (vectors in {@code ConversationSessionIdTest})</li>
 *   <li>{@code resolveHandles(opts, req)} → {@link SessionManager#resolveHandles(Map, String, AgentCatOptions)}</li>
 *   <li>{@code buildHandleTags(res, version)} → {@link HandleTags#buildHandleTags(HandleResolution)}</li>
 * </ul>
 */
class HandlesTest {

    // ── Test helpers ──────────────────────────────────────────────────────────

    /**
     * Mirrors the TypeScript test-utils {@code sid()} helper:
     * returns a deterministic ses_ ID for the given label.
     */
    private static String sid(String label) {
        return SessionIdProvider.deriveSessionId(label, "test");
    }

    // ─────────────────────────────────────────────────────────────────────────
    // handle primitives
    // ─────────────────────────────────────────────────────────────────────────

    @Test
    void exposesNoHelperThatMintsOrValidatesARandomSessionId() {
        // ported from: "exposes no helper that mints or validates a random session id"
        for (java.lang.reflect.Method m : SessionIdProvider.class.getDeclaredMethods()) {
            assertNotEquals("newSessionId", m.getName());
            assertNotEquals("isValid", m.getName());
        }
    }

    @Test
    void derivesDeterministicSessionIds() {
        // ported from: "derives deterministic session ids from id+project"
        String a = SessionIdProvider.deriveSessionId("customer-abc", "proj_1");
        String b = SessionIdProvider.deriveSessionId("customer-abc", "proj_1");
        assertEquals(a, b);
        assertTrue(a.startsWith("ses_"));
    }

    @Test
    void differentProjectYieldsDifferentDerivedId() {
        // ported from: "different project yields a different derived id"
        assertNotEquals(
                SessionIdProvider.deriveSessionId("customer-abc", "proj_1"),
                SessionIdProvider.deriveSessionId("customer-abc", "proj_2")
        );
    }

    @Test
    void pinsGoldenDerivedValues() {
        // ported from: "pins derived session ids to their golden values"
        // Golden values from the TypeScript implementation.
        assertEquals("ses_2cOHEO0LYGADMzRvWTXXVbbgxgm",
                SessionIdProvider.deriveSessionId("customer-abc", "proj_1"));
    }

    @Test
    void doesNotTrimInputForDerive() {
        // ported from: "does not trim its input"
        assertNotEquals(
                SessionIdProvider.deriveSessionId(" x ", "p"),
                SessionIdProvider.deriveSessionId("x", "p")
        );
        assertEquals("ses_2c3yR5mYKQdLaXsJNgZH6erbfQK",
                SessionIdProvider.deriveSessionId(" x ", "p"));
        assertEquals("ses_2bw285VY9apdgUgTPXKFnT6P4G0",
                SessionIdProvider.deriveSessionId("x", "p"));
    }

    // ─────────────────────────────────────────────────────────────────────────
    // SessionManager.resolveHandles — prompted mode
    // ─────────────────────────────────────────────────────────────────────────

    private static HandleResolution resolve(Object sessionIdValue) {
        Map<String, Object> args = new LinkedHashMap<>();
        args.put(ParameterInjector.SESSION_ID_PARAM, sessionIdValue);
        return SessionManager.resolveHandles(args, "echo", new AgentCatOptions());
    }

    @Test
    void omittedWhenNothingSupplied() {
        // ported from: "nothing supplied: source omitted, no session key, never an agent"
        AgentCatOptions opts = new AgentCatOptions();
        opts.setEnableAgentTracking(true);
        HandleResolution res = SessionManager.resolveHandles(Map.of(), "echo", opts);
        assertEquals(SessionSource.OMITTED, res.getSessionSource());
        assertNull(res.getSessionKey());
        assertNull(res.getAgentId());
    }

    @Test
    void usesSuppliedHandlesTrimmed() {
        // ported from: "uses supplied handles, trimmed"
        AgentCatOptions opts = new AgentCatOptions();
        opts.setEnableAgentTracking(true);
        Map<String, Object> args = new LinkedHashMap<>();
        args.put(ParameterInjector.SESSION_ID_PARAM, "  fix-login-bug\n");
        args.put(ParameterInjector.AGENT_ID_PARAM, " opus-4.80-1m|claude-code|k3n9x ");
        HandleResolution res = SessionManager.resolveHandles(args, "echo", opts);
        assertEquals(SessionSource.SUPPLIED, res.getSessionSource());
        assertEquals("fix-login-bug", res.getSessionKey());
        // TS trims agent_id whitespace before storing — Java must match
        assertEquals("opus-4.80-1m|claude-code|k3n9x", res.getAgentId(),
                "agent_id must be trimmed of surrounding whitespace");
    }

    @Test
    void agentTrackingFalseResolvesNoAgentId() {
        // ported from: "enableAgentTracking:false resolves no agent id at all"
        AgentCatOptions opts = new AgentCatOptions();
        opts.setEnableAgentTracking(false);
        Map<String, Object> args = Map.of(ParameterInjector.AGENT_ID_PARAM, "agt_ignored");
        HandleResolution res = SessionManager.resolveHandles(args, "echo", opts);
        assertNull(res.getAgentId());
    }

    @Test
    void agentTrackingIsOffByDefault() {
        // ported from: "agent tracking is OFF by default"
        AgentCatOptions opts = new AgentCatOptions();
        Map<String, Object> args = Map.of(ParameterInjector.AGENT_ID_PARAM, "agt_ignored");
        HandleResolution res = SessionManager.resolveHandles(args, "echo", opts);
        assertEquals(SessionSource.OMITTED, res.getSessionSource());
        assertNull(res.getAgentId());
    }

    @Test
    void anyStringIsAConversationValue() {
        // ported from: "any value is a conversation value: hashed, never adopted, no shape required"
        for (String value : List.of("nope", "ses_2xF9kQm3rTvB8nLpYw7ZcHd4Ke1", "my-app-session-42",
                "restart", "start now", "starts", "star t", "x")) {
            HandleResolution res = resolve(value);
            assertEquals(SessionSource.SUPPLIED, res.getSessionSource(), value);
            assertEquals(value, res.getSessionKey(), value);
        }
    }

    @Test
    void aFiniteNumberCountsInItsDecimalStringForm() {
        // ported from: "a finite number counts, in its decimal string form"
        assertEquals("1766361600", resolve(1766361600).getSessionKey());
        assertEquals("1766361600", resolve(1766361600L).getSessionKey());
        assertEquals("1766361600", resolve(1766361600.0).getSessionKey());
        assertEquals("1.5", resolve(1.5).getSessionKey());
        assertEquals(SessionSource.SUPPLIED, resolve(0).getSessionSource());
    }

    @Test
    void nonFiniteNumbersAndOtherTypesCountAsAbsent() {
        // ported from: "other types count as absent"
        for (Object value : java.util.Arrays.asList(Double.NaN, Double.POSITIVE_INFINITY, true,
                List.of("a"), Map.of("a", "b"), null)) {
            HandleResolution res = resolve(value);
            assertEquals(SessionSource.OMITTED, res.getSessionSource(), String.valueOf(value));
            assertNull(res.getSessionKey());
        }
    }

    @Test
    void emptyAndBlankStringsCountAsAbsent() {
        for (String value : List.of("", "   ", "\t\n")) {
            assertEquals(SessionSource.OMITTED, resolve(value).getSessionSource(), "[" + value + "]");
        }
    }

    @Test
    void startSentinelResolvesLikeOmission() {
        // ported from: "start resolves exactly like omission: source omitted"
        HandleResolution res = resolve("start");
        assertEquals(SessionSource.OMITTED, res.getSessionSource());
        assertNull(res.getSessionKey());
    }

    @Test
    void startSentinelIsCaseInsensitiveAndWhitespaceTolerant() {
        // ported from: "start sentinel is case-insensitive and whitespace-tolerant"
        for (String value : List.of("START", "Start", "sTaRt", "  start  ")) {
            assertEquals(SessionSource.OMITTED, resolve(value).getSessionSource(),
                    "Expected OMITTED for sentinel: " + value);
        }
    }

    @Test
    void foreignToolNeverReadsTheValue() {
        // ported from: "a tool that declares its own session_id: source foreign, value not read"
        Map<String, Object> args = Map.of(ParameterInjector.SESSION_ID_PARAM, "start");
        HandleResolution res = SessionManager.resolveHandles(args, "echo", new AgentCatOptions(), false);
        assertEquals(SessionSource.FOREIGN, res.getSessionSource());
        assertNull(res.getSessionKey());
    }

    // ─────────────────────────────────────────────────────────────────────────
    // SessionManager — hook mode
    // ─────────────────────────────────────────────────────────────────────────

    @Test
    void hookModeReturnsHookSourceAndNoSessionKey() {
        // ported from: "returns a provisional resolution: source 'hook', hookMode on"
        AgentCatOptions opts = new AgentCatOptions();
        opts.setResolveSessionId((req, extra) -> CompletableFuture.completedFuture("customer-42"));
        HandleResolution res = SessionManager.resolveHandles(Map.of(), "echo", opts);
        assertEquals(SessionSource.HOOK_MODE, res.getSessionSource());
        assertNull(res.getSessionKey());
    }

    @Test
    void hookModeIgnoresAgentSuppliedSessionId() {
        // ported from: "ignores agent-supplied session_id — the hook wins"
        AgentCatOptions opts = new AgentCatOptions();
        opts.setResolveSessionId((req, extra) -> CompletableFuture.completedFuture("customer-42"));
        Map<String, Object> args = Map.of(ParameterInjector.SESSION_ID_PARAM, "agent-sent-value");
        HandleResolution res = SessionManager.resolveHandles(args, "echo", opts);
        assertEquals(SessionSource.HOOK_MODE, res.getSessionSource());
        assertNull(res.getSessionKey(), "the agent's value is never read in hook mode");
    }

    // ─────────────────────────────────────────────────────────────────────────
    // HandleTags.buildHandleTags
    // ─────────────────────────────────────────────────────────────────────────

    private static final String A = "opus-4.80-1m|claude-code|k3n9x";

    @Test
    void buildHandleTagsStampsSourcesAndProtocolVersion() {
        // ported from: "stamps sources, agent id, and protocol version"
        HandleResolution res = new HandleResolution(SessionSource.SUPPLIED, "fix-login-bug", A);
        Map<String, String> tags = HandleTags.buildHandleTags(res);
        assertEquals("supplied", tags.get(HandleTags.SESSION_ID_SOURCE_TAG));
        assertEquals("2", tags.get(HandleTags.SESSION_VERSION_TAG));
        assertEquals("fix-login-bug", tags.get(HandleTags.SESSION_KEY_TAG));
        assertEquals(A, tags.get(HandleTags.AGENT_ID_TAG));
        assertEquals("supplied", tags.get(HandleTags.AGENT_ID_SOURCE_TAG));
        assertNotNull(tags.get(HandleTags.PROTOCOL_VERSION_TAG));
    }

    @Test
    void buildHandleTagsClampsTheSessionKey() {
        // ported from: "stamps the raw conversation value as agentcat_session_key, clamped"
        HandleResolution res = new HandleResolution(SessionSource.SUPPLIED,
                "fix-login\nbug-\r" + "x".repeat(300), null);
        String key = HandleTags.buildHandleTags(res).get(HandleTags.SESSION_KEY_TAG);
        assertEquals(200, key.length());
        assertTrue(key.startsWith("fix-login bug- xxx"), key);
    }

    @Test
    void buildHandleTagsOmitsSessionKeyWhenNoValueWasSent() {
        // ported from: "omits agentcat_session_key when the agent sent no value"
        HandleResolution res = new HandleResolution(SessionSource.OMITTED, null, null);
        Map<String, String> tags = HandleTags.buildHandleTags(res);
        assertFalse(tags.containsKey(HandleTags.SESSION_KEY_TAG));
        assertEquals("omitted", tags.get(HandleTags.SESSION_ID_SOURCE_TAG));
    }

    @Test
    void buildHandleTagsMarksVersionForSuppliedAndOmitted() {
        // ported from: "marks the derived session logic with a version for source %s"
        for (SessionSource source : List.of(SessionSource.SUPPLIED, SessionSource.OMITTED)) {
            HandleResolution res = new HandleResolution(source, null, null);
            assertEquals("2", HandleTags.buildHandleTags(res).get(HandleTags.SESSION_VERSION_TAG), source.name());
        }
    }

    @Test
    void buildHandleTagsSendsNoVersionForHookOrForeign() {
        // ported from: "sends no session version for source %s"
        for (SessionSource source : List.of(SessionSource.HOOK_MODE, SessionSource.FOREIGN)) {
            HandleResolution res = new HandleResolution(source, null, null);
            Map<String, String> tags = HandleTags.buildHandleTags(res);
            assertFalse(tags.containsKey(HandleTags.SESSION_VERSION_TAG), source.name());
            assertEquals(source.wireValue(), tags.get(HandleTags.SESSION_ID_SOURCE_TAG));
        }
    }

    @Test
    void buildHandleTagsOmitsAgentKeysWhenAbsent() {
        // ported from: "omits agent and protocol keys when absent"
        // In Java, agent_id is null when not supplied; tags still contain protocol version.
        HandleResolution res = new HandleResolution(SessionSource.HOOK_MODE, null, null);
        Map<String, String> tags = HandleTags.buildHandleTags(res);
        assertEquals("hook", tags.get(HandleTags.SESSION_ID_SOURCE_TAG));
        assertFalse(tags.containsKey(HandleTags.AGENT_ID_TAG));
        assertFalse(tags.containsKey(HandleTags.AGENT_ID_SOURCE_TAG));
    }

    @Test
    void buildHandleTagsPassesNormalAgentIdThrough() {
        // ported from: "passes a normal agent_id through unchanged"
        HandleResolution res = new HandleResolution(SessionSource.SUPPLIED, "k", A);
        assertEquals(A, HandleTags.buildHandleTags(res).get(HandleTags.AGENT_ID_TAG));
    }
}
