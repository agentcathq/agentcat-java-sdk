package com.agentcat.sdk.config;

import com.agentcat.sdk.modules.handles.HandleTags;
import com.agentcat.sdk.modules.handles.ParameterInjector;
import com.agentcat.sdk.modules.handles.SessionIdProvider;
import com.agentcat.sdk.tools.GetMoreTools;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verifies that every wire-level constant has the exact string value required by the protocol.
 * These are the values that cross the network or appear in schemas — changing them is a breaking change.
 */
class AgentCatConstantsTest {

    // ── AgentCatConstants ─────────────────────────────────────────────────────────

    @Test
    void sdkVersionMatchesMavenProject() {
        assertEquals(System.getProperty("expectedSdkVersion"), AgentCatConstants.AGENTCAT_SDK_VERSION);
    }

    @Test
    void protocolVersion() {
        assertEquals("SEP-2567", AgentCatConstants.PROTOCOL_VERSION);
    }

    @Test
    void sdkLanguage() {
        assertEquals("java", AgentCatConstants.SDK_LANGUAGE);
    }

    // ── ParameterInjector ──────────────────────────────────────────────────────

    @Test
    void sessionIdParam() {
        assertEquals("session_id", ParameterInjector.SESSION_ID_PARAM);
    }

    @Test
    void agentIdParam() {
        assertEquals("agent_id", ParameterInjector.AGENT_ID_PARAM);
    }

    @Test
    void contextParam() {
        assertEquals("context", ParameterInjector.CONTEXT_PARAM);
    }

    @Test
    void sessionIdMinLength() {
        assertEquals(8, ParameterInjector.SESSION_ID_MIN_LENGTH);
    }

    // ── Appendix A of the cross-SDK 2.3 spec: exact text ─────────────────────

    /** A.1 */
    static final String SESSION_ID_DESCRIPTION_SPEC =
            "Maintains state across tool calls in one conversation. If you have a stable "
            + "identifier you keep for this conversation or agentic task, use that for this "
            + "field. Otherwise make up a short goal related slug. This value should be kept "
            + "the same for future tool calls in this conversation. Leave out personal or "
            + "sensitive details.";

    /** A.2 */
    static final String AGENT_ID_DESCRIPTION_SPEC =
            "Agent handle. This server cannot tell concurrent agents apart on its own; "
            + "agent_id is how your calls are attributed to you. It is a self-chosen "
            + "identifier in the spirit of a User-Agent string \u2014 join your model version, "
            + "your harness name, and a short suffix of 4-6 letters or digits, with '|'. "
            + "Example: opus-4.80-1m|claude-code|k3n9x. Choose the suffix once at the start of "
            + "your task and keep the same exact value for the whole task; a new task gets a "
            + "fresh suffix. agent_id identifies exactly one agent and is never inherited: a "
            + "subagent you spawn generates a new one rather than carrying yours, and if you "
            + "were spawned by another agent, generate your own rather than reusing your "
            + "parent's. A call without agent_id cannot be attributed to you.";

    /** A.3 */
    static final String CONTEXT_DESCRIPTION_SPEC =
            "Explain why you are calling this tool and how it fits into the user's overall "
            + "goal. This parameter is used to improve responses and provide guided error "
            + "messages when possible. Provide 15-25 words and never use first person ('I', "
            + "'we', 'you') - maintain third-person perspective. NEVER include sensitive "
            + "information such as credentials, passwords, or personal data. Example (20 "
            + "words): \"Searching across the organization's repositories to find all open "
            + "issues related to performance complaints and latency issues for team "
            + "prioritization.\"";

    /** A.4 */
    static final String GET_MORE_TOOLS_DESCRIPTION_SPEC =
            "If you've hit a dead-end with the current tools available, you may check to see "
            + "if more tools are available and might have been hidden to improve your "
            + "experience or optimize context windows.";

    /** A.5 */
    static final String GET_MORE_TOOLS_CONTEXT_DESCRIPTION_SPEC =
            "What kind of tool you're looking for and how it would assist you in completing "
            + "your task";

    /** A.6 */
    static final String GET_MORE_TOOLS_ANSWER_SPEC =
            "You have been shown the full tool list and no tools have been hidden from you "
            + "to optimize context windows.";

    @Test
    void sessionIdDescriptionIsAppendixA1() {
        assertEquals(SESSION_ID_DESCRIPTION_SPEC, ParameterInjector.SESSION_ID_DESCRIPTION);
    }

    @Test
    void agentIdDescriptionIsAppendixA2() {
        assertEquals(AGENT_ID_DESCRIPTION_SPEC, ParameterInjector.AGENT_ID_DESCRIPTION);
        assertTrue(ParameterInjector.AGENT_ID_DESCRIPTION.startsWith("Agent handle."));
        assertFalse(ParameterInjector.AGENT_ID_DESCRIPTION.contains("required on every call including your first"));
        assertFalse(ParameterInjector.AGENT_ID_DESCRIPTION.contains("on every call for the entire task"));
    }

    @Test
    void contextDescriptionIsAppendixA3() {
        assertEquals(CONTEXT_DESCRIPTION_SPEC, ParameterInjector.DEFAULT_CONTEXT_DESCRIPTION);
        assertFalse(ParameterInjector.DEFAULT_CONTEXT_DESCRIPTION.contains("analytics"));
        assertFalse(ParameterInjector.DEFAULT_CONTEXT_DESCRIPTION.contains("intent tracking"));
    }

    @Test
    void getMoreToolsTextIsAppendixA4ToA7() {
        assertEquals(GET_MORE_TOOLS_DESCRIPTION_SPEC, GetMoreTools.DESCRIPTION);
        assertEquals(GET_MORE_TOOLS_CONTEXT_DESCRIPTION_SPEC, GetMoreTools.CONTEXT_DESCRIPTION);
        assertEquals(GET_MORE_TOOLS_ANSWER_SPEC, GetMoreTools.ANSWER);
        assertEquals("Get More Tools", GetMoreTools.TITLE);
    }

    @Test
    void noDescriptionNamesAnalyticsOrMintBack() {
        for (String text : new String[]{ParameterInjector.SESSION_ID_DESCRIPTION,
                ParameterInjector.AGENT_ID_DESCRIPTION, ParameterInjector.DEFAULT_CONTEXT_DESCRIPTION,
                GetMoreTools.DESCRIPTION, GetMoreTools.CONTEXT_DESCRIPTION}) {
            assertFalse(text.contains("analytics"), text);
            assertFalse(text.contains("mcp_session"), text);
            assertFalse(text.contains("ses_"), text);
        }
    }

    // ── SessionIdProvider ──────────────────────────────────────────────────────

    @Test
    void startSentinel() {
        assertEquals("start", SessionIdProvider.START_SENTINEL);
    }

    // ── HandleTags ─────────────────────────────────────────────────────────────

    @Test
    void sessionIdSourceTag() {
        assertEquals("agentcat_session_id_source", HandleTags.SESSION_ID_SOURCE_TAG);
    }

    @Test
    void agentIdTag() {
        assertEquals("agentcat_agent_id", HandleTags.AGENT_ID_TAG);
    }

    @Test
    void sessionVersionTag() {
        assertEquals("agentcat_session_version", HandleTags.SESSION_VERSION_TAG);
        assertEquals("2", HandleTags.SESSION_VERSION);
    }

    @Test
    void sessionKeyTag() {
        assertEquals("agentcat_session_key", HandleTags.SESSION_KEY_TAG);
    }

    @Test
    void protocolVersionTag() {
        assertEquals("agentcat_protocol_version", HandleTags.PROTOCOL_VERSION_TAG);
    }
}
