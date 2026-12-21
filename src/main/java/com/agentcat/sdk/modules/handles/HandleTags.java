package com.agentcat.sdk.modules.handles;

import com.agentcat.sdk.config.AgentCatConstants;
import com.agentcat.sdk.model.HandleResolution;
import com.agentcat.sdk.model.SessionSource;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Builds the set of SDK-internal event tags derived from resolved handle parameters.
 *
 * <p>These tags are stamped on every analytics event and bypass the 50-entry customer
 * tag limit. They are always added last, overriding any customer tag with the same key.
 *
 * <h2>Tags produced</h2>
 * <ul>
 *   <li>{@code agentcat_session_id_source} — how the session was obtained:
 *       {@code "supplied"}, {@code "omitted"}, {@code "hook"}, or {@code "foreign"}.</li>
 *   <li>{@code agentcat_session_version} — {@code "2"} when the source is {@code "supplied"}
 *       or {@code "omitted"}: the event follows the derived (one-step) session logic.</li>
 *   <li>{@code agentcat_session_key} — the value the agent sent as {@code session_id}, before
 *       hashing, when the source is {@code "supplied"}. Line breaks become spaces; at most 200
 *       characters.</li>
 *   <li>{@code agentcat_agent_id} — the agent ID string, when the agent supplied one.</li>
 *   <li>{@code agentcat_agent_id_source} — {@code "supplied"} when the agent provided an ID.</li>
 *   <li>{@code agentcat_protocol_version} — SEP version string (e.g. {@code "SEP-2567"}).</li>
 * </ul>
 */
public final class HandleTags {

    /** How the session was obtained: {@code "supplied"}, {@code "omitted"}, {@code "hook"}, or {@code "foreign"}. */
    public static final String SESSION_ID_SOURCE_TAG = "agentcat_session_id_source";
    /** Marks events whose session ID follows the derived (one-step) session logic. */
    public static final String SESSION_VERSION_TAG   = "agentcat_session_version";
    /** The value of {@link #SESSION_VERSION_TAG}. */
    public static final String SESSION_VERSION       = "2";
    /** The raw conversation value the agent sent (before hashing), clamped. */
    public static final String SESSION_KEY_TAG       = "agentcat_session_key";
    /** Longest {@link #SESSION_KEY_TAG} value, in characters (UTF-16 units, as in TypeScript). */
    public static final int    SESSION_KEY_MAX_LENGTH = 200;
    /** The agent-supplied {@code agent_id} value, present only when the agent provided one. */
    public static final String AGENT_ID_TAG          = "agentcat_agent_id";
    /** {@code "supplied"} when the agent provided an agent ID; absent otherwise. */
    public static final String AGENT_ID_SOURCE_TAG   = "agentcat_agent_id_source";
    /** SEP version string (e.g. {@code "SEP-2567"}) stamped on every event. */
    public static final String PROTOCOL_VERSION_TAG  = "agentcat_protocol_version";

    private HandleTags() {}

    /**
     * Returns a map of SDK handle tags for {@code handles}.
     * The returned map is mutable and non-null.
     */
    public static Map<String, String> buildHandleTags(HandleResolution handles) {
        Map<String, String> tags = new LinkedHashMap<>();

        // Session ID source
        SessionSource source = handles.getSessionSource();
        tags.put(SESSION_ID_SOURCE_TAG, source.wireValue());
        if (source == SessionSource.SUPPLIED || source == SessionSource.OMITTED) {
            tags.put(SESSION_VERSION_TAG, SESSION_VERSION);
        }
        if (handles.getSessionKey() != null) {
            tags.put(SESSION_KEY_TAG, clampTagValue(handles.getSessionKey()));
        }

        // Agent ID (when supplied)
        if (handles.getAgentId() != null) {
            // SDK tags bypass tag validation, so the tag copy is clamped like the session key.
            // The handle itself stays verbatim.
            tags.put(AGENT_ID_TAG, clampTagValue(handles.getAgentId()));
        }
        if (handles.getAgentSource() != null) {
            tags.put(AGENT_ID_SOURCE_TAG, handles.getAgentSource());
        }

        // Protocol version
        tags.put(PROTOCOL_VERSION_TAG, AgentCatConstants.PROTOCOL_VERSION);

        return tags;
    }

    /**
     * The tag copy of a handle ({@code agentcat_session_key}, {@code agentcat_agent_id}): SDK
     * tags bypass tag validation, so line breaks become spaces and the value is cut to
     * {@value #SESSION_KEY_MAX_LENGTH} characters, as in the TypeScript SDK.
     */
    static String clampTagValue(String key) {
        String oneLine = key.replace('\r', ' ').replace('\n', ' ');
        return oneLine.length() > SESSION_KEY_MAX_LENGTH
                ? oneLine.substring(0, SESSION_KEY_MAX_LENGTH) : oneLine;
    }
}
