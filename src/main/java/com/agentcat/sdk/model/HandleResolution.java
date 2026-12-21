package com.agentcat.sdk.model;


/**
 * Result of resolving the AgentCat handle parameters for a single tool call.
 *
 * <p>The resolution carries no session ID: the session ID is a hash that includes the actor,
 * and the {@code identify} hook settles only in the background event pipeline, so the
 * pipeline derives it there from {@link #getSessionKey()}.
 */
public class HandleResolution {

    private SessionSource sessionSource;
    /**
     * The conversation value that the agent sent as {@code session_id}, trimmed, before
     * hashing. Set only when the source is {@link SessionSource#SUPPLIED}.
     */
    private String sessionKey;
    private String agentId;
    /** {@code "supplied"} when the agent provided an {@code agent_id}; {@code null} otherwise. */
    private String agentSource;

    public HandleResolution(SessionSource sessionSource, String sessionKey,
                            String agentId, String agentSource) {
        this.sessionSource = sessionSource;
        this.sessionKey    = sessionKey;
        this.agentId       = agentId;
        this.agentSource   = agentSource;
    }

    /** Convenience constructor — the agent source follows the agent ID. */
    public HandleResolution(SessionSource sessionSource, String sessionKey, String agentId) {
        this(sessionSource, sessionKey, agentId, agentId != null ? "supplied" : null);
    }

    public SessionSource getSessionSource() {
        return sessionSource;
    }

    public void setSessionSource(SessionSource sessionSource) {
        this.sessionSource = sessionSource;
    }

    /** The conversation value the agent sent, before hashing; {@code null} unless supplied. */
    public String getSessionKey() {
        return sessionKey;
    }

    public void setSessionKey(String sessionKey) {
        this.sessionKey = sessionKey;
    }

    public String getAgentId() {
        return agentId;
    }

    /** Sets the agent ID and automatically updates {@code agentSource} to {@code "supplied"} (or {@code null}). */
    public void setAgentId(String agentId) {
        this.agentId = agentId;
        this.agentSource = agentId != null ? "supplied" : null;
    }

    public String getAgentSource() {
        return agentSource;
    }

    public void setAgentSource(String agentSource) {
        this.agentSource = agentSource;
    }
}
