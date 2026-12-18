package livequiz.server;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Equivalence partitions and boundary values for the score rules (FR-07). */
class ScoringTest {

    @ParameterizedTest(name = "correct after {0} ms of {1} ms = {2}")
    @DisplayName("TC-S01 base points fall from 1000 to 500 over the time limit")
    @CsvSource({
            "0,     20000, 1000",   // lower boundary: instant
            "1,     20000, 1000",   // just above: rounds to 1000
            "10000, 20000, 750",    // middle
            "19999, 20000, 500",    // just under the buzzer
            "20000, 20000, 500",    // upper boundary: at the buzzer
            "25000, 20000, 500",    // beyond the limit is clamped
            "-50,   20000, 1000",   // clock skew below zero is clamped
    })
    void basePointsCorrect(long elapsed, long limit, int expected) {
        assertEquals(expected, Scoring.basePoints(true, elapsed, limit));
    }

    @Test
    @DisplayName("TC-S02 a wrong answer scores nothing however fast")
    void wrongIsZero() {
        assertEquals(0, Scoring.basePoints(false, 0, 20_000));
    }

    @Test
    @DisplayName("TC-S03 a zero time limit cannot divide by zero")
    void zeroLimit() {
        assertEquals(0, Scoring.basePoints(true, 0, 0));
    }

    @ParameterizedTest(name = "streak {0} → +{1}")
    @DisplayName("TC-S04 the streak bonus starts at 3 and is capped at 500")
    @CsvSource({"0,0", "1,0", "2,0", "3,100", "4,200", "7,500", "8,500", "100,500"})
    void streak(int streak, int expected) {
        assertEquals(expected, Scoring.streakBonus(streak));
    }
}
