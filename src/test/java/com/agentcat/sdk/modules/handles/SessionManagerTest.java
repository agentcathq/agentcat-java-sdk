package com.agentcat.sdk.modules.handles;

import com.agentcat.sdk.AgentCatOptions;
import com.agentcat.sdk.model.HandleResolution;
import com.agentcat.sdk.model.SessionSource;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for {@link SessionManager#resolveHandles}.
 */
class SessionManagerTest {

    private static AgentCatOptions defaultOpts() {
        return new AgentCatOptions();
    }

    private static HandleResolution resolve(Object value) {
        Map<String, Object> args = new HashMap<>();
        args.put("session_id", value);
        return SessionManager.resolveHandles(args, "tool", defaultOpts());
    }

    // ── No args / absent session_id → OMITTED ───────────────────────────────────

    @Test
    void nullArgsIsOmitted() {
        HandleResolution r = SessionManager.resolveHandles(null, "tool", defaultOpts());
        assertEquals(SessionSource.OMITTED, r.getSessionSource());
        assertNull(r.getSessionKey());
    }

    @Test
    void emptyArgsIsOmitted() {
        HandleResolution r = SessionManager.resolveHandles(Map.of(), "tool", defaultOpts());
        assertEquals(SessionSource.OMITTED, r.getSessionSource());
    }

    @Test
    void startSentinelInAnyCaseIsOmitted() {
        for (String v : java.util.List.of("start", "START", "sTaRt", "Start")) {
            HandleResolution r = resolve(v);
            assertEquals(SessionSource.OMITTED, r.getSessionSource(), v);
            assertNull(r.getSessionKey(), v);
        }
    }

    @Test
    void startWithSurroundingWhitespaceIsOmitted() {
        // The value is trimmed with JavaScript's trim rules before the sentinel check.
        assertEquals(SessionSource.OMITTED, resolve("  start  ").getSessionSource());
        assertEquals(SessionSource.OMITTED, resolve("\u00a0start\u2028").getSessionSource());
    }

    @Test
    void emptyOrWhitespaceStringIsOmitted() {
        for (String v : java.util.List.of("", " ", "\t", "\u3000\ufeff")) {
            assertEquals(SessionSource.OMITTED, resolve(v).getSessionSource(), "[" + v + "]");
        }
    }

    @Test
    void nonStringNonNumberIsOmitted() {
        assertEquals(SessionSource.OMITTED, resolve(true).getSessionSource());
        assertEquals(SessionSource.OMITTED, resolve(java.util.List.of("x")).getSessionSource());
        assertEquals(SessionSource.OMITTED, resolve(Map.of("k", "v")).getSessionSource());
        assertEquals(SessionSource.OMITTED, resolve(Double.NaN).getSessionSource());
        assertEquals(SessionSource.OMITTED, resolve(Double.NEGATIVE_INFINITY).getSessionSource());
    }

    // ── Any other value → SUPPLIED, kept as the session key ──────────────────────

    @Test
    void anyStringYieldsSuppliedWithTrimmedKey() {
        assertEquals("nope", resolve("nope").getSessionKey());
        assertEquals("ses_" + "a".repeat(27), resolve("ses_" + "a".repeat(27)).getSessionKey());
        assertEquals("fix login bug", resolve("  fix login bug\n").getSessionKey());
        assertEquals("restart", resolve("restart").getSessionKey());
        assertEquals(SessionSource.SUPPLIED, resolve("x").getSessionSource());
    }

    @Test
    void finiteNumberYieldsSuppliedWithJsDecimalString() {
        assertEquals("42", resolve(42).getSessionKey());
        assertEquals("42", resolve(42.0).getSessionKey());
        assertEquals("-7", resolve(-7L).getSessionKey());
        assertEquals("0", resolve(-0.0).getSessionKey());
        assertEquals("0.1", resolve(0.1).getSessionKey());
        assertEquals("1e+21", resolve(1e21).getSessionKey());
        assertEquals("123456789012345680000", resolve(1.2345678901234568e20).getSessionKey());
        assertEquals("1e-7", resolve(1e-7).getSessionKey());
        assertEquals(SessionSource.SUPPLIED, resolve(42).getSessionSource());
    }

    @Test
    void secretTokenIsNotEchoedByToString() {
        String secret = "sk_live_secret_token";
        HandleResolution r = resolve(secret);
        assertEquals(SessionSource.SUPPLIED, r.getSessionSource());
        assertFalse(r.toString().contains(secret),
                "the value must not appear in HandleResolution.toString()");
    }

    @Test
    void extractConversationValueMatchesResolution() {
        Map<String, Object> args = new HashMap<>();
        args.put("session_id", "  abc  ");
        assertEquals("abc", SessionManager.extractConversationValue(args));
        assertNull(SessionManager.extractConversationValue(Map.of()));
        assertNull(SessionManager.extractConversationValue(null));
    }

    // ── agent_id resolution ───────────────────────────────────────────────────────

    @Test
    void agentIdIgnoredWhenEnableAgentTrackingFalse() {
        AgentCatOptions opts = new AgentCatOptions();
        opts.setEnableAgentTracking(false);
        Map<String, Object> args = Map.of("agent_id", "my-agent");
        HandleResolution r = SessionManager.resolveHandles(args, "tool", opts);
        assertNull(r.getAgentId(), "agent_id must be null when enableAgentTracking=false");
    }

    @Test
    void agentIdResolvedWhenEnableAgentTrackingTrue() {
        AgentCatOptions opts = new AgentCatOptions();
        opts.setEnableAgentTracking(true);
        Map<String, Object> args = new HashMap<>();
        args.put("session_id", "start");
        args.put("agent_id", "my-agent");
        HandleResolution r = SessionManager.resolveHandles(args, "tool", opts);
        assertEquals("my-agent", r.getAgentId());
    }

    // ── Hook mode ─────────────────────────────────────────────────────────────────

    @Test
    void resolveSessionIdHookYieldsHookMode() {
        AgentCatOptions opts = new AgentCatOptions();
        opts.setResolveSessionId((req, extra) -> CompletableFuture.completedFuture("user-123"));
        HandleResolution r = SessionManager.resolveHandles(Map.of(), "tool", opts);
        assertEquals(SessionSource.HOOK_MODE, r.getSessionSource());
    }

    @Test
    void hookModeHasNoSessionKey() {
        AgentCatOptions opts = new AgentCatOptions();
        opts.setResolveSessionId((req, extra) -> CompletableFuture.completedFuture("user-123"));
        HandleResolution r = SessionManager.resolveHandles(Map.of("session_id", "agent-value"), "tool", opts);
        assertNull(r.getSessionKey(), "HOOK_MODE never reads the agent's value");
    }

    @Test
    void hookModeStillResolvesAgentIdWhenEnabled() {
        AgentCatOptions opts = new AgentCatOptions();
        opts.setResolveSessionId((req, extra) -> CompletableFuture.completedFuture("user-123"));
        opts.setEnableAgentTracking(true);
        Map<String, Object> args = new HashMap<>();
        args.put("agent_id", "agent-007");
        HandleResolution r = SessionManager.resolveHandles(args, "tool", opts);
        assertEquals(SessionSource.HOOK_MODE, r.getSessionSource());
        assertEquals("agent-007", r.getAgentId());
    }
}
