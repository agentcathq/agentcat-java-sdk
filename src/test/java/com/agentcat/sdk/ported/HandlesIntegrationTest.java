package com.agentcat.sdk.ported;

import com.agentcat.api.model.PublishEventRequest;
import com.agentcat.sdk.AgentCat;
import com.agentcat.sdk.AgentCatOptions;
import com.agentcat.sdk.integration.EventCapture;
import com.agentcat.sdk.integration.McpTestContext;
import com.agentcat.sdk.integration.TestUtils;
import com.agentcat.sdk.modules.handles.ParameterInjector;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.server.transport.HttpServletStreamableServerTransportProvider;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Ported from: src/tests/handles-integration.test.ts
 *
 * Integration tests for session handle injection, stripping, and session derivation
 * on a real low-level MCP server over HTTP (Jetty + McpTestContext).
 */
class HandlesIntegrationTest {

    private EventCapture capture;

    @BeforeEach
    void startCapture() throws Exception {
        capture = new EventCapture();
        capture.start();
    }

    @AfterEach
    void stopCapture() throws Exception {
        capture.stop();
    }

    // ── Helper ────────────────────────────────────────────────────────────────

    /**
     * Builds an echo server with AgentCat.track() applied, wrapped in McpTestContext.
     * enableAgentTracking defaults to true to match the TS setupLowLevel() helper.
     */
    private record Setup(McpTestContext ctx, List<Map<String, Object>> receivedArgs) {}

    private Setup setupEcho(AgentCatOptions opts) throws Exception {
        var transport = HttpServletStreamableServerTransportProvider.builder().build();
        List<Map<String, Object>> receivedArgs = new CopyOnWriteArrayList<>();

        McpSyncServer server = McpServer.sync(transport)
                .serverInfo("low-level test server", "1.0")
                .validateToolInputs(false)
                .toolCall(
                        McpSchema.Tool.builder("echo")
                                .description("echoes text")
                                .inputSchema(McpSchema.JsonSchema.builder()
                                        .type("object")
                                        .properties(Map.of("text", Map.of("type", "string")))
                                        .required(List.of("text"))
                                        .build())
                                .build(),
                        (exchange, req) -> {
                            receivedArgs.add(req.arguments());
                            Object text = req.arguments().get("text");
                            if ("explode".equals(text)) {
                                return McpSchema.CallToolResult.builder()
                                        .isError(true)
                                        .addTextContent("boom")
                                        .build();
                            }
                            return McpSchema.CallToolResult.builder()
                                    .addTextContent("echo: " + text)
                                    .build();
                        })
                .build();

        AgentCat.track(server, "proj_test", opts);
        return new Setup(McpTestContext.start(transport, server), receivedArgs);
    }

    private AgentCatOptions withAgentTracking() {
        AgentCatOptions opts = new AgentCatOptions();
        opts.setEnableAgentTracking(true);
        return opts;
    }

    // ── Tests ─────────────────────────────────────────────────────────────────

    @Test
    void injectsSessionIdAndAgentIdIntoToolListing() throws Exception {
        try (McpTestContext ctx = setupEcho(withAgentTracking()).ctx()) {
            McpSchema.ListToolsResult result = ctx.client().listTools();
            McpSchema.Tool echo = result.tools().stream()
                    .filter(t -> "echo".equals(t.name()))
                    .findFirst().orElseThrow();

            @SuppressWarnings("unchecked")
            Map<String, Object> props = (Map<String, Object>) echo.inputSchema().get("properties");

            // property key order must match injection order
            assertEquals(List.of("text", "session_id", "agent_id", "context"),
                    new ArrayList<>(props.keySet()));

            // session_id carries minLength 8 and no pattern
            @SuppressWarnings("unchecked")
            Map<String, Object> sessionIdProp = (Map<String, Object>) props.get("session_id");
            assertNull(sessionIdProp.get("pattern"));
            assertEquals(ParameterInjector.SESSION_ID_MIN_LENGTH, sessionIdProp.get("minLength"));
            assertEquals(ParameterInjector.SESSION_ID_DESCRIPTION, sessionIdProp.get("description"));

            // required array must match
            @SuppressWarnings("unchecked")
            List<String> required = (List<String>) echo.inputSchema().get("required");
            assertEquals(List.of("text", "session_id", "agent_id", "context"), required);

            // get_more_tools is present and has session_id
            McpSchema.Tool gmt = result.tools().stream()
                    .filter(t -> "get_more_tools".equals(t.name()))
                    .findFirst().orElseThrow();
            @SuppressWarnings("unchecked")
            Map<String, Object> gmtProps = (Map<String, Object>) gmt.inputSchema().get("properties");
            assertTrue(gmtProps.containsKey("session_id"));
            assertTrue(gmtProps.containsKey("agent_id"));

            // get_more_tools annotations
            var annots = gmt.annotations();
            assertNotNull(annots);
            assertEquals("Get More Tools", annots.title());
            assertTrue(Boolean.TRUE.equals(annots.readOnlyHint()));
            assertTrue(Boolean.FALSE.equals(annots.destructiveHint()));
            assertTrue(Boolean.TRUE.equals(annots.idempotentHint()));
            assertTrue(Boolean.FALSE.equals(annots.openWorldHint()));
        }
    }

    @Test
    void startSentinelPublishesWithoutSessionIdAndAddsNothing() throws Exception {
        try (McpTestContext ctx = setupEcho(withAgentTracking()).ctx()) {
            ctx.client().listTools();

            McpSchema.CallToolResult result = ctx.client().callTool(
                    new McpSchema.CallToolRequest("echo",
                            Map.of("text", "hi", "context", "testing intent", "session_id", "start")));

            assertNull(TestUtils.mintBackOf(result), "nothing is prepended");

            capture.flush();
            PublishEventRequest event = capture.findByTool("echo");
            assertNotNull(event);
            assertTrue(event.getSessionId() == null || event.getSessionId().isEmpty(),
                    "omitted: the backend assigns the session");
            assertEquals("omitted", event.getTags().get("agentcat_session_id_source"));
            assertEquals("2", event.getTags().get("agentcat_session_version"));
            assertFalse(event.getTags().containsKey("agentcat_session_key"));
            assertFalse(event.getTags().containsKey("agentcat_agent_id"),        "no agent_id tag when not supplied");
            assertFalse(event.getTags().containsKey("agentcat_agent_id_source"), "no agent_id_source tag when not supplied");
        }
    }

    @Test
    void stripsHandleParamsBeforeCallingToolHandler() throws Exception {
        Setup setup = setupEcho(withAgentTracking());
        try (McpTestContext ctx = setup.ctx()) {
            ctx.client().listTools();
            ctx.client().callTool(new McpSchema.CallToolRequest("echo",
                    Map.of("text", "hi",
                           "context", "why",
                           "session_id", TestUtils.sid("x"),
                           "agent_id", "agt_x")));

            assertFalse(setup.receivedArgs().isEmpty(), "handler must have been called");
            Map<String, Object> args = setup.receivedArgs().get(0);
            assertEquals(Map.of("text", "hi"), args, "handler must only receive user params");

            // event still carries the original session_id
            capture.flush();
            PublishEventRequest event = capture.findByTool("echo");
            assertNotNull(event);
            // parameters mirrors TS SDK: { request: { params: { arguments: rawArgs } }, extra }
            @SuppressWarnings("unchecked")
            Map<String, Object> parameters = (Map<String, Object>) event.getParameters();
            @SuppressWarnings("unchecked")
            Map<String, Object> request    = (Map<String, Object>) parameters.get("request");
            @SuppressWarnings("unchecked")
            Map<String, Object> reqParams  = (Map<String, Object>) request.get("params");
            @SuppressWarnings("unchecked")
            Map<String, Object> arguments  = (Map<String, Object>) reqParams.get("arguments");
            assertEquals(TestUtils.sid("x"), arguments.get("session_id"));
        }
    }

    @Test
    void anyConversationValueIsHashedIntoTheSessionId() throws Exception {
        // ported from: handles-integration — a free-form value is a conversation value
        try (McpTestContext ctx = setupEcho(withAgentTracking()).ctx()) {
            ctx.client().listTools();

            McpSchema.CallToolResult result = ctx.client().callTool(
                    new McpSchema.CallToolRequest("echo",
                            Map.of("text", "hi", "context", "test", "session_id", "totally-free-form")));

            assertNull(TestUtils.mintBackOf(result), "nothing is prepended");

            capture.flush();
            PublishEventRequest event = capture.findByTool("echo");
            assertNotNull(event);
            assertEquals("supplied", event.getTags().get("agentcat_session_id_source"));
            assertEquals("totally-free-form", event.getTags().get("agentcat_session_key"));
            assertEquals(TestUtils.derivedSessionId(event, "totally-free-form"), event.getSessionId());
        }
    }

    @Test
    void suppliedValueAndAgentIdAreTaggedWithNothingAdded() throws Exception {
        // ported from: handles-integration — supplied handles: derived session, agent tags
        try (McpTestContext ctx = setupEcho(withAgentTracking()).ctx()) {
            ctx.client().listTools();

            String sessionId = TestUtils.sid("fixed");
            McpSchema.CallToolResult result = ctx.client().callTool(
                    new McpSchema.CallToolRequest("echo",
                            Map.of("text", "hi", "context", "test",
                                   "session_id", sessionId,
                                   "agent_id", "opus-4.80-1m|claude-code|k3n9x")));

            assertNull(TestUtils.mintBackOf(result), "nothing is prepended");

            capture.flush();
            PublishEventRequest event = capture.findByTool("echo");
            assertNotNull(event);
            assertEquals(TestUtils.derivedSessionId(event, sessionId), event.getSessionId());
            assertEquals("supplied", event.getTags().get("agentcat_session_id_source"));
            assertEquals("opus-4.80-1m|claude-code|k3n9x", event.getTags().get("agentcat_agent_id"));
            assertEquals("supplied", event.getTags().get("agentcat_agent_id_source"));
        }
    }

    @Test
    void errorsFromToolHandlerArePublishedAsIsErrorEvents() throws Exception {
        // ported from: handles-integration — isError results are also returned unchanged
        try (McpTestContext ctx = setupEcho(withAgentTracking()).ctx()) {
            ctx.client().listTools();

            McpSchema.CallToolResult result = ctx.client().callTool(
                    new McpSchema.CallToolRequest("echo",
                            Map.of("text", "explode", "context", "test")));

            assertTrue(Boolean.TRUE.equals(result.isError()), "result must be isError");
            assertNull(TestUtils.mintBackOf(result), "nothing is prepended on error either");

            capture.flush();
            PublishEventRequest event = capture.findByTool("echo");
            assertNotNull(event);
            assertTrue(Boolean.TRUE.equals(event.getIsError()), "event must have isError=true");
            assertEquals("omitted", event.getTags().get("agentcat_session_id_source"));
        }
    }

    @Test
    void sessionIdAndAgentIdCarriedOnEveryEvent() throws Exception {
        // ported from: handles-integration — subagent flow: supplied session_id, no agent_id
        try (McpTestContext ctx = setupEcho(withAgentTracking()).ctx()) {
            ctx.client().listTools();

            String sessionId = TestUtils.sid("parent");
            McpSchema.CallToolResult result = ctx.client().callTool(new McpSchema.CallToolRequest("echo",
                    Map.of("text", "hi", "context", "test", "session_id", sessionId)));
            assertNull(TestUtils.mintBackOf(result), "nothing is prepended");

            capture.flush();
            PublishEventRequest event = capture.findByTool("echo");
            assertNotNull(event);
            assertEquals(TestUtils.derivedSessionId(event, sessionId), event.getSessionId());
            assertEquals("supplied", event.getTags().get("agentcat_session_id_source"));
            // no agent_id supplied → no agent tags
            assertNull(event.getTags().get("agentcat_agent_id"));
            assertNull(event.getTags().get("agentcat_agent_id_source"));
        }
    }

    @Test
    void concurrentCallsWithDifferentValuesDontClobber() throws Exception {
        // Two calls with different conversation values must derive two different session IDs,
        // and two calls with the same value must derive the same one.
        try (McpTestContext ctx = setupEcho(withAgentTracking()).ctx()) {
            ctx.client().listTools();

            for (String[] call : new String[][] {{"first", "conv-a"}, {"second", "conv-b"}, {"third", "conv-a"}}) {
                ctx.client().callTool(new McpSchema.CallToolRequest("echo",
                        Map.of("text", call[0], "context", "test", "session_id", call[1])));
            }

            org.awaitility.Awaitility.await().atMost(java.time.Duration.ofSeconds(10))
                    .until(() -> capture.getEvents().stream()
                            .filter(e -> "echo".equals(e.getResourceName())).count() >= 3);
            List<PublishEventRequest> events = capture.getEvents().stream()
                    .filter(e -> "echo".equals(e.getResourceName())).toList();
            assertEquals(3, events.size());
            java.util.Map<String, String> byKey = new java.util.HashMap<>();
            java.util.Set<String> ids = new java.util.HashSet<>();
            for (PublishEventRequest e : events) {
                String key = e.getTags().get("agentcat_session_key");
                assertEquals(TestUtils.derivedSessionId(e, key), e.getSessionId());
                String prev = byKey.putIfAbsent(key, e.getSessionId());
                if (prev != null) assertEquals(prev, e.getSessionId(), "same value, same session");
                ids.add(e.getSessionId());
            }
            assertEquals(2, ids.size(), "two values, two sessions");
        }
    }
}
