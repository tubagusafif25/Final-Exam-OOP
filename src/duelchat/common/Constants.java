package duelchat.common;

/**
 * Shared constants for both sides of the connection.
 */
public final class Constants {

    /** Default TCP port. Derived from the author's NRP (5025251083). */
    public static final int DEFAULT_PORT = 50252;

    /** Usernames: 3-16 chars, letters/digits/underscore only. */
    public static final int MIN_USERNAME = 3;
    public static final int MAX_USERNAME = 16;

    /** Password policy. */
    public static final int MIN_PASSWORD = 6;
    public static final int MAX_PASSWORD = 64;

    /** A chat line is at most this many characters. */
    public static final int MAX_CHAT = 400;

    /** Hard limit on a single protocol frame, in characters. */
    public static final int MAX_FRAME = 8192;

    /** How many past chat messages are replayed when a user logs in. */
    public static final int HISTORY_LIMIT = 100;

    /** Milliseconds a client waits for the server banner before giving up. */
    public static final int CONNECT_TIMEOUT_MS = 5000;

    private Constants() {
    }
}
