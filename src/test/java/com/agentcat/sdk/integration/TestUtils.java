package com.agentcat.sdk.integration;

import com.agentcat.api.model.PublishEventRequest;
import com.agentcat.sdk.modules.handles.SessionIdProvider;
import io.modelcontextprotocol.spec.McpSchema;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Static helpers shared across all integration tests.
 */
public final class TestUtils {

    private TestUtils() {}

    // ── Session ID fixtures ───────────────────────────────────────────────────

    /**
     * Builds a valid 27-char session ID whose body is human-readable in failure messages.
     *
     * <pre>sid("fixed") → "ses_fixed000000000000000000000"</pre>
     */
    public static String sid(String label) {
        String body = (label.replaceAll("[^0-9A-Za-z]", "") + "0".repeat(27)).substring(0, 27);
        return "ses_" + body;
    }

    // ── Session helpers ───────────────────────────────────────────────────────

    /**
     * Returns the {@code [session_id …]} text block of the earlier two-step handshake if a
     * result carries one as its first content element. The SDK no longer adds it, so tests
     * assert that this returns {@code null}.
     *
     * @return the block text, or {@code null} if absent
     */
    public static String mintBackOf(McpSchema.CallToolResult result) {
        if (result == null || result.content() == null || result.content().isEmpty()) {
            return null;
        }
        Object first = result.content().get(0);
        if (first instanceof McpSchema.TextContent tc) {
            String text = tc.text();
            if (text != null && text.startsWith("[session_id")) {
                return text;
            }
        }
        return null;
    }

    /**
     * The session ID that the SDK derives for {@code value} on this event: from the event's
     * project, identified actor and timestamp.
     */
    public static String derivedSessionId(PublishEventRequest event, String value) {
        return SessionIdProvider.deriveConversationSessionId(value, event.getProjectId(),
                event.getIdentifyActorGivenId(), event.getTimestamp());
    }

    // ── Port utilities ────────────────────────────────────────────────────────

    /** Finds a free TCP port on localhost. */
    public static int findFreePort() {
        try (ServerSocket s = new ServerSocket()) {
            s.bind(new InetSocketAddress(0));
            return s.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException("Cannot find a free port", e);
        }
    }

    // ── CallToolResult helpers ────────────────────────────────────────────────

    /** Extracts all {@code TextContent} items from a result as a list of strings. */
    public static List<String> textContents(McpSchema.CallToolResult result) {
        if (result == null || result.content() == null) return List.of();
        return result.content().stream()
                .filter(c -> c instanceof McpSchema.TextContent)
                .map(c -> ((McpSchema.TextContent) c).text())
                .toList();
    }
}
