package livequiz.server;

/** A request a room refuses, with an error code the client understands and a plain-language reason. */
public class RoomException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final String code;

    public RoomException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String code() {
        return code;
    }
}
