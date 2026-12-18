package livequiz.common;

/** Constants shared by the client and the server. Changing one here changes both sides. */
public final class Protocol {

    private Protocol() {
    }

    public static final String VERSION = "1.0";
    public static final String APP_NAME = "liveQuiz";

    public static final int DEFAULT_TCP_PORT = 5555;
    public static final int DISCOVERY_PORT = 4446;
    public static final String DISCOVERY_REQUEST = "LIVEQUIZ_DISCOVER";
    public static final String DISCOVERY_REPLY = "LIVEQUIZ_HERE";

    /** The client sends PING this often; the server answers PONG. */
    public static final int HEARTBEAT_INTERVAL_MS = 5_000;
    /** A connection that has been silent this long is treated as dead (NFR-02). */
    public static final int CONNECTION_TIMEOUT_MS = 15_000;

    /** A longer line is rejected before it is parsed, so one client cannot exhaust server memory. */
    public static final int MAX_LINE_LENGTH = 256 * 1024;

    public static final int PIN_LENGTH = 4;
    public static final int NAME_MIN_LENGTH = 1;
    public static final int NAME_MAX_LENGTH = 16;
    public static final int MAX_PLAYERS_PER_ROOM = 60;
    public static final int CHAT_MAX_LENGTH = 200;

    public static final int MIN_OPTIONS = 2;
    public static final int MAX_OPTIONS = 4;
    public static final int MIN_TIME_LIMIT_S = 5;
    public static final int MAX_TIME_LIMIT_S = 120;
    public static final int DEFAULT_TIME_LIMIT_S = 20;
    public static final int MAX_QUESTIONS = 50;
    public static final int QUESTION_TEXT_MAX = 200;
    public static final int OPTION_TEXT_MAX = 80;
    public static final int TITLE_MAX = 60;

    /** The reactions a player may send; anything else is ignored. */
    public static final String[] REACTIONS = {"👏", "😂", "😮", "🔥", "💀", "❤"};

    /** Error codes carried by {@link MessageType#ERROR}. */
    public static final class Errors {
        private Errors() {
        }

        public static final String BAD_MESSAGE = "BAD_MESSAGE";
        public static final String NOT_ALLOWED = "NOT_ALLOWED";
        public static final String NO_SUCH_ROOM = "NO_SUCH_ROOM";
        public static final String NAME_TAKEN = "NAME_TAKEN";
        public static final String BAD_NAME = "BAD_NAME";
        public static final String ROOM_FULL = "ROOM_FULL";
        public static final String GAME_STARTED = "GAME_STARTED";
        public static final String BAD_TOKEN = "BAD_TOKEN";
        public static final String INVALID_QUIZ = "INVALID_QUIZ";
        public static final String NOT_FOUND = "NOT_FOUND";
        public static final String TOO_LATE = "TOO_LATE";
        public static final String NO_PLAYERS = "NO_PLAYERS";
        public static final String SERVER_ERROR = "SERVER_ERROR";
    }
}
