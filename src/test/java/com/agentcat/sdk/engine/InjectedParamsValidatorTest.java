package com.agentcat.sdk.engine;

import com.agentcat.sdk.AgentCatOptions;
import com.agentcat.sdk.modules.handles.ParameterInjector;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class InjectedParamsValidatorTest {

    private static Map<String, Object> injectedSchema() {
        McpSchema.Tool tool = McpSchema.Tool.builder("t")
                .inputSchema(Map.of("type", "object",
                        "properties", Map.of("q", Map.of("type", "string")),
                        "required", List.of("q")))
                .build();
        return ParameterInjector.injectParams(tool, new AgentCatOptions().setEnableAgentTracking(true))
                .inputSchema();
    }

    @Test
    void dropsInjectedPropertiesFromSchemaRequiredAndArguments() {
        Object[] out = InjectedParamsValidator.withoutInjected(injectedSchema(),
                Map.of("q", "x", "session_id", 7, "agent_id", "a", "context", "c"));
        assertNotNull(out);
        @SuppressWarnings("unchecked")
        Map<String, Object> schema = (Map<String, Object>) out[0];
        assertEquals(Map.of("q", Map.of("type", "string")), schema.get("properties"));
        assertEquals(List.of("q"), schema.get("required"));
        assertEquals(Map.of("q", "x"), out[1]);
    }

    @Test
    void leavesSchemasWithoutInjectedPropertiesAlone() {
        // A customer-declared session_id (same shape, plain map) is the customer's: still validated.
        Map<String, Object> customer = Map.of("type", "object",
                "properties", Map.of("session_id", Map.of("type", "string", "minLength", 8)),
                "required", List.of("session_id"));
        assertNull(InjectedParamsValidator.withoutInjected(customer, Map.of("session_id", "abc")));
        assertNull(InjectedParamsValidator.withoutInjected(Map.of("type", "object"), Map.of()));
    }

    @Test
    void installIgnoresServersWithoutAValidatorField() {
        assertDoesNotThrow(() -> InjectedParamsValidator.install(new Object()));
        assertDoesNotThrow(() -> InjectedParamsValidator.install(null));
    }

    @Test
    void listedInjectedPropertiesStillEqualPlainMaps() {
        @SuppressWarnings("unchecked")
        Map<String, Object> sessionId = (Map<String, Object>)
                ((Map<String, Object>) injectedSchema().get("properties")).get("session_id");
        assertEquals(Map.of("type", "string", "minLength", 8,
                "description", ParameterInjector.SESSION_ID_DESCRIPTION), sessionId);
    }
}
