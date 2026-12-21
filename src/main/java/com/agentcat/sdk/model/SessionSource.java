package com.agentcat.sdk.model;

/**
 * Describes how the {@code session_id} for a given tool call was resolved. Sent on every
 * tool-call event as the tag {@code agentcat_session_id_source} ({@link #wireValue()}).
 *
 * <p>The SDK never creates a random session ID: the earlier values {@code minted} and
 * {@code invalid} no longer exist.
 */
public enum SessionSource {

    /**
     * The agent sent a usable conversation value. The session ID is a hash of that value, the
     * project, the identified actor and the UTC date of the event.
     */
    SUPPLIED("supplied"),

    /**
     * No usable value: {@code session_id} was absent, empty, not a string or number, or the
     * word {@code start} of the earlier handshake. In hook mode, the hook returned nothing,
     * threw or timed out. The event has no session ID and the AgentCat backend assigns the
     * session.
     */
    OMITTED("omitted"),

    /**
     * The tool declares its own {@code session_id} parameter — AgentCat never injected one,
     * so nothing in the arguments is ours to read. Sessionless until the customer adopts
     * {@code resolveSessionId}. Mirrors TypeScript SDK's {@code "foreign"} source.
     */
    FOREIGN("foreign"),

    /**
     * The {@code resolveSessionId} hook is configured — session ownership belongs to the
     * customer. The {@code session_id} parameter is not injected into schemas. The actual
     * session ID is resolved asynchronously in the event queue's Stage 0.
     */
    HOOK_MODE("hook");

    private final String wireValue;

    SessionSource(String wireValue) {
        this.wireValue = wireValue;
    }

    /** The value of the {@code agentcat_session_id_source} tag. */
    public String wireValue() {
        return wireValue;
    }
}
