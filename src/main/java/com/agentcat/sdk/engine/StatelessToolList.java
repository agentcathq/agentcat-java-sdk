package com.agentcat.sdk.engine;

import com.agentcat.sdk.AgentCatOptions;
import com.agentcat.sdk.modules.handles.JsJson;
import com.agentcat.sdk.modules.pipeline.JsonTree;
import com.agentcat.sdk.tools.GetMoreTools;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.server.McpStatelessServerFeatures.AsyncToolSpecification;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.concurrent.CopyOnWriteArrayList;

import static com.agentcat.sdk.logging.AgentCatLogger.writeToLog;

/**
 * A {@link CopyOnWriteArrayList} of stateless tool specifications that automatically wraps
 * any tool added after {@code track()} has been called.
 *
 * <p>Installed via reflection on the MCP server's internal tools list so that calls to
 * {@code server.addTool()} made after {@code AgentCat.track()} still receive AgentCat
 * instrumentation without requiring any extra setup from the user.
 */
public class StatelessToolList extends CopyOnWriteArrayList<AsyncToolSpecification> {

    private final StatelessToolCallWrapper wrapper;

    StatelessToolList(List<AsyncToolSpecification> tools, StatelessToolCallWrapper wrapper) {
        super(tools);
        this.wrapper = wrapper;
    }

    /** Returns the {@link com.agentcat.sdk.AgentCatOptions} this list was configured with. */
    public AgentCatOptions getOptions() { return wrapper.getOptions(); }

    /** {@code true} when AgentCat added {@code get_more_tools} to this list. */
    private volatile boolean ownsGetMoreTools;

    /** Marks the {@code get_more_tools} entry of this list as AgentCat's own. */
    public void ownGetMoreTools() { this.ownsGetMoreTools = true; }

    /** Wraps {@code spec} before adding it, unless it is already wrapped. */
    @Override
    public boolean add(AsyncToolSpecification spec) {
        if (!StatelessToolCallWrapper.isWrapped(spec)) {
            spec = wrapper.wrap(spec);
        }
        boolean added = super.add(spec);
        refreshGetMoreTools();
        return added;
    }

    /** {@code McpAsyncServer.removeTool} removes through this method. */
    @Override
    public boolean removeIf(Predicate<? super AsyncToolSpecification> filter) {
        boolean removed = super.removeIf(filter);
        if (removed) refreshGetMoreTools();
        return removed;
    }

    /**
     * Keeps the security schemes of AgentCat's {@code get_more_tools} in step with the tools
     * of the server: without the {@code getMoreToolsSecuritySchemes} option, it declares the
     * schemes that all other tools share, and a tool added or removed after {@code track()}
     * can change that. Never throws: a failure keeps the current entry.
     */
    private synchronized void refreshGetMoreTools() {
        if (!ownsGetMoreTools || getOptions().getGetMoreToolsSecuritySchemes() != null) return;
        try {
            int index = -1;
            List<McpSchema.Tool> customerTools = new ArrayList<>();
            for (int i = 0; i < size(); i++) {
                McpSchema.Tool tool = get(i).tool();
                if (index < 0 && GetMoreTools.GET_MORE_TOOLS_NAME.equals(tool.name())) {
                    index = i;
                } else {
                    customerTools.add(tool);
                }
            }
            if (index < 0) return;
            List<Object> schemes = GetMoreTools.sharedSecuritySchemes(customerTools);
            Object current = GetMoreTools.securitySchemesOf(get(index).tool());
            if (JsJson.stringify(schemes).equals(JsJson.stringify(JsonTree.toTree(current)))) return;
            set(index, wrapper.wrap(GetMoreTools.buildStatelessTool(schemes)));
        } catch (Throwable t) {
            writeToLog("get_more_tools security schemes refresh failed: " + t);
        }
    }
}
