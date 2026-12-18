package livequiz.server;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One player in one room. The player outlives its connection: when the socket
 * drops, {@link #peer()} becomes {@code null} but the score stays, so the player
 * can rejoin with the same token (FR-10). Only {@link GameRoom} changes it,
 * always while holding the room's lock.
 */
public final class Player {

    /** What one player answered to one question. */
    public record Answer(int questionIndex, int choice, boolean correct, long elapsedMs, int points) {
    }

    private final int id;
    private final String name;
    private final String token;
    private Peer peer;
    private int score;
    private int streak;
    private int correctCount;
    private long correctTimeMs;
    private int lastPoints;
    private int previousRank;
    private final Map<Integer, Answer> answers = new LinkedHashMap<>();

    Player(int id, String name, String token, Peer peer) {
        this.id = id;
        this.name = name;
        this.token = token;
        this.peer = peer;
    }

    public int id() {
        return id;
    }

    public String name() {
        return name;
    }

    public String token() {
        return token;
    }

    public Peer peer() {
        return peer;
    }

    public boolean isConnected() {
        return peer != null;
    }

    public int score() {
        return score;
    }

    public int streak() {
        return streak;
    }

    public int correctCount() {
        return correctCount;
    }

    /** Total time spent on correct answers: the tie-breaker on the podium. */
    public long correctTimeMs() {
        return correctTimeMs;
    }

    public int lastPoints() {
        return lastPoints;
    }

    public int previousRank() {
        return previousRank;
    }

    public Map<Integer, Answer> answers() {
        return Collections.unmodifiableMap(answers);
    }

    public boolean hasAnswered(int questionIndex) {
        return answers.containsKey(questionIndex);
    }

    public Answer answerTo(int questionIndex) {
        return answers.get(questionIndex);
    }

    // -------------------------------------------------- changed by GameRoom only

    void attach(Peer newPeer) {
        this.peer = newPeer;
    }

    void detach() {
        this.peer = null;
    }

    void recordChoice(int questionIndex, int choice, long elapsedMs) {
        answers.put(questionIndex, new Answer(questionIndex, choice, false, elapsedMs, 0));
    }

    /** Scores this player's answer (or lack of one) once the question closes. */
    void settle(int questionIndex, int correctChoice, long limitMs) {
        Answer chosen = answers.get(questionIndex);
        boolean correct = chosen != null && chosen.choice() == correctChoice;
        if (correct) {
            streak++;
            correctCount++;
            correctTimeMs += chosen.elapsedMs();
            lastPoints = Scoring.basePoints(true, chosen.elapsedMs(), limitMs) + Scoring.streakBonus(streak);
        } else {
            streak = 0;
            lastPoints = 0;
        }
        score += lastPoints;
        if (chosen != null) {
            answers.put(questionIndex, new Answer(questionIndex, chosen.choice(), correct, chosen.elapsedMs(), lastPoints));
        }
    }

    void rememberRank(int rank) {
        this.previousRank = rank;
    }

    void send(livequiz.common.Message message) {
        Peer current = peer;
        if (current != null) {
            current.send(message);
        }
    }
}
