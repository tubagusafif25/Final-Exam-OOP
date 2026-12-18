package livequiz.server;

/** Where finished games go. The database implements it; tests use a fake. */
@FunctionalInterface
public interface GameRecorder {

    void record(GameResult result);

    /** For tests and for running without a database. */
    GameRecorder NONE = result -> { };
}
