package com.agentcat.sdk.ported;

import com.agentcat.sdk.config.AgentCatConstants;
import com.agentcat.sdk.modules.handles.HandleTags;
import com.agentcat.sdk.modules.handles.ParameterInjector;
import com.agentcat.sdk.modules.handles.SessionIdProvider;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Ported from: src/tests/constants.test.ts
 *
 * TypeScript constants → Java equivalents:
 * <ul>
 *   <li>{@code AGENTCAT_CUSTOM_EVENT_TYPE} → TODO: missing in Java SDK</li>
 *   <li>{@code AGENTCAT_SOURCE} → TODO: missing in Java SDK</li>
 *   <li>{@code DIAGNOSTICS_SCOPE_NAME} → TODO: missing in Java SDK</li>
 *   <li>{@code SESSION_ID_MIN_LENGTH} → {@link ParameterInjector#SESSION_ID_MIN_LENGTH}</li>
 *   <li>{@code AGENTCAT_TAG_SESSION_VERSION} / {@code AGENTCAT_SESSION_VERSION} →
 *       {@link HandleTags#SESSION_VERSION_TAG} / {@link HandleTags#SESSION_VERSION}</li>
 *   <li>{@code AGENTCAT_TAG_SESSION_KEY} → {@link HandleTags#SESSION_KEY_TAG}</li>
 *   <li>{@code SESSION_START_SENTINEL} → {@link SessionIdProvider#START_SENTINEL}</li>
 *   <li>{@code PROTOCOL_VERSION} → {@link AgentCatConstants#PROTOCOL_VERSION}</li>
 * </ul>
 */
class ConstantsTest {

    // ─────────────────────────────────────────────────────────────────────────
    // brand constants (wire literals)
    // ─────────────────────────────────────────────────────────────────────────

    // ─────────────────────────────────────────────────────────────────────────
    // session_id value-contract constants
    // ─────────────────────────────────────────────────────────────────────────

    @Test
    void startSentinelIsLowercaseStart() {
        // ported from: pins SESSION_START_SENTINEL
        assertEquals("start", SessionIdProvider.START_SENTINEL);
    }

    @Test
    void sessionIdMinLengthIsEight() {
        // ported from: "pins the session_id value-contract constants"
        assertEquals(8, ParameterInjector.SESSION_ID_MIN_LENGTH);
    }

    @Test
    void sessionVersionConstants() {
        assertEquals("agentcat_session_version", HandleTags.SESSION_VERSION_TAG);
        assertEquals("2", HandleTags.SESSION_VERSION);
        assertEquals("agentcat_session_key", HandleTags.SESSION_KEY_TAG);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // handle param tag names
    // ─────────────────────────────────────────────────────────────────────────

    @Test
    void sessionIdSourceTagHasCorrectValue() {
        assertEquals("agentcat_session_id_source", HandleTags.SESSION_ID_SOURCE_TAG);
    }

    @Test
    void agentIdTagHasCorrectValue() {
        assertEquals("agentcat_agent_id", HandleTags.AGENT_ID_TAG);
    }

    @Test
    void agentIdSourceTagHasCorrectValue() {
        assertEquals("agentcat_agent_id_source", HandleTags.AGENT_ID_SOURCE_TAG);
    }

    @Test
    void protocolVersionTagHasCorrectValue() {
        assertEquals("agentcat_protocol_version", HandleTags.PROTOCOL_VERSION_TAG);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // AgentCatConstants constants
    // ─────────────────────────────────────────────────────────────────────────

}
