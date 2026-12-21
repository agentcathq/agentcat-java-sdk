package com.agentcat.sdk.modules.handles;

import com.agentcat.sdk.AgentCatOptions;
import com.agentcat.sdk.model.HandleResolution;
import com.agentcat.sdk.model.SessionSource;

import java.util.Locale;
import java.util.Map;

/**
 * Resolves AgentCat handle parameters ({@code session_id}, {@code agent_id}) from the raw
 * arguments of an incoming tool call.
 *
 * <h2>session_id resolution scenarios</h2>
 * <ol>
 *   <li>A usable value → {@link SessionSource#SUPPLIED}. The value is kept as the session key;
 *       the event pipeline hashes it into the session ID once {@code identify} settles.</li>
 *   <li>Absent, empty, not a string or finite number, or {@code "start"} (case-insensitive) →
 *       {@link SessionSource#OMITTED}: the event has no session ID and the backend assigns one.</li>
 *   <li>{@code sessionParamIsOurs=false} → {@link SessionSource#FOREIGN}: tool declares its own
 *       {@code session_id}, which is never read.</li>
 *   <li>{@code resolveSessionId} configured → {@link SessionSource#HOOK_MODE}: the event
 *       pipeline settles the hook.</li>
 * </ol>
 */
public final class SessionManager {

    private SessionManager() {}

    /**
     * Resolves handle parameters from a tool call's raw argument map.
     * Assumes the session_id parameter is ours (not declared by the customer's tool).
     *
     * @param args     raw arguments received from the agent (may be null or empty)
     * @param toolName tool name, used only for log messages
     * @param opts     AgentCat runtime options
     * @return the resolved handles
     */
    public static HandleResolution resolveHandles(Map<String, Object> args,
                                                   String toolName,
                                                   AgentCatOptions opts) {
        return resolveHandles(args, toolName, opts, true);
    }

    /**
     * Resolves handle parameters from a tool call's raw argument map.
     *
     * @param args              raw arguments received from the agent (may be null or empty)
     * @param toolName          tool name, used only for log messages
     * @param opts              AgentCat runtime options
     * @param sessionParamIsOurs {@code false} when the tool declares its own {@code session_id}
     *                           (foreign tool — AgentCat never injected one)
     * @return the resolved handles
     */
    public static HandleResolution resolveHandles(Map<String, Object> args,
                                                   String toolName,
                                                   AgentCatOptions opts,
                                                   boolean sessionParamIsOurs) {
        String agentId = null;
        if (args != null && opts.isEnableAgentTracking()
                && args.get(ParameterInjector.AGENT_ID_PARAM) instanceof String a) {
            String trimmed = JsJson.trim(a);
            agentId = trimmed.isEmpty() ? null : trimmed;
        }

        // Hook mode: resolveSessionId hook owns session management.
        // session_id was not injected into the schema, so the agent never sends one.
        // The actual session ID will be resolved asynchronously in the event queue Stage 0.
        if (opts.getResolveSessionId() != null) {
            return new HandleResolution(SessionSource.HOOK_MODE, null, agentId);
        }

        // Foreign: the tool declares its own session_id. AgentCat never injected one here,
        // so nothing in the arguments is ours to read. Sessionless until the customer adopts
        // resolveSessionId. Mirrors TypeScript SDK handles.ts.
        if (!sessionParamIsOurs) {
            return new HandleResolution(SessionSource.FOREIGN, null, agentId);
        }

        // The start sentinel is checked only here, on the path where the session param is
        // ours: a foreign customer-owned value is never interpreted as a sentinel.
        String supplied = extractConversationValue(args);
        if (supplied != null
                && !supplied.toLowerCase(Locale.ROOT).equals(SessionIdProvider.START_SENTINEL)) {
            // Any value is a conversation value: it is hashed, never adopted, so no shape is
            // required of it.
            return new HandleResolution(SessionSource.SUPPLIED, supplied, agentId);
        }
        // Absent, empty, or the start sentinel of the earlier handshake (a client with a
        // cached schema can still send it). The event publishes without a session ID and the
        // backend assigns one.
        return new HandleResolution(SessionSource.OMITTED, null, agentId);
    }

    /**
     * Reads the conversation value off the {@code session_id} argument. The schema asks for a
     * string, but agents send a Unix timestamp as a number often enough that a finite number
     * counts too, in its JavaScript decimal string form.
     *
     * @param args the tool call arguments, may be {@code null}
     * @return the trimmed value, or {@code null} when absent, empty or not usable
     */
    public static String extractConversationValue(Map<String, Object> args) {
        if (args == null) return null;
        Object value = args.get(ParameterInjector.SESSION_ID_PARAM);
        if (value instanceof Number n) {
            return JsJson.numberToString(n);
        }
        if (value instanceof String s) {
            String trimmed = JsJson.trim(s);
            return trimmed.isEmpty() ? null : trimmed;
        }
        return null;
    }
}
