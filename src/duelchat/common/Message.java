package duelchat.common;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * An immutable protocol frame: one {@link MessageType} plus its arguments.
 *
 * <p>Neither side ever manipulates raw strings on the wire; everything is a
 * {@code Message}, so encoding/decoding lives in exactly one place
 * ({@link LineCodec}).</p>
 */
public final class Message {

    private final MessageType type;
    private final List<String> args;

    public Message(MessageType type, String... args) {
        if (type == null) {
            throw new IllegalArgumentException("Message type must not be null");
        }
        this.type = type;
        this.args = Collections.unmodifiableList(Arrays.asList(args.clone()));
    }

    public MessageType type() {
        return type;
    }

    public List<String> args() {
        return args;
    }

    public int argCount() {
        return args.size();
    }

    /**
     * @throws IndexOutOfBoundsException when the frame is shorter than the
     *                                  caller expects (defensive: arity is
     *                                  already validated during decoding).
     */
    public String arg(int index) {
        if (index < 0 || index >= args.size()) {
            throw new IndexOutOfBoundsException(
                    type.code() + " requires argument " + index + ", got " + args.size());
        }
        return args.get(index);
    }

    /** Convenience for commands whose argument must be a number. */
    public int intArg(int index) {
        return Integer.parseInt(arg(index));
    }

    @Override
    public String toString() {
        return type.code() + (args.isEmpty() ? "" : "|" + String.join("|", args));
    }
}
