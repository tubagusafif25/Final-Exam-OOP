package livequiz.server;

/** The states of a {@link GameRoom}. See the state diagram in the report. */
public enum RoomPhase {
    /** Players can join with the PIN. */
    LOBBY,
    /** "Get ready": 3 seconds before each question. */
    COUNTDOWN,
    /** A question is live and answers are accepted. */
    QUESTION,
    /** Time is up: the correct answer and how many chose each option. */
    REVEAL,
    /** Scores after the question; the host moves on with NEXT. */
    LEADERBOARD,
    /** The game is over and the result is saved. */
    PODIUM,
    /** The room no longer exists. */
    CLOSED;

    /** True between START and the podium: the phases in which a missing host pauses the game. */
    public boolean isPlaying() {
        return this == COUNTDOWN || this == QUESTION || this == REVEAL || this == LEADERBOARD;
    }
}
