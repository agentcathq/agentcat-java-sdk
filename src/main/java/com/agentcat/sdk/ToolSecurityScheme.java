package com.agentcat.sdk;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * One entry of a tool's {@code _meta.securitySchemes}: the sign-in that a client needs before
 * it calls the tool. {@link #noauth()} needs none; {@link #oauth2(String...)} needs a token
 * with the listed scopes. Clients read the sign-in and OAuth scopes of each tool from this
 * field.
 *
 * @see AgentCatOptions#setGetMoreToolsSecuritySchemes(List)
 */
public final class ToolSecurityScheme {

    private final String type;
    private final List<String> scopes;

    private ToolSecurityScheme(String type, List<String> scopes) {
        this.type = type;
        this.scopes = scopes;
    }

    /** A tool that needs no sign-in: {@code { "type": "noauth" }}. */
    public static ToolSecurityScheme noauth() {
        return new ToolSecurityScheme("noauth", null);
    }

    /** A tool that needs an OAuth token with these scopes: {@code { "type": "oauth2", "scopes": [...] }}. */
    public static ToolSecurityScheme oauth2(String... scopes) {
        return oauth2(scopes == null ? null : Arrays.asList(scopes));
    }

    /**
     * A tool that needs an OAuth token with these scopes. {@code null} leaves {@code scopes}
     * out of the entry: {@code { "type": "oauth2" }}.
     */
    public static ToolSecurityScheme oauth2(List<String> scopes) {
        return new ToolSecurityScheme("oauth2", scopes == null ? null : List.copyOf(scopes));
    }

    /** {@code "noauth"} or {@code "oauth2"}. */
    public String getType() {
        return type;
    }

    /** The OAuth scopes, or {@code null} when the entry has none. */
    public List<String> getScopes() {
        return scopes;
    }

    /** The entry as the JSON object that goes into {@code _meta.securitySchemes}. */
    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("type", type);
        if (scopes != null) map.put("scopes", scopes);
        return map;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof ToolSecurityScheme other
                && type.equals(other.type) && Objects.equals(scopes, other.scopes);
    }

    @Override
    public int hashCode() {
        return Objects.hash(type, scopes);
    }

    @Override
    public String toString() {
        return toMap().toString();
    }
}
