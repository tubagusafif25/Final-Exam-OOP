package duelchat.server;

/**
 * A rejected command: the message is safe to show to the client verbatim
 * (validation messages never contain stack traces or internal paths).
 */
public final class CommandException extends Exception {

    private static final long serialVersionUID = 1L;

    public CommandException(String message) {
        super(message);
    }
}
