package com.agentcat.sdk.modules.handles;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The session ID test vectors of the cross-SDK 2.3 spec (Appendix B), and the JSON rules of the
 * hash input: the bytes of JavaScript {@code JSON.stringify}.
 */
class ConversationSessionIdTest {

    private static final OffsetDateTime LAST_MS_OF_21 = OffsetDateTime.parse("2026-12-21T23:59:59.999Z");
    private static final OffsetDateTime FIRST_MS_OF_22 = OffsetDateTime.parse("2026-12-22T00:00:00.000Z");

    static Stream<Arguments> appendixB() {
        return Stream.of(
                Arguments.of(1, "fix-login-bug", "proj_abc", "user-1", LAST_MS_OF_21,
                        "[\"conversation\",\"fix-login-bug\",\"proj_abc\",\"user-1\",\"2026-12-21\"]",
                        "ses_2c4WrzCvn46X8P0oaqtxlQzqn5b"),
                Arguments.of(2, "fix-login-bug", "proj_abc", null, LAST_MS_OF_21,
                        "[\"conversation\",\"fix-login-bug\",\"proj_abc\",\"\",\"2026-12-21\"]",
                        "ses_2bukOKpFdv94B4gdzXGEsl6mWBL"),
                Arguments.of(3, "fix-login-bug", null, null, LAST_MS_OF_21,
                        "[\"conversation\",\"fix-login-bug\",\"\",\"\",\"2026-12-21\"]",
                        "ses_2bTpVmIFpy1xoPHmjaKvUicFz9r"),
                Arguments.of(4, "fix-login-bug", "proj_abc", "user-1", FIRST_MS_OF_22,
                        "[\"conversation\",\"fix-login-bug\",\"proj_abc\",\"user-1\",\"2026-12-22\"]",
                        "ses_2bgM3puT2VJNeg5e65Dca6l0l6z"),
                Arguments.of(5, "1766361600", "proj_abc", "user-1", LAST_MS_OF_21,
                        "[\"conversation\",\"1766361600\",\"proj_abc\",\"user-1\",\"2026-12-21\"]",
                        "ses_2ausTvp11ZY1BWxzrbUWSKDW5BC"),
                Arguments.of(6, "café \"quoted\" \\ back\ttab", "proj_abc", "用户", LAST_MS_OF_21,
                        "[\"conversation\",\"café \\\"quoted\\\" \\\\ back\\ttab\",\"proj_abc\",\"用户\",\"2026-12-21\"]",
                        "ses_2aWjT7FG4f96zyKq2CkavPGxaW5"),
                Arguments.of(7, "emoji-😀-slug", "proj_abc", "a/b<c>&d", LAST_MS_OF_21,
                        "[\"conversation\",\"emoji-😀-slug\",\"proj_abc\",\"a/b<c>&d\",\"2026-12-21\"]",
                        "ses_2cHZgLgHCOteN2Ix0DiV5VX5Hb0"));
    }

    @ParameterizedTest(name = "vector {0}")
    @MethodSource("appendixB")
    void appendixBVectors(int n, String value, String projectId, String actorId, OffsetDateTime time,
                          String hashInput, String sessionId) {
        assertEquals(hashInput,
                SessionIdProvider.conversationHashInput(value, projectId, actorId, time),
                "hash input of vector " + n);
        assertEquals(sessionId,
                SessionIdProvider.deriveConversationSessionId(value, projectId, actorId, time),
                "session ID of vector " + n);
    }

    @Test
    void emptyProjectAndActorEqualAbsentOnes() {
        assertEquals(
                SessionIdProvider.deriveConversationSessionId("fix-login-bug", null, null, LAST_MS_OF_21),
                SessionIdProvider.deriveConversationSessionId("fix-login-bug", "", "", LAST_MS_OF_21));
    }

    @Test
    void theDateIsTheUtcDateOfTheEventTime() {
        // 2026-12-22T01:00+02:00 is 2026-12-21T23:00Z: the UTC date, not the local one.
        OffsetDateTime local = OffsetDateTime.of(2026, 12, 22, 1, 0, 0, 0, ZoneOffset.ofHours(2));
        assertEquals("ses_2c4WrzCvn46X8P0oaqtxlQzqn5b",
                SessionIdProvider.deriveConversationSessionId("fix-login-bug", "proj_abc", "user-1", local));
    }

    @Test
    void hookModeDerivationDoesNotChange() {
        assertEquals("ses_2c919YHjbR7vTermr7VDVlJRtAM",
                SessionIdProvider.deriveSessionId("customer-session-42", "proj_abc"));
    }

    @Test
    void theHashInputIsUtf8() {
        String input = SessionIdProvider.conversationHashInput("café", "", "", LAST_MS_OF_21);
        byte[] bytes = input.getBytes(StandardCharsets.UTF_8);
        // é is two bytes in UTF-8 and not escaped as \u00e9
        assertTrue(input.contains("café"));
        assertEquals(input.length() + 1, bytes.length);
    }

    // ── JSON.stringify rules ────────────────────────────────────────────────

    @Test
    void stringifyEscapesQuoteBackslashAndControlCharactersLikeJavaScript() {
        assertEquals("\"a\\\"b\\\\c\"", JsJson.stringify("a\"b\\c"));
        assertEquals("\"\\b\\f\\n\\r\\t\"", JsJson.stringify("\b\f\n\r\t"));
        assertEquals("\"\\u0000\\u0001\\u001f\"", JsJson.stringify("\u0000\u0001\u001f"));
        assertEquals("\"\\u000b\"", JsJson.stringify("\u000b"));
    }

    @Test
    void stringifyDoesNotEscapeNonAsciiSlashOrHtmlCharacters() {
        assertEquals("\"é/<>&'\u007f\u2028\u2029😀用户\"", JsJson.stringify("é/<>&'\u007f\u2028\u2029😀用户"));
    }

    @Test
    void stringifyEscapesLoneSurrogatesLikeWellFormedJsonStringify() {
        assertEquals("\"\\ud800x\\udfff\"", JsJson.stringify("\ud800x\udfff"));
    }

    @Test
    void stringifyWritesCompactArraysAndObjectsInOrder() {
        Map<String, Object> scheme = new java.util.LinkedHashMap<>();
        scheme.put("type", "oauth2");
        scheme.put("scopes", List.of("read", "write"));
        assertEquals("[{\"type\":\"oauth2\",\"scopes\":[\"read\",\"write\"]},null,true,1.5]",
                JsJson.stringify(Arrays.asList(scheme, null, true, 1.5)));
    }

    @Test
    void numbersUseTheJavaScriptStringForm() {
        assertEquals("1766361600", JsJson.numberToString(1766361600));
        assertEquals("1766361600", JsJson.numberToString(1766361600L));
        assertEquals("1766361600", JsJson.numberToString(1766361600.0));
        assertEquals("1766361600.5", JsJson.numberToString(1766361600.5));
        assertEquals("0", JsJson.numberToString(-0.0));
        assertEquals("-3", JsJson.numberToString(-3));
        assertEquals("0.1", JsJson.numberToString(0.1));
        assertEquals("1e+21", JsJson.numberToString(1e21));
        assertEquals("123456789012345680000", JsJson.numberToString(123456789012345678901.0));
        assertEquals("1e-7", JsJson.numberToString(1e-7));
        assertEquals("0.000001", JsJson.numberToString(1e-6));
        assertEquals("1.5e+300", JsJson.numberToString(1.5e300));
        assertEquals("9007199254740992", JsJson.numberToString(new java.math.BigInteger("9007199254740993")));
        assertNull(JsJson.numberToString(Double.NaN));
        assertNull(JsJson.numberToString(Double.POSITIVE_INFINITY));
    }

    @Test
    void trimRemovesJavaScriptWhitespace() {
        assertEquals("x", JsJson.trim(" \t\n\r\u000b\f\u00a0\ufeff\u2028\u2029\u3000x\u2003 "));
        assertEquals("a b", JsJson.trim("a b"));
        assertEquals("", JsJson.trim("   "));
    }
}
