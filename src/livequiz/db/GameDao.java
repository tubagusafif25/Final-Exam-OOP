package livequiz.db;

import java.util.List;
import java.util.Map;

import livequiz.server.GameRecorder;

/** Stores finished games and reads them back for the history screen (FR-13, FR-14). */
public interface GameDao extends GameRecorder {

    /**
     * One map per game, newest first, with: id, quizTitle, pin, startedAt, endedAt,
     * playerCount, questionCount, winner, winnerScore, accuracy (0–100) and
     * questions (a list of {position, text, correctRate, avgMs}).
     */
    List<Map<String, Object>> listGames();

    /** The game as CSV: one row per player, one column per question. Throws if the game does not exist. */
    String exportCsv(long gameId);
}
