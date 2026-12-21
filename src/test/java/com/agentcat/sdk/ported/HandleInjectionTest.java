package com.agentcat.sdk.ported;

import com.agentcat.sdk.AgentCatOptions;
import com.agentcat.sdk.engine.InjectedParamsRegistry;
import com.agentcat.sdk.modules.handles.ParameterInjector;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link ParameterInjector#injectParams} — ported from TypeScript
 * {@code handle-injection.test.ts}.
 *
 * <p>The injected {@code session_id} property has {@code minLength} 8 and no {@code pattern},
 * and injection never changes a tool's {@code outputSchema}: the SDK adds nothing to tool
 * results, so there is nothing for an output schema to declare.
 */
class HandleInjectionTest {

    // ── Helpers ───────────────────────────────────────────────────────────────

    /** Session and agent tracking on. */
    private static AgentCatOptions normalOpts() {
        return new AgentCatOptions().setEnableAgentTracking(true);
    }

    /** Hook mode: resolveSessionId hook set → session_id NOT injected into schema. */
    private static AgentCatOptions hookModeOpts() {
        return new AgentCatOptions()
                .setEnableAgentTracking(true)
                .setResolveSessionId((req, extra) -> CompletableFuture.completedFuture("user-123"));
    }

    private static McpSchema.Tool structuredTool(String name, Map<String, Object> outputSchema) {
        Map<String, Object> inputSchema = Map.of(
                "type", "object",
                "properties", Map.of("query", Map.of("type", "string")),
                "required", List.of("query")
        );
        return McpSchema.Tool.builder(name, inputSchema)
                .outputSchema(outputSchema)
                .build();
    }

    private static Map<String, Object> objectOutputSchema() {
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("count", Map.of("type", "number"));
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", props);
        schema.put("required", List.of("count"));
        schema.put("additionalProperties", false);
        return schema;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> inputProp(McpSchema.Tool tool, String name) {
        Map<String, Object> props = (Map<String, Object>) tool.inputSchema().get("properties");
        return (Map<String, Object>) props.get(name);
    }

    // ── session_id property ──────────────────────────────────────────────────

    @Test
    void sessionIdPropertyHasMinLengthAndNoPattern() {
        McpSchema.Tool result = ParameterInjector.injectParams(
                structuredTool("t", objectOutputSchema()), normalOpts());
        Map<String, Object> sessionId = inputProp(result, ParameterInjector.SESSION_ID_PARAM);
        assertEquals(List.of("type", "minLength", "description"), List.copyOf(sessionId.keySet()));
        assertEquals("string", sessionId.get("type"));
        assertEquals(8, sessionId.get("minLength"));
        assertEquals(ParameterInjector.SESSION_ID_DESCRIPTION, sessionId.get("description"));
        assertFalse(sessionId.containsKey("pattern"));
    }

    @Test
    void sessionIdAndAgentIdStayRequired() {
        McpSchema.Tool result = ParameterInjector.injectParams(
                structuredTool("t", objectOutputSchema()), normalOpts());
        @SuppressWarnings("unchecked")
        List<String> required = (List<String>) result.inputSchema().get("required");
        assertTrue(required.containsAll(List.of("query", "session_id", "agent_id")), required.toString());
        assertEquals(ParameterInjector.AGENT_ID_DESCRIPTION,
                inputProp(result, ParameterInjector.AGENT_ID_PARAM).get("description"));
    }

    // ── outputSchema is never changed ────────────────────────────────────────

    @Test
    void plainObjectOutputSchemaIsUnchanged() {
        McpSchema.Tool result = ParameterInjector.injectParams(
                structuredTool("t", objectOutputSchema()), normalOpts(), new InjectedParamsRegistry());
        assertEquals(objectOutputSchema(), result.outputSchema());
        @SuppressWarnings("unchecked")
        Map<String, Object> props = (Map<String, Object>) result.outputSchema().get("properties");
        assertFalse(props.containsKey("mcp_session"), "no mcp_session in outputSchema");
    }

    @Test
    void outputSchemaIsUnchangedInHookMode() {
        McpSchema.Tool result = ParameterInjector.injectParams(
                structuredTool("t", objectOutputSchema()), hookModeOpts());
        assertEquals(objectOutputSchema(), result.outputSchema());
    }

    @Test
    void complexOutputSchemaIsUnchanged() {
        Map<String, Object> oneOf = Map.of("oneOf", List.of(
                Map.of("type", "object", "properties", Map.of("a", Map.of("type", "string")))));
        McpSchema.Tool result = ParameterInjector.injectParams(structuredTool("t", oneOf), normalOpts());
        assertEquals(oneOf, result.outputSchema());
    }

    @Test
    void customerOwnedMcpSessionOutputPropertyIsUnchanged() {
        Map<String, Object> outputSchema = objectOutputSchema();
        @SuppressWarnings("unchecked")
        Map<String, Object> props = (Map<String, Object>) outputSchema.get("properties");
        props.put("mcp_session", Map.of("type", "string"));
        McpSchema.Tool result = ParameterInjector.injectParams(structuredTool("t", outputSchema), normalOpts());
        assertEquals(outputSchema, result.outputSchema());
    }

    @Test
    void noOutputSchemaStaysAbsent() {
        McpSchema.Tool tool = McpSchema.Tool.builder("t",
                Map.of("type", "object", "properties", Map.of())).build();
        McpSchema.Tool result = ParameterInjector.injectParams(tool, normalOpts());
        assertNull(result.outputSchema());
    }
}
