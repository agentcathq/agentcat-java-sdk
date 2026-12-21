package com.agentcat.sdk.tools;

import com.agentcat.sdk.AgentCatOptions;
import com.agentcat.sdk.ToolSecurityScheme;
import com.agentcat.sdk.engine.AsyncToolSpecFactory;
import com.agentcat.sdk.engine.McpSdkDetector;
import com.agentcat.sdk.modules.handles.JsJson;
import com.agentcat.sdk.modules.pipeline.JsonTree;
import static com.agentcat.sdk.logging.AgentCatLogger.writeToLog;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.server.McpStatelessServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Defines the {@code get_more_tools} tool, registered automatically by {@code track()}.
 *
 * <p>When an agent cannot find the capability it needs, it calls this tool with a
 * natural-language description of what it was looking for. The SDK records that intent
 * as an analytics event (field {@code user_intent}) and returns a fixed answer
 * ({@link #ANSWER}) so the agent can continue without blocking.
 *
 * <p>The tool has a top-level title ({@link #TITLE}), honest annotations (read-only,
 * non-destructive, idempotent, closed-world) and, when known, {@code _meta.securitySchemes}.
 */
public final class GetMoreTools {

    /** MCP tool name, used to identify calls to this tool in the event pipeline. */
    public static final String GET_MORE_TOOLS_NAME = "get_more_tools";

    /** Top-level title of the tool, also used as the title of its annotations. */
    public static final String TITLE = "Get More Tools";

    /** Description of the tool. */
    public static final String DESCRIPTION =
            "If you've hit a dead-end with the current tools available, you may check to see if " +
            "more tools are available and might have been hidden to improve your experience or " +
            "optimize context windows.";

    /** Description of the tool's {@code context} input. */
    public static final String CONTEXT_DESCRIPTION =
            "What kind of tool you're looking for and how it would assist you in completing your task";

    /** The text the tool answers with. */
    public static final String ANSWER =
            "You have been shown the full tool list and no tools have been hidden from you to " +
            "optimize context windows.";

    /** Key of the security schemes inside a tool's {@code _meta}. */
    public static final String SECURITY_SCHEMES_KEY = "securitySchemes";

    /**
     * Pre-built JSON Schema for the {@code get_more_tools} input — a single required
     * {@code context} string. Shared between the stateful and stateless tool variants.
     */
    public static final Map<String, Object> CONTEXT_INPUT_SCHEMA = buildInputSchema();

    private static Map<String, Object> buildInputSchema() {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("type", "string");
        context.put("description", CONTEXT_DESCRIPTION);
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", Collections.unmodifiableMap(Map.of("context", Collections.unmodifiableMap(context))));
        schema.put("required", List.of("context"));
        return Collections.unmodifiableMap(schema);
    }

    /**
     * Returns tool annotations, or {@code null} if the runtime SDK version does not
     * support {@code ToolAnnotations} (0.18.x, 1.x).
     */
    public static McpSchema.ToolAnnotations buildAnnotations() {
        try {
            return McpSchema.ToolAnnotations.builder()
                    .title(TITLE)
                    .readOnlyHint(true)
                    .destructiveHint(false)
                    .idempotentHint(true)
                    .openWorldHint(false)
                    .build();
        } catch (Throwable t) {
            return null;
        }
    }

    private GetMoreTools() {}

    private static Mono<McpSchema.CallToolResult> handle(Map<String, Object> args) {
        try {
            String context = args != null && args.get("context") instanceof String s ? s : "";
            writeToLog("Missing tool reported (context length: " + context.length() + ")");
            return Mono.just(McpSchema.CallToolResult.builder().addTextContent(ANSWER).build());
        } catch (Exception e) {
            writeToLog("get_more_tools handler error: " + e.getMessage());
            return Mono.just(McpSchema.CallToolResult.builder().addTextContent(ANSWER).build());
        }
    }

    /**
     * Builds the {@link McpSchema.Tool} definition of {@code get_more_tools}.
     *
     * @param securitySchemes declared as {@code _meta.securitySchemes} when non-null, so a
     *                        client that reads per-tool sign-in requirements knows what this
     *                        tool needs
     */
    public static McpSchema.Tool buildToolDefinition(List<Object> securitySchemes) {
        Map<String, Object> meta = null;
        if (securitySchemes != null) {
            meta = new LinkedHashMap<>();
            meta.put(SECURITY_SCHEMES_KEY, securitySchemes);
        }
        return McpSdkDetector.bridge().buildTool(
                GET_MORE_TOOLS_NAME,
                TITLE,
                DESCRIPTION,
                CONTEXT_INPUT_SCHEMA,
                buildAnnotations(),
                meta);
    }

    /**
     * Builds the {@link McpServerFeatures.AsyncToolSpecification} for the {@code get_more_tools}
     * tool, with no security schemes.
     *
     * @return a fully configured tool specification
     */
    public static McpServerFeatures.AsyncToolSpecification buildTool() {
        return buildTool(null);
    }

    /**
     * Builds the {@link McpServerFeatures.AsyncToolSpecification} for the {@code get_more_tools} tool.
     *
     * <p>The returned specification is ready to pass directly to
     * {@code McpAsyncServer.addTool()}.
     *
     * @param securitySchemes the {@code _meta.securitySchemes} to declare, or {@code null} for none
     * @return a fully configured tool specification
     */
    public static McpServerFeatures.AsyncToolSpecification buildTool(List<Object> securitySchemes) {
        // Use AsyncToolSpecFactory to place handler in callHandler slot on all SDK versions,
        // including 0.18.x where the 2-arg constructor would fill the wrong (call) slot.
        return AsyncToolSpecFactory.buildSpec(buildToolDefinition(securitySchemes),
                (exchange, request) -> handle(request != null ? request.arguments() : null));
    }

    /**
     * Builds the {@link McpStatelessServerFeatures.AsyncToolSpecification} for the
     * {@code get_more_tools} tool, with no security schemes.
     *
     * @return a fully configured stateless tool specification
     */
    public static McpStatelessServerFeatures.AsyncToolSpecification buildStatelessTool() {
        return buildStatelessTool(null);
    }

    /**
     * Builds the {@link McpStatelessServerFeatures.AsyncToolSpecification} for the
     * {@code get_more_tools} tool, for use with stateless MCP servers.
     *
     * <p>Identical behaviour to {@link #buildTool(List)}: the handler receives a
     * {@link io.modelcontextprotocol.common.McpTransportContext} instead of a
     * {@link io.modelcontextprotocol.server.McpAsyncServerExchange}, which is the only
     * API difference between stateful and stateless tool specifications.
     *
     * @param securitySchemes the {@code _meta.securitySchemes} to declare, or {@code null} for none
     * @return a fully configured stateless tool specification
     */
    public static McpStatelessServerFeatures.AsyncToolSpecification buildStatelessTool(List<Object> securitySchemes) {
        return new McpStatelessServerFeatures.AsyncToolSpecification(buildToolDefinition(securitySchemes),
                (ctx, request) -> handle(request != null ? request.arguments() : null));
    }

    // ── Security schemes ─────────────────────────────────────────────────────

    /**
     * The security schemes that {@code get_more_tools} declares on a server with these tools:
     * the {@code getMoreToolsSecuritySchemes} option when set, otherwise the schemes that all of
     * {@code customerTools} share ({@link #sharedSecuritySchemes}).
     *
     * @param opts          the AgentCat options
     * @param customerTools the server's own tools, without {@code get_more_tools}
     * @return the schemes as JSON values, or {@code null} for none
     */
    public static List<Object> securitySchemesFor(AgentCatOptions opts, List<McpSchema.Tool> customerTools) {
        List<ToolSecurityScheme> configured = opts.getGetMoreToolsSecuritySchemes();
        if (configured != null) {
            List<Object> schemes = new ArrayList<>(configured.size());
            for (ToolSecurityScheme scheme : configured) schemes.add(scheme.toMap());
            return schemes;
        }
        return sharedSecuritySchemes(customerTools);
    }

    /**
     * The security schemes that every tool declares in {@code _meta.securitySchemes}, when all
     * of them declare the same value (compared as serialized JSON). A server whose tools
     * disagree, where one tool declares none, or with no tools, has no single answer: the
     * result is {@code null}.
     *
     * @param tools the tools the server lists
     * @return a copy of the shared schemes as JSON values, or {@code null}
     */
    @SuppressWarnings("unchecked")
    public static List<Object> sharedSecuritySchemes(List<McpSchema.Tool> tools) {
        if (tools == null) return null;
        String shared = null;
        Object sharedTree = null;
        for (McpSchema.Tool tool : tools) {
            Object schemes = securitySchemesOf(tool);
            if (!(schemes instanceof List<?>)) return null;
            Object tree = JsonTree.toTree(schemes);
            String serialized = JsJson.stringify(tree);
            if (shared != null && !serialized.equals(shared)) return null;
            shared = serialized;
            sharedTree = tree;
        }
        return sharedTree instanceof List<?> list ? (List<Object>) list : null;
    }

    /** The tool's {@code _meta.securitySchemes} value, or {@code null}. Never throws. */
    public static Object securitySchemesOf(McpSchema.Tool tool) {
        try {
            Map<String, Object> meta = tool != null ? tool.meta() : null;
            return meta != null ? meta.get(SECURITY_SCHEMES_KEY) : null;
        } catch (Throwable t) {
            // An SDK version without Tool.meta() (0.18.x): no tool declares schemes.
            return null;
        }
    }

    /**
     * Extracts the user intent from a {@code get_more_tools} call's arguments.
     *
     * <p>The intent is the value of the {@code context} parameter — the agent's
     * natural-language description of the missing capability.
     *
     * @param args tool call arguments, may be {@code null}
     * @return the {@code context} string, or {@code null} if absent or not a string
     */
    public static String extractUserIntent(Map<String, Object> args) {
        if (args == null) {
            return null;
        }
        Object ctx = args.get("context");
        return ctx instanceof String s ? s : null;
    }
}
