package duelchat.common;

import java.util.HashMap;
import java.util.Map;

/**
 * Every command understood by the wire protocol.
 *
 * <p>Each constant carries three things the implementation relies on:</p>
 * <ul>
 *   <li>{@code code} – the literal token sent on the wire (e.g. {@code LOGIN});</li>
 *   <li>{@code direction} – who is allowed to send it. The server rejects any
 *       frame whose direction is {@link Direction#SERVER_TO_CLIENT}, and the
 *       client refuses to send one, which turns protocol misuse into a clean
 *       {@code ERR} instead of undefined behaviour;</li>
 *   <li>{@code arity} – the exact number of {@code |}-separated arguments that
 *       must follow the code ({@code -1} means "any number").</li>
 * </ul>
 */
public enum MessageType {

    // ---- client -> server -------------------------------------------------
    LOGIN("LOGIN", Direction.CLIENT_TO_SERVER, 2),
    REGISTER("REGISTER", Direction.CLIENT_TO_SERVER, 2),
    LOGOUT("LOGOUT", Direction.CLIENT_TO_SERVER, 0),
    CHAT("CHAT", Direction.CLIENT_TO_SERVER, 1),
    USER_LIST("USER_LIST", Direction.CLIENT_TO_SERVER, 0),
    HISTORY("HISTORY", Direction.CLIENT_TO_SERVER, 0),
    INVITE("INVITE", Direction.CLIENT_TO_SERVER, 1),
    ACCEPT("ACCEPT", Direction.CLIENT_TO_SERVER, 1),
    DECLINE("DECLINE", Direction.CLIENT_TO_SERVER, 1),
    MOVE("MOVE", Direction.CLIENT_TO_SERVER, 2),
    REMATCH("REMATCH", Direction.CLIENT_TO_SERVER, 0),
    FORFEIT("FORFEIT", Direction.CLIENT_TO_SERVER, 0),
    LEAVE_GAME("LEAVE_GAME", Direction.CLIENT_TO_SERVER, 0),
    PING("PING", Direction.CLIENT_TO_SERVER, 0),

    // ---- server -> client -------------------------------------------------
    OK("OK", Direction.SERVER_TO_CLIENT, -1),
    ERR("ERR", Direction.SERVER_TO_CLIENT, 1),
    NOTICE("NOTICE", Direction.SERVER_TO_CLIENT, 1),
    USERS("USERS", Direction.SERVER_TO_CLIENT, 1),
    JOIN("JOIN", Direction.SERVER_TO_CLIENT, 1),
    LEAVE("LEAVE", Direction.SERVER_TO_CLIENT, 1),
    MESSAGE("MESSAGE", Direction.SERVER_TO_CLIENT, 2),
    INVITATION("INVITATION", Direction.SERVER_TO_CLIENT, 1),
    GAME_START("GAME_START", Direction.SERVER_TO_CLIENT, 3),
    BOARD("BOARD", Direction.SERVER_TO_CLIENT, 3),
    GAME_OVER("GAME_OVER", Direction.SERVER_TO_CLIENT, 3),
    GAME_CLOSED("GAME_CLOSED", Direction.SERVER_TO_CLIENT, 1),
    GAME_EVENT("GAME_EVENT", Direction.SERVER_TO_CLIENT, 1),
    PONG("PONG", Direction.SERVER_TO_CLIENT, 0),
    SERVER_STOP("SERVER_STOP", Direction.SERVER_TO_CLIENT, 1);

    /** Which peer is allowed to originate this command. */
    public enum Direction {CLIENT_TO_SERVER, SERVER_TO_CLIENT}

    private static final Map<String, MessageType> BY_CODE = new HashMap<>();

    static {
        for (MessageType type : values()) {
            if (BY_CODE.put(type.code, type) != null) {
                throw new IllegalStateException("Duplicate protocol code: " + type.code);
            }
        }
    }

    private final String code;
    private final Direction direction;
    private final int arity;

    MessageType(String code, Direction direction, int arity) {
        this.code = code;
        this.direction = direction;
        this.arity = arity;
    }

    public String code() {
        return code;
    }

    public Direction direction() {
        return direction;
    }

    /** Expected argument count, or {@code -1} when it is variable. */
    public int arity() {
        return arity;
    }

    /**
     * Looks a wire token up. The protocol is case sensitive on purpose:
     * {@code login} is a protocol violation, {@code LOGIN} is not.
     *
     * @return the matching type, or {@code null} if the token is unknown.
     */
    public static MessageType fromCode(String code) {
        return BY_CODE.get(code);
    }
}
