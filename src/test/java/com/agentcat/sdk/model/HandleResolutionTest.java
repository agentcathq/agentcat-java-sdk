package com.agentcat.sdk.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HandleResolutionTest {

    @Test
    void fullConstructorAndGetters() {
        HandleResolution r = new HandleResolution(
                SessionSource.SUPPLIED, "fix-login-bug", "agent-x", "supplied");

        assertEquals("fix-login-bug",    r.getSessionKey());
        assertEquals(SessionSource.SUPPLIED, r.getSessionSource());
        assertEquals("agent-x",          r.getAgentId());
        assertEquals("supplied",          r.getAgentSource());
    }

    @Test
    void convenienceConstructorWithAgentId_setsAgentSourceToSupplied() {
        HandleResolution r = new HandleResolution(SessionSource.OMITTED, null, "agent-x");

        assertEquals("agent-x",  r.getAgentId());
        assertEquals("supplied", r.getAgentSource());
    }

    @Test
    void convenienceConstructorWithNullAgentId_setsAgentSourceToNull() {
        HandleResolution r = new HandleResolution(SessionSource.OMITTED, null, null);

        assertNull(r.getAgentId());
        assertNull(r.getAgentSource());
    }

    @Test
    void setters_updateAllFields() {
        HandleResolution r = new HandleResolution(SessionSource.OMITTED, null, null, null);

        r.setSessionKey("new-key");
        r.setSessionSource(SessionSource.SUPPLIED);
        r.setAgentSource("custom");

        assertEquals("new-key",           r.getSessionKey());
        assertEquals(SessionSource.SUPPLIED, r.getSessionSource());
        assertEquals("custom",             r.getAgentSource());
    }

    @Test
    void setAgentId_nonNull_setsAgentSourceToSupplied() {
        HandleResolution r = new HandleResolution(SessionSource.OMITTED, null, null, null);

        r.setAgentId("agent-y");

        assertEquals("agent-y",  r.getAgentId());
        assertEquals("supplied", r.getAgentSource());
    }

    @Test
    void setAgentId_null_clearsAgentSource() {
        HandleResolution r = new HandleResolution(SessionSource.OMITTED, null, "agent-x", "supplied");

        r.setAgentId(null);

        assertNull(r.getAgentId());
        assertNull(r.getAgentSource());
    }
}
