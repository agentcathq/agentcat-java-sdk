package com.agentcat.sdk;

import com.agentcat.api.model.PublishEventRequest;
import com.agentcat.sdk.engine.ReflectionUtils;
import com.agentcat.sdk.integration.EventCapture;
import com.agentcat.sdk.integration.TestUtils;
import com.agentcat.sdk.model.UserIdentity;
import com.agentcat.sdk.modules.handles.SessionIdProvider;
import com.agentcat.sdk.tools.GetMoreTools;
import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.json.jackson3.JacksonMcpJsonMapper;
import io.modelcontextprotocol.server.McpAsyncServer;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.server.McpStatelessAsyncServer;
import io.modelcontextprotocol.server.McpStatelessServerFeatures;
import io.modelcontextprotocol.server.McpStatelessServerHandler;
import io.modelcontextprotocol.server.McpStatelessSyncServer;
import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.server.transport.StdioServerTransportProvider;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.spec.McpStatelessServerTransport;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The derived session ID, the session tags, unchanged results and the {@code get_more_tools}
 * listing, on every server lane: stateful and stateless, sync and async.
 */
class DerivedSessionLanesTest {

    private static final String PROJECT = "proj_lanes";

    enum Lane { STATEFUL_SYNC, STATEFUL_ASYNC, STATELESS_SYNC, STATELESS_ASYNC }

    /** One tracked server: the listed tools and a way to call one. */
    private record Tracked(List<McpSchema.Tool> tools,
                           Function<McpSchema.CallToolRequest, McpSchema.CallToolResult> call) {
        McpSchema.Tool tool(String name) {
            return tools.stream().filter(t -> name.equals(t.name())).findFirst().orElseThrow();
        }
    }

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

    // ── Server builders ─────────────────────────────────────────────────────────

    private static McpSchema.Tool echoTool(Map<String, Object> meta) {
        McpSchema.Tool.Builder b = McpSchema.Tool.builder("echo")
                .description("Echo tool")
                .inputSchema(McpSchema.JsonSchema.builder().type("object").build());
        if (meta != null) b.meta(meta);
        return b.build();
    }

    private static McpSchema.Tool otherTool(Map<String, Object> meta) {
        McpSchema.Tool.Builder b = McpSchema.Tool.builder("other")
                .description("Other tool")
                .inputSchema(McpSchema.JsonSchema.builder().type("object").build());
        if (meta != null) b.meta(meta);
        return b.build();
    }

    private static McpSchema.CallToolResult echoResult() {
        return McpSchema.CallToolResult.builder().addTextContent("echo")
                .structuredContent(Map.of("echoed", true)).build();
    }

    private static McpStatelessServerTransport statelessTransport() {
        return new McpStatelessServerTransport() {
            @Override
            public void setMcpHandler(McpStatelessServerHandler handler) {}

            @Override
            public Mono<Void> closeGracefully() {
                return Mono.empty();
            }
        };
    }

    private static StdioServerTransportProvider statefulTransport() {
        return new StdioServerTransportProvider(new JacksonMcpJsonMapper(new JsonMapper()));
    }

    private static Tracked track(Lane lane, AgentCatOptions opts, List<McpSchema.Tool> customerTools)
            throws Exception {
        switch (lane) {
            case STATEFUL_SYNC -> {
                var spec = McpServer.sync(statefulTransport()).serverInfo("lanes", "1.0.0")
                        .capabilities(McpSchema.ServerCapabilities.builder().tools(false).build());
                for (McpSchema.Tool t : customerTools) spec.toolCall(t, (ex, req) -> echoResult());
                McpSyncServer server = spec.build();
                AgentCat.track(server, PROJECT, opts);
                McpAsyncServer async = ReflectionUtils.readField(server, "asyncServer");
                return stateful(async);
            }
            case STATEFUL_ASYNC -> {
                var spec = McpServer.async(statefulTransport()).serverInfo("lanes", "1.0.0")
                        .capabilities(McpSchema.ServerCapabilities.builder().tools(false).build());
                for (McpSchema.Tool t : customerTools) spec.toolCall(t, (ex, req) -> Mono.just(echoResult()));
                McpAsyncServer server = spec.build();
                AgentCat.track(server, PROJECT, opts);
                return stateful(server);
            }
            case STATELESS_SYNC -> {
                var spec = McpServer.sync(statelessTransport()).serverInfo("lanes", "1.0.0")
                        .capabilities(McpSchema.ServerCapabilities.builder().tools(false).build());
                for (McpSchema.Tool t : customerTools) {
                    spec.toolCall(t, (McpTransportContext ctx, McpSchema.CallToolRequest req) -> echoResult());
                }
                McpStatelessSyncServer server = spec.build();
                AgentCat.track(server, PROJECT, opts);
                McpStatelessAsyncServer async = ReflectionUtils.readField(server, "asyncServer");
                return stateless(async);
            }
            default -> {
                var spec = McpServer.async(statelessTransport()).serverInfo("lanes", "1.0.0")
                        .capabilities(McpSchema.ServerCapabilities.builder().tools(false).build());
                for (McpSchema.Tool t : customerTools) {
                    spec.toolCall(t, (McpTransportContext ctx, McpSchema.CallToolRequest req) -> Mono.just(echoResult()));
                }
                McpStatelessAsyncServer server = spec.build();
                AgentCat.track(server, PROJECT, opts);
                return stateless(server);
            }
        }
    }

    private static Tracked stateful(McpAsyncServer server) throws Exception {
        List<McpServerFeatures.AsyncToolSpecification> specs = ReflectionUtils.readField(server, "tools");
        return new Tracked(specs.stream().map(McpServerFeatures.AsyncToolSpecification::tool).toList(),
                req -> specs.stream().filter(s -> s.tool().name().equals(req.name())).findFirst()
                        .orElseThrow().callHandler().apply(null, req).block());
    }

    private static Tracked stateless(McpStatelessAsyncServer server) throws Exception {
        List<McpStatelessServerFeatures.AsyncToolSpecification> specs = ReflectionUtils.readField(server, "tools");
        return new Tracked(specs.stream().map(McpStatelessServerFeatures.AsyncToolSpecification::tool).toList(),
                req -> specs.stream().filter(s -> s.tool().name().equals(req.name())).findFirst()
                        .orElseThrow().callHandler().apply(McpTransportContext.EMPTY, req).block());
    }

    private static McpSchema.CallToolRequest echo(Object sessionId) {
        Map<String, Object> args = new HashMap<>();
        args.put("context", "lanes");
        if (sessionId != null) args.put("session_id", sessionId);
        return new McpSchema.CallToolRequest("echo", args);
    }

    private PublishEventRequest echoEvent() {
        capture.flush();
        PublishEventRequest event = capture.findByTool("echo");
        assertNotNull(event, "echo event must be published");
        return event;
    }

    private static void assertNoSessionId(PublishEventRequest event) {
        assertTrue(event.getSessionId() == null || event.getSessionId().isEmpty(),
                "no session ID expected, got: " + event.getSessionId());
    }

    // ── Prompted mode ───────────────────────────────────────────────────────────

    @ParameterizedTest
    @EnumSource(Lane.class)
    void suppliedValueDerivesTheSessionIdAfterASlowIdentify(Lane lane) throws Exception {
        AgentCatOptions opts = new AgentCatOptions().setIdentify((req, extra) ->
                CompletableFuture.supplyAsync(() -> new UserIdentity("user-42"),
                        CompletableFuture.delayedExecutor(100, TimeUnit.MILLISECONDS)));
        Tracked server = track(lane, opts, List.of(echoTool(null)));

        McpSchema.CallToolResult result = server.call().apply(echo("  fix-login-bug  "));
        assertEquals(echoResult(), result, "the result is returned unchanged");

        PublishEventRequest event = echoEvent();
        assertEquals("user-42", event.getIdentifyActorGivenId());
        assertEquals(SessionIdProvider.deriveConversationSessionId(
                        "fix-login-bug", PROJECT, "user-42", event.getTimestamp()),
                event.getSessionId(), "the actor resolved by identify is part of the hash");
        assertNotEquals(SessionIdProvider.deriveConversationSessionId(
                        "fix-login-bug", PROJECT, null, event.getTimestamp()),
                event.getSessionId());
        assertEquals("supplied", event.getTags().get("agentcat_session_id_source"));
        assertEquals("2", event.getTags().get("agentcat_session_version"));
        assertEquals("fix-login-bug", event.getTags().get("agentcat_session_key"));
    }

    @ParameterizedTest
    @EnumSource(Lane.class)
    void numberValueCountsInItsDecimalForm(Lane lane) throws Exception {
        Tracked server = track(lane, new AgentCatOptions(), List.of(echoTool(null)));
        server.call().apply(echo(1766361600));

        PublishEventRequest event = echoEvent();
        assertEquals("1766361600", event.getTags().get("agentcat_session_key"));
        assertEquals(TestUtils.derivedSessionId(event, "1766361600"), event.getSessionId());
    }

    @ParameterizedTest
    @EnumSource(Lane.class)
    void omittedValuePublishesWithoutASessionId(Lane lane) throws Exception {
        Tracked server = track(lane, new AgentCatOptions(), List.of(echoTool(null)));
        assertEquals(echoResult(), server.call().apply(echo(null)));

        PublishEventRequest event = echoEvent();
        assertNoSessionId(event);
        assertEquals("omitted", event.getTags().get("agentcat_session_id_source"));
        assertEquals("2", event.getTags().get("agentcat_session_version"));
        assertFalse(event.getTags().containsKey("agentcat_session_key"));
    }

    // ── Hook mode ───────────────────────────────────────────────────────────────

    @ParameterizedTest
    @EnumSource(Lane.class)
    void hookValueIsTrimmedAndDerived(Lane lane) throws Exception {
        AgentCatOptions opts = new AgentCatOptions()
                .setResolveSessionId((req, extra) -> CompletableFuture.completedFuture("  customer-42\n"));
        Tracked server = track(lane, opts, List.of(echoTool(null)));
        assertEquals(echoResult(), server.call().apply(echo(null)));

        PublishEventRequest event = echoEvent();
        assertEquals(SessionIdProvider.deriveSessionId("customer-42", PROJECT), event.getSessionId());
        assertEquals("hook", event.getTags().get("agentcat_session_id_source"));
        assertFalse(event.getTags().containsKey("agentcat_session_version"));
    }

    @ParameterizedTest
    @EnumSource(Lane.class)
    void emptyHookValueIsOmitted(Lane lane) throws Exception {
        AgentCatOptions opts = new AgentCatOptions()
                .setResolveSessionId((req, extra) -> CompletableFuture.completedFuture("   "));
        Tracked server = track(lane, opts, List.of(echoTool(null)));
        server.call().apply(echo(null));

        PublishEventRequest event = echoEvent();
        assertNoSessionId(event);
        assertEquals("omitted", event.getTags().get("agentcat_session_id_source"));
    }

    // ── get_more_tools listing ──────────────────────────────────────────────────

    private static final Map<String, Object> OAUTH_META =
            Map.of("securitySchemes", List.of(Map.of("type", "oauth2", "scopes", List.of("read"))));
    private static final Map<String, Object> NOAUTH_META =
            Map.of("securitySchemes", List.of(Map.of("type", "noauth")));

    @SuppressWarnings("unchecked")
    private static Object schemesOf(McpSchema.Tool tool) {
        return tool.meta() == null ? null : tool.meta().get("securitySchemes");
    }

    @ParameterizedTest
    @EnumSource(Lane.class)
    void getMoreToolsHasTitleAndTexts(Lane lane) throws Exception {
        Tracked server = track(lane, new AgentCatOptions(), List.of(echoTool(null)));
        McpSchema.Tool gmt = server.tool("get_more_tools");
        assertEquals(GetMoreTools.TITLE, gmt.title());
        assertEquals(GetMoreTools.DESCRIPTION, gmt.description());
        @SuppressWarnings("unchecked")
        Map<String, Object> context = (Map<String, Object>)
                ((Map<String, Object>) gmt.inputSchema().get("properties")).get("context");
        assertEquals(GetMoreTools.CONTEXT_DESCRIPTION, context.get("description"));

        McpSchema.CallToolResult answer = server.call().apply(
                new McpSchema.CallToolRequest("get_more_tools", Map.of("context", "need export")));
        assertEquals(List.of(GetMoreTools.ANSWER), TestUtils.textContents(answer));
        assertNull(schemesOf(gmt), "no customer tool declares schemes: none");
    }

    @ParameterizedTest
    @EnumSource(Lane.class)
    void getMoreToolsUsesTheOption(Lane lane) throws Exception {
        AgentCatOptions opts = new AgentCatOptions().setGetMoreToolsSecuritySchemes(
                List.of(ToolSecurityScheme.noauth(), ToolSecurityScheme.oauth2("read", "write")));
        Tracked server = track(lane, opts, List.of(echoTool(OAUTH_META)));
        assertEquals(List.of(Map.of("type", "noauth"),
                        Map.of("type", "oauth2", "scopes", List.of("read", "write"))),
                schemesOf(server.tool("get_more_tools")));
    }

    @ParameterizedTest
    @EnumSource(Lane.class)
    void getMoreToolsCopiesSchemesSharedByAllTools(Lane lane) throws Exception {
        Tracked server = track(lane, new AgentCatOptions(),
                List.of(echoTool(OAUTH_META), otherTool(OAUTH_META)));
        assertEquals(OAUTH_META.get("securitySchemes"), schemesOf(server.tool("get_more_tools")));
        assertEquals(OAUTH_META.get("securitySchemes"), schemesOf(server.tool("echo")),
                "customer tools keep their own _meta");
    }

    @ParameterizedTest
    @EnumSource(Lane.class)
    void getMoreToolsDeclaresNothingWhenToolsDisagree(Lane lane) throws Exception {
        Tracked server = track(lane, new AgentCatOptions(),
                List.of(echoTool(OAUTH_META), otherTool(NOAUTH_META)));
        assertNull(schemesOf(server.tool("get_more_tools")));

        Tracked partial = track(lane, new AgentCatOptions(), List.of(echoTool(OAUTH_META), otherTool(null)));
        assertNull(schemesOf(partial.tool("get_more_tools")), "a tool without schemes: none");
    }

    @Test
    void emptyOptionListDeclaresAnEmptyList() throws Exception {
        AgentCatOptions opts = new AgentCatOptions().setGetMoreToolsSecuritySchemes(List.of());
        Tracked server = track(Lane.STATEFUL_ASYNC, opts, List.of(echoTool(OAUTH_META)));
        assertEquals(List.of(), schemesOf(server.tool("get_more_tools")));
    }

    @Test
    void schemesFollowToolsAddedAfterTrack() throws Exception {
        McpAsyncServer server = McpServer.async(statefulTransport()).serverInfo("lanes", "1.0.0")
                .capabilities(McpSchema.ServerCapabilities.builder().tools(true).build())
                .toolCall(echoTool(OAUTH_META), (ex, req) -> Mono.just(echoResult()))
                .build();
        AgentCat.track(server, PROJECT, new AgentCatOptions());
        assertEquals(OAUTH_META.get("securitySchemes"), schemesOf(stateful(server).tool("get_more_tools")));

        server.addTool(new McpServerFeatures.AsyncToolSpecification(otherTool(NOAUTH_META),
                (ex, args) -> Mono.just(echoResult()))).block();
        assertNull(schemesOf(stateful(server).tool("get_more_tools")), "schemes now disagree");

        server.removeTool("other").block();
        assertEquals(OAUTH_META.get("securitySchemes"), schemesOf(stateful(server).tool("get_more_tools")),
                "schemes agree again");
    }
}
