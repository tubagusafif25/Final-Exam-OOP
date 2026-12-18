package duelchat.common;

/**
 * Raised when a frame cannot be parsed or violates the protocol contract
 * (unknown command, wrong number of arguments, bad escape sequence, ...).
 *
 * <p>The server answers such frames with an {@code ERR} message instead of
 * dropping the connection, so a buggy client can recover.</p>
 */
public class ProtocolException extends Exception {

    private static final long serialVersionUID = 1L;

    public ProtocolException(String message) {
        super(message);
    }
}
