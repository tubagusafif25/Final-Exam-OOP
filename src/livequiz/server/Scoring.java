package livequiz.server;

/**
 * Score rules (FR-07). Pure functions, so they are easy to unit test with
 * equivalence partitions and boundary values.
 */
public final class Scoring {

    private Scoring() {
    }

    /** Points for an instant correct answer. */
    public static final int MAX_POINTS = 1000;
    /** A correct answer at the very last moment still earns half. */
    public static final int MIN_CORRECT_POINTS = MAX_POINTS / 2;
    /** Streak bonus starts at this many correct answers in a row. */
    public static final int STREAK_START = 3;
    public static final int STREAK_STEP = 100;
    public static final int STREAK_CAP = 500;

    /**
     * Points for one answer, before any streak bonus.
     * {@code round(1000 × (1 − elapsed / limit / 2))}: 1000 at once, 500 at the buzzer, 0 if wrong.
     */
    public static int basePoints(boolean correct, long elapsedMs, long limitMs) {
        if (!correct || limitMs <= 0) {
            return 0;
        }
        double fractionUsed = Math.min(1.0, Math.max(0.0, (double) elapsedMs / limitMs));
        return (int) Math.round(MAX_POINTS * (1.0 - fractionUsed / 2.0));
    }

    /**
     * Bonus for a streak of correct answers, counting the current one.
     * 1–2 in a row: 0. 3: +100, 4: +200 … capped at +500.
     */
    public static int streakBonus(int streak) {
        if (streak < STREAK_START) {
            return 0;
        }
        return Math.min(STREAK_CAP, (streak - STREAK_START + 1) * STREAK_STEP);
    }
}
