package livequiz.server;

import java.util.List;

import livequiz.common.Quiz;

/**
 * Everything about a finished game that is worth keeping in the database (FR-14).
 * It holds the quiz as it was played, so editing the quiz later never changes old results.
 */
public record GameResult(Quiz quiz, String pin, long startedAt, long endedAt, int questionsPlayed,
                         List<PlayerResult> players) {

    public record PlayerResult(String name, int score, int rank, int correctCount, List<Player.Answer> answers) {
    }
}
