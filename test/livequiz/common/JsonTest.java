package livequiz.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The hand-written JSON codec: round trips, escapes and malformed input. */
class JsonTest {

    @Test
    @DisplayName("TC-J01 objects, lists, numbers, booleans and null survive a round trip")
    void roundTrip() {
        Map<String, Object> in = new LinkedHashMap<>();
        in.put("s", "hello");
        in.put("n", 42L);
        in.put("d", 1.5);
        in.put("b", true);
        in.put("z", null);
        in.put("list", List.of(1L, "two", false));
        in.put("nested", Map.of("k", "v"));

        Object out = Json.parse(Json.write(in));

        assertEquals(in, out);
    }

    @Test
    @DisplayName("TC-J02 quotes, backslashes, newlines, emoji and non-Latin text are escaped safely")
    void escapes() {
        String tricky = "say \"hi\"\\ \n\t tab 🔥 ❤ Ñandú 日本";

        String json = Json.write(tricky);

        assertTrue(!json.contains("\n"), "a message must stay on one line");
        assertEquals(tricky, Json.parse(json));
    }

    @Test
    @DisplayName("TC-J03 \\u escapes and surrogate pairs are decoded")
    void unicodeEscapes() {
        assertEquals("A😀", Json.parse("\"\\u0041\\ud83d\\ude00\""));
    }

    @ParameterizedTest
    @DisplayName("TC-J04 malformed JSON throws ProtocolException, never anything else")
    @ValueSource(strings = {"", "{", "{\"a\":}", "[1,2", "{\"a\" 1}", "tru", "\"open", "{} extra", "01x", "{\"a\":1,}"})
    void malformed(String text) {
        assertThrows(ProtocolException.class, () -> Json.parse(text));
    }

    @Test
    @DisplayName("TC-J05 deeply nested input is refused instead of overflowing the stack")
    void deepNesting() {
        String deep = "[".repeat(10_000) + "]".repeat(10_000);

        assertThrows(ProtocolException.class, () -> Json.parse(deep));
    }
}
