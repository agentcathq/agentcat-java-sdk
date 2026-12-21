package com.agentcat.sdk.modules.handles;

import java.util.LinkedHashMap;

/**
 * The JSON Schema of a parameter that AgentCat injected ({@code session_id}, {@code agent_id},
 * {@code context}). It is an ordinary ordered map, so it lists and serializes like any other
 * property; the type marks it so that the server's input validation can skip AgentCat's
 * parameters and still check the customer's own (see
 * {@link com.agentcat.sdk.engine.InjectedParamsValidator}).
 */
public final class InjectedProperty extends LinkedHashMap<String, Object> {

    private static final long serialVersionUID = 1L;

    InjectedProperty() {
        super();
    }
}
