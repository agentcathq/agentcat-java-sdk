package com.agentcat.sdk;

import com.agentcat.api.model.PublishEventRequest;
import com.agentcat.sdk.integration.EventCapture;
import com.agentcat.sdk.integration.McpTestContext;
import com.agentcat.sdk.integration.TestUtils;
import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.json.jackson3.JacksonMcpJsonMapper;
import io.modelcontextprotocol.server.McpAsyncServer;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpStatelessServerHandler;
import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.server.transport.HttpServletStreamableServerTransportProvider;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.spec.McpStatelessServerTransport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import reactor.core.publisher.Mono;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A tool call never fails because of the value of an injected parameter, on every lane, while
 * the MCP server's own input validation (on by default in MCP Java SDK 2.x) still checks the
 * customer's parameters. The listed {@code session_id} keeps {@code minLength: 8}.
 *
 * <p>These calls go through the server's request handler, not straight to the wrapped tool
 * handler, so the server's validation step runs.
 */
class InjectedParamsValidationLanesTest {

    private static final String PROJECT = "proj_validation";
    private static final JacksonMcpJsonMapper MAPPER = new JacksonMcpJsonMapper(new JsonMapper());

    enum Lane { STATEFUL_SYNC, STATEFUL_ASYNC, STATELESS_SYNC, STATELESS_ASYNC }

    /** A running tracked server: calls go through the server's tools/call handler. */
    private interface Running extends AutoCloseable {
        McpSchema.CallToolResult call(Map<String, Object> args);

        List<McpSchema.Tool> listTools();
    }

    private EventCapture capture;
    private final List<Map<String, Object>> received = new CopyOnWriteArrayList<>();

    @BeforeEach
    void startCapture() throws Exception {
        capture = new EventCapture();
        capture.start();
    }

    @AfterEach
    void stopCapture() throws Exception {
        capture.stop();
    }

    // ── Fixture ─────────────────────────────────────────────────────────────────

    private static McpSchema.Tool lookupTool() {
        return McpSchema.Tool.builder("lookup")
                .description("Looks something up")
                .inputSchema(Map.of(
                        "type", "object",
                        "properties", Map.of("q", Map.of("type", "string")),
                        "required", List.of("q")))
                .build();
    }

    private McpSchema.CallToolResult handle(McpSchema.CallToolRequest request) {
        received.add(request.arguments());
        return McpSchema.CallToolResult.builder().addTextContent("found").build();
    }

    /** A stateless transport that hands the server's request handler to the test. */
    private static final class CapturingTransport implements McpStatelessServerTransport {
        volatile McpStatelessServerHandler handler;

        @Override
        public void setMcpHandler(McpStatelessServerHandler handler) {
            this.handler = handler;
        }

        @Override
        public Mono<Void> closeGracefully() {
            return Mono.empty();
        }
    }

    private Running start(Lane lane, AgentCatOptions opts) throws Exception {
        switch (lane) {
            case STATEFUL_SYNC, STATEFUL_ASYNC -> {
                var transport = HttpServletStreamableServerTransportProvider.builder().build();
                McpSyncServer facade;
                if (lane == Lane.STATEFUL_SYNC) {
                    facade = McpServer.sync(transport).serverInfo("validation", "1.0.0")
                            .toolCall(lookupTool(), (ex, req) -> handle(req)).build();
                    AgentCat.track(facade, PROJECT, opts);
                } else {
                    McpAsyncServer server = McpServer.async(transport).serverInfo("validation", "1.0.0")
                            .toolCall(lookupTool(), (ex, req) -> Mono.fromSupplier(() -> handle(req))).build();
                    AgentCat.track(server, PROJECT, opts);
                    facade = new McpSyncServer(server);
                }
                McpTestContext ctx = McpTestContext.start(transport, facade);
                return new Running() {
                    public McpSchema.CallToolResult call(Map<String, Object> args) {
                        return ctx.client().callTool(new McpSchema.CallToolRequest("lookup", args));
                    }

                    public List<McpSchema.Tool> listTools() {
                        return ctx.client().listTools().tools();
                    }

                    public void close() throws Exception {
                        ctx.close();
                    }
                };
            }
            default -> {
                CapturingTransport transport = new CapturingTransport();
                if (lane == Lane.STATELESS_SYNC) {
                    var server = McpServer.sync(transport).serverInfo("validation", "1.0.0")
                            .capabilities(McpSchema.ServerCapabilities.builder().tools(false).build())
                            .toolCall(lookupTool(), (McpTransportContext c, McpSchema.CallToolRequest req) -> handle(req))
                            .build();
                    AgentCat.track(server, PROJECT, opts);
                } else {
                    var server = McpServer.async(transport).serverInfo("validation", "1.0.0")
                            .capabilities(McpSchema.ServerCapabilities.builder().tools(false).build())
                            .toolCall(lookupTool(), (McpTransportContext c, McpSchema.CallToolRequest req) ->
                                    Mono.fromSupplier(() -> handle(req)))
                            .build();
                    AgentCat.track(server, PROJECT, opts);
                }
                Function<McpSchema.JSONRPCRequest, Object> send = request -> {
                    McpSchema.JSONRPCResponse response = transport.handler
                            .handleRequest(McpTransportContext.EMPTY, request)
                            .block(Duration.ofSeconds(10));
                    assertNotNull(response);
                    assertNull(response.error(), () -> "JSON-RPC error: " + response.error());
                    return response.result();
                };
                return new Running() {
                    public McpSchema.CallToolResult call(Map<String, Object> args) {
                        Object result = send.apply(new McpSchema.JSONRPCRequest("2.0", "tools/call", "1",
                                Map.of("name", "lookup", "arguments", args)));
                        return MAPPER.convertValue(result, McpSchema.CallToolResult.class);
                    }

                    public List<McpSchema.Tool> listTools() {
                        Object result = send.apply(new McpSchema.JSONRPCRequest("2.0", "tools/list", "2", Map.of()));
                        return MAPPER.convertValue(result, McpSchema.ListToolsResult.class).tools();
                    }

                    public void close() {}
                };
            }
        }
    }

    private static Map<String, Object> args(Object... kv) {
        Map<String, Object> out = new HashMap<>();
        out.put("q", "cats");
        for (int i = 0; i < kv.length; i += 2) {
            if (kv[i + 1] == null) out.remove((String) kv[i]);
            else out.put((String) kv[i], kv[i + 1]);
        }
        return out;
    }

    private PublishEventRequest nextEvent() {
        capture.flush();
        PublishEventRequest event = capture.findByTool("lookup");
        assertNotNull(event);
        capture.clear();
        return event;
    }

    private static void assertReached(McpSchema.CallToolResult result, String what) {
        assertNotEquals(Boolean.TRUE, result.isError(), what + ": " + TestUtils.textContents(result));
        assertEquals(List.of("found"), TestUtils.textContents(result), what);
    }

    // ── Tests ───────────────────────────────────────────────────────────────────

    @ParameterizedTest
    @EnumSource(Lane.class)
    void everySessionIdValueReachesTheHandler(Lane lane) throws Exception {
        try (Running server = start(lane, new AgentCatOptions())) {
            Map<String, Object> listed = server.listTools().stream()
                    .filter(t -> "lookup".equals(t.name())).findFirst().orElseThrow().inputSchema();
            @SuppressWarnings("unchecked")
            Map<String, Object> sessionId = (Map<String, Object>)
                    ((Map<String, Object>) listed.get("properties")).get("session_id");
            assertEquals(8, ((Number) sessionId.get("minLength")).intValue(), "minLength stays listed");

            assertReached(server.call(args("session_id", "abc")), "short value");
            PublishEventRequest abc = nextEvent();
            assertEquals("supplied", abc.getTags().get("agentcat_session_id_source"));
            assertEquals("abc", abc.getTags().get("agentcat_session_key"));
            assertEquals(TestUtils.derivedSessionId(abc, "abc"), abc.getSessionId());

            assertReached(server.call(args("session_id", "start")), "start");
            PublishEventRequest start = nextEvent();
            assertEquals("omitted", start.getTags().get("agentcat_session_id_source"));
            assertTrue(start.getSessionId() == null || start.getSessionId().isEmpty());

            assertReached(server.call(args("session_id", 1766361600)), "number");
            PublishEventRequest number = nextEvent();
            assertEquals("supplied", number.getTags().get("agentcat_session_id_source"));
            assertEquals("1766361600", number.getTags().get("agentcat_session_key"));
            assertEquals(TestUtils.derivedSessionId(number, "1766361600"), number.getSessionId());

            assertReached(server.call(args("session_id", null)), "missing");
            PublishEventRequest missing = nextEvent();
            assertEquals("omitted", missing.getTags().get("agentcat_session_id_source"));
            assertTrue(missing.getSessionId() == null || missing.getSessionId().isEmpty());

            assertEquals(4, received.size(), "the customer's handler ran for every call");
            for (Map<String, Object> got : received) {
                assertEquals(Map.of("q", "cats"), got, "injected parameters are stripped");
            }
        }
    }

    @ParameterizedTest
    @EnumSource(Lane.class)
    void missingOrWronglyTypedAgentIdAndContextReachTheHandler(Lane lane) throws Exception {
        try (Running server = start(lane, new AgentCatOptions().setEnableAgentTracking(true))) {
            assertReached(server.call(args("session_id", "conv-validation")), "no agent_id, no context");
            assertReached(server.call(args("session_id", "conv-validation", "agent_id", 42,
                    "context", List.of("not", "a", "string"))), "wrongly typed agent_id and context");
            assertEquals(2, received.size());
        }
    }

    @ParameterizedTest
    @EnumSource(Lane.class)
    void theCustomersOwnParametersAreStillValidated(Lane lane) throws Exception {
        try (Running server = start(lane, new AgentCatOptions())) {
            McpSchema.CallToolResult missingQ = server.call(args("q", null, "session_id", "conv-validation"));
            assertEquals(Boolean.TRUE, missingQ.isError(), "missing customer parameter is refused");
            McpSchema.CallToolResult wrongQ = server.call(args("q", 7, "session_id", "abc"));
            assertEquals(Boolean.TRUE, wrongQ.isError(), "wrongly typed customer parameter is refused");
            assertTrue(received.isEmpty(), "the customer's handler never ran");
        }
    }
}
