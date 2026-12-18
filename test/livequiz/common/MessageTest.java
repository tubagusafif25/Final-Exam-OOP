package livequiz.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The protocol envelope: one JSON object per line with a "t" type field. */
class MessageTest {

    @Test
    @DisplayName("TC-P01 a message is written as one line and read back the same")
    void roundTrip() {
        Message out = Message.of(MessageType.ANSWER).with("index", 2).with("choice", 3);

        Message in = Message.parse(out.toLine());

        assertEquals(MessageType.ANSWER, in.type());
        assertEquals(2, in.getInt("index", -1));
        assertEquals(3, in.getInt("choice", -1));
        assertEquals(out.toLine(), in.toLine());
    }

    @Test
    @DisplayName("TC-P02 the wire format starts with the type")
    void wireFormat() {
        assertEquals("{\"t\":\"JOIN\",\"pin\":\"1234\",\"name\":\"Ana\"}",
                Message.of(MessageType.JOIN).with("pin", "1234").with("name", "Ana").toLine());
    }

    @Test
    @DisplayName("TC-P03 missing or wrongly typed fields fall back to the default")
    void typedGetters() {
        Message m = Message.parse("{\"t\":\"ANSWER\",\"index\":\"two\"}");

        assertEquals(-1, m.getInt("index", -1));
        assertEquals("x", m.getString("missing", "x"));
        assertEquals(List.of(), m.getObjects("missing"));
    }

    @Test
    @DisplayName("TC-P04 bad envelopes are refused with ProtocolException")
    void badEnvelopes() {
        for (String line : new String[] {"", "   ", "[]", "{}", "{\"t\":5}", "{\"t\":\"FLY\"}", "not json"}) {
            assertThrows(ProtocolException.class, () -> Message.parse(line), line);
        }
    }

    @Test
    @DisplayName("TC-P05 a line over 256 KiB is refused before it is parsed")
    void tooLong() {
        String huge = "{\"t\":\"CHAT\",\"text\":\"" + "a".repeat(Protocol.MAX_LINE_LENGTH) + "\"}";

        assertThrows(ProtocolException.class, () -> Message.parse(huge));
    }
}
