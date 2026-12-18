package duelchat.common;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns {@link Message}s into single-line frames and back.
 *
 * <p>Frame grammar ({@code LineProtocol} strips the trailing newline first):</p>
 * <pre>
 *   frame  := CODE ( "|" arg )*
 *   arg    := ( char | escape )*
 *   escape := "\\" "\\" | "\\p" | "\\n"
 * </pre>
 *
 * <p>Escaping is what makes user text safe: a chat message containing {@code |}
 * or a newline is transmitted verbatim instead of breaking the frame. The
 * decoder is deliberately strict — an unknown escape or a dangling backslash
 * raises {@link ProtocolException} rather than guessing.</p>
 */
public final class LineCodec {

    private LineCodec() {
    }

    /** Encodes a message into a single frame (no newline included). */
    public static String encode(Message message) {
        StringBuilder sb = new StringBuilder(message.type().code());
        for (String arg : message.args()) {
            sb.append('|').append(escape(arg));
        }
        return sb.toString();
    }

    /**
     * Decodes one frame.
     *
     * @throws ProtocolException on empty frames, unknown commands, unknown
     *                           escapes, dangling escapes or a wrong arity.
     */
    public static Message decode(String frame) throws ProtocolException {
        if (frame.isEmpty()) {
            throw new ProtocolException("Empty frame");
        }
        List<String> parts = split(frame);

        String code = parts.get(0);
        MessageType type = MessageType.fromCode(code);
        if (type == null) {
            throw new ProtocolException("Unknown command '" + code + "'");
        }

        List<String> args = parts.subList(1, parts.size());
        if (type.arity() >= 0 && args.size() != type.arity()) {
            throw new ProtocolException(type.code() + " expects " + type.arity()
                    + " argument(s), got " + args.size());
        }
        return new Message(type, args.toArray(new String[0]));
    }

    /** Splits on {@code |} that is not preceded by a backslash. */
    private static List<String> split(String frame) throws ProtocolException {
        List<String> parts = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean escaped = false;

        for (int i = 0; i < frame.length(); i++) {
            char c = frame.charAt(i);
            if (escaped) {
                switch (c) {
                    case '\\':
                        current.append('\\');
                        break;
                    case 'p':
                        current.append('|');
                        break;
                    case 'n':
                        current.append('\n');
                        break;
                    default:
                        throw new ProtocolException("Unknown escape sequence '\\" + c + "'");
                }
                escaped = false;
            } else if (c == '\\') {
                escaped = true;
            } else if (c == '|') {
                parts.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        if (escaped) {
            throw new ProtocolException("Frame ends with a dangling escape");
        }
        parts.add(current.toString());
        return parts;
    }

    private static String escape(String value) {
        StringBuilder sb = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\') {
                sb.append("\\\\");
            } else if (c == '|') {
                sb.append("\\p");
            } else if (c == '\n') {
                sb.append("\\n");
            } else if (c != '\r') {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
