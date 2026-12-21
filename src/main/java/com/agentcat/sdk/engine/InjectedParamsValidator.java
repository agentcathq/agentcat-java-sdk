package com.agentcat.sdk.engine;

import com.agentcat.sdk.modules.handles.InjectedProperty;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static com.agentcat.sdk.logging.AgentCatLogger.writeToLog;

/**
 * Keeps the MCP server's tool input validation from refusing a call because of an injected
 * parameter.
 *
 * <p>From MCP Java SDK 2.0, {@code McpAsyncServer} and {@code McpStatelessAsyncServer} check
 * the arguments of every {@code tools/call} against the listed input schema, through their
 * {@code jsonSchemaValidator} field ({@code validateToolInputs}, on by default). The listed
 * {@code session_id} carries {@code minLength: 8}, and {@code session_id}, {@code agent_id} and
 * {@code context} are required, so that check would refuse {@code start}, a short value, a
 * number, or a missing handle, before the SDK reads it. The SDK accepts any of those.
 *
 * <p>{@link #install} wraps the server's validator. When a schema holds properties that
 * AgentCat injected ({@link InjectedProperty}), the wrapper removes them from the schema, from
 * its {@code required} list and from the arguments, and validates the rest: the customer's own
 * parameters are still checked as before. Every other validation (output schemas, schemas
 * without injected properties, tools that declare their own {@code session_id}) passes through
 * unchanged. Servers without the field (MCP Java SDK 0.18 and 1.x, which do not validate tool
 * input) are left alone.
 */
public final class InjectedParamsValidator {

    static final String VALIDATOR_FIELD = "jsonSchemaValidator";

    private InjectedParamsValidator() {}

    /**
     * Wraps the {@code jsonSchemaValidator} of an {@code McpAsyncServer} or
     * {@code McpStatelessAsyncServer}. Idempotent; never throws.
     *
     * @param asyncServer the server whose tool calls are validated
     */
    public static void install(Object asyncServer) {
        if (asyncServer == null) return;
        try {
            Field field = ReflectionUtils.findFieldInHierarchy(asyncServer.getClass(), VALIDATOR_FIELD);
            if (field == null || !field.getType().isInterface()) return;
            field.setAccessible(true);
            Object delegate = field.get(asyncServer);
            if (delegate == null) return;
            if (Proxy.isProxyClass(delegate.getClass())
                    && Proxy.getInvocationHandler(delegate) instanceof Handler) {
                return;
            }
            Object proxy = Proxy.newProxyInstance(field.getType().getClassLoader(),
                    new Class<?>[] {field.getType()}, new Handler(delegate));
            field.set(asyncServer, proxy);
        } catch (Throwable t) {
            writeToLog("Tool input validation could not be adjusted for AgentCat's parameters: " + t);
        }
    }

    /** Delegates every call; {@code validate(schema, instance)} first drops injected parameters. */
    private record Handler(Object delegate) implements InvocationHandler {
        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            if (method.getDeclaringClass() == Object.class) {
                return switch (method.getName()) {
                    case "equals" -> proxy == args[0];
                    case "hashCode" -> System.identityHashCode(proxy);
                    default -> "AgentCat(" + delegate + ")";
                };
            }
            Object[] callArgs = args;
            if ("validate".equals(method.getName()) && args != null && args.length == 2
                    && args[0] instanceof Map<?, ?> schema) {
                Object[] stripped = withoutInjected(schema, args[1]);
                if (stripped != null) callArgs = stripped;
            }
            try {
                return method.invoke(delegate, callArgs);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        }
    }

    /**
     * Returns {@code [schema, instance]} without AgentCat's injected properties, or
     * {@code null} when the schema has none.
     */
    static Object[] withoutInjected(Map<?, ?> schema, Object instance) {
        if (!(schema.get("properties") instanceof Map<?, ?> props)) return null;
        Set<String> injected = new TreeSet<>();
        for (Map.Entry<?, ?> e : props.entrySet()) {
            if (e.getValue() instanceof InjectedProperty) injected.add(String.valueOf(e.getKey()));
        }
        if (injected.isEmpty()) return null;

        Map<String, Object> newProps = new LinkedHashMap<>();
        for (Map.Entry<?, ?> e : props.entrySet()) {
            if (!injected.contains(String.valueOf(e.getKey()))) newProps.put(String.valueOf(e.getKey()), e.getValue());
        }
        Map<String, Object> newSchema = new LinkedHashMap<>();
        for (Map.Entry<?, ?> e : schema.entrySet()) newSchema.put(String.valueOf(e.getKey()), e.getValue());
        newSchema.put("properties", newProps);
        if (schema.get("required") instanceof List<?> required) {
            List<Object> newRequired = new ArrayList<>();
            for (Object name : required) {
                if (!injected.contains(String.valueOf(name))) newRequired.add(name);
            }
            if (newRequired.isEmpty()) newSchema.remove("required");
            else newSchema.put("required", newRequired);
        }

        Object newInstance = instance;
        if (instance instanceof Map<?, ?> arguments) {
            Map<Object, Object> copy = new LinkedHashMap<>(arguments);
            copy.keySet().removeIf(k -> injected.contains(String.valueOf(k)));
            newInstance = copy;
        }
        return new Object[] {newSchema, newInstance};
    }
}
