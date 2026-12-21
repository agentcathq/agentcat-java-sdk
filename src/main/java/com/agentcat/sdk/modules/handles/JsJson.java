package com.agentcat.sdk.modules.handles;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * A small JSON writer that produces the bytes of JavaScript's {@code JSON.stringify}, plus the
 * JavaScript forms of {@code String(number)} and {@code String.prototype.trim}.
 *
 * <p>The session ID that the SDK derives is a hash of a JSON text, and every AgentCat SDK must
 * hash the same bytes. JSON libraries differ in what they escape, so the SDK writes this JSON
 * itself:
 * <ul>
 *   <li>{@code "} and {@code \} are escaped, and so is every control character below U+0020:
 *       {@code \b \f \n \r \t} by name, the others as lower-case {@code \}{@code u00XX}.</li>
 *   <li>Non-ASCII characters, {@code /}, {@code <}, {@code >} and {@code &} are written as they
 *       are.</li>
 *   <li>A lone surrogate is escaped as lower-case {@code \}{@code uXXXX}, as in ES2019
 *       well-formed {@code JSON.stringify}.</li>
 *   <li>Arrays and objects are compact (no spaces); object keys keep the map's order.</li>
 * </ul>
 */
public final class JsJson {

    private JsJson() {}

    /**
     * Writes {@code value} as JSON. Supports {@code null}, {@link String}, {@link Boolean},
     * {@link Number}, {@link Map} (keys as strings) and {@link List}. A non-finite number is
     * written as {@code null}, as JavaScript does. Any other value is written as its
     * {@code toString()} text.
     */
    public static String stringify(Object value) {
        StringBuilder sb = new StringBuilder();
        write(sb, value);
        return sb.toString();
    }

    private static void write(StringBuilder sb, Object value) {
        if (value == null) {
            sb.append("null");
        } else if (value instanceof String s) {
            writeString(sb, s);
        } else if (value instanceof Boolean b) {
            sb.append(b.booleanValue());
        } else if (value instanceof Number n) {
            String text = numberToString(n);
            sb.append(text != null ? text : "null");
        } else if (value instanceof Map<?, ?> map) {
            sb.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> e : map.entrySet()) {
                if (!first) sb.append(',');
                first = false;
                writeString(sb, String.valueOf(e.getKey()));
                sb.append(':');
                write(sb, e.getValue());
            }
            sb.append('}');
        } else if (value instanceof List<?> list) {
            sb.append('[');
            for (int i = 0; i < list.size(); i++) {
                if (i > 0) sb.append(',');
                write(sb, list.get(i));
            }
            sb.append(']');
        } else {
            writeString(sb, value.toString());
        }
    }

    private static void writeString(StringBuilder sb, String s) {
        sb.append('"');
        int len = s.length();
        for (int i = 0; i < len; i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"'  -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        appendUnicodeEscape(sb, c);
                    } else if (Character.isHighSurrogate(c)) {
                        if (i + 1 < len && Character.isLowSurrogate(s.charAt(i + 1))) {
                            sb.append(c).append(s.charAt(++i));
                        } else {
                            appendUnicodeEscape(sb, c);
                        }
                    } else if (Character.isLowSurrogate(c)) {
                        appendUnicodeEscape(sb, c);
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        sb.append('"');
    }

    private static void appendUnicodeEscape(StringBuilder sb, char c) {
        String hex = Integer.toHexString(c);
        sb.append("\\u");
        for (int k = hex.length(); k < 4; k++) sb.append('0');
        sb.append(hex);
    }

    /**
     * Returns JavaScript's {@code String(n)} of the number, after the conversion to a double
     * that JavaScript applies to every number. Returns {@code null} for NaN and the infinities.
     */
    public static String numberToString(Number n) {
        double d = n.doubleValue();
        if (Double.isNaN(d) || Double.isInfinite(d)) return null;
        if (d == 0) return "0"; // also -0
        String sign = d < 0 ? "-" : "";
        // Shortest round-trip digits, as JavaScript uses them.
        BigDecimal shortest = new BigDecimal(Double.toString(Math.abs(d))).stripTrailingZeros();
        String digits = shortest.unscaledValue().toString();
        int k = digits.length();
        // The value is 0.digits × 10^n.
        int exp = k - shortest.scale();
        StringBuilder sb = new StringBuilder(sign);
        if (k <= exp && exp <= 21) {
            sb.append(digits);
            for (int i = k; i < exp; i++) sb.append('0');
        } else if (0 < exp && exp <= 21) {
            sb.append(digits, 0, exp).append('.').append(digits, exp, k);
        } else if (-6 < exp && exp <= 0) {
            sb.append("0.");
            for (int i = 0; i < -exp; i++) sb.append('0');
            sb.append(digits);
        } else {
            int e = exp - 1;
            sb.append(digits.charAt(0));
            if (k > 1) sb.append('.').append(digits, 1, k);
            sb.append('e').append(e < 0 ? '-' : '+').append(Math.abs(e));
        }
        return sb.toString();
    }

    /** Returns JavaScript's {@code s.trim()}: removes white space and line terminators. */
    public static String trim(String s) {
        int start = 0;
        int end = s.length();
        while (start < end && isJsWhitespace(s.charAt(start))) start++;
        while (end > start && isJsWhitespace(s.charAt(end - 1))) end--;
        return s.substring(start, end);
    }

    private static boolean isJsWhitespace(char c) {
        return c == '\t' || c == '\n' || c == '\u000b' || c == '\f' || c == '\r'
                || c == '﻿' || c == ' ' || c == ' '
                || Character.getType(c) == Character.SPACE_SEPARATOR;
    }
}
