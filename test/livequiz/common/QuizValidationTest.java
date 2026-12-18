package livequiz.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Equivalence partitions and boundaries for quiz validation (FR-02, the editor and the server share it). */
class QuizValidationTest {

    private static Question q(String text, int options, int correct, int seconds) {
        List<String> opts = new ArrayList<>();
        for (int i = 0; i < options; i++) {
            opts.add("option " + (i + 1));
        }
        return new Question(text, opts, correct, seconds);
    }

    @Test
    @DisplayName("TC-V01 a normal question is valid")
    void validQuestion() {
        assertNull(q("What is 2 + 2?", 4, 1, 20).problem());
    }

    @ParameterizedTest(name = "{0} answers → valid={1}")
    @DisplayName("TC-V02 a question needs 2 to 4 answers")
    @CsvSource({"1,false", "2,true", "4,true", "5,false"})
    void optionCount(int options, boolean valid) {
        assertEquals(valid, q("Q?", options, 0, 20).problem() == null);
    }

    @ParameterizedTest(name = "{0} s → valid={1}")
    @DisplayName("TC-V03 the time limit is 5 to 120 seconds")
    @CsvSource({"4,false", "5,true", "120,true", "121,false"})
    void timeLimit(int seconds, boolean valid) {
        assertEquals(valid, q("Q?", 2, 0, seconds).problem() == null);
    }

    @ParameterizedTest(name = "correct={0} → valid={1}")
    @DisplayName("TC-V04 the correct answer must be one of the answers")
    @CsvSource({"-1,false", "0,true", "3,true", "4,false"})
    void correctIndex(int correct, boolean valid) {
        assertEquals(valid, q("Q?", 4, correct, 20).problem() == null);
    }

    @Test
    @DisplayName("TC-V05 question text: empty and 201 characters fail, 200 passes")
    void textLength() {
        assertNotNull(q("", 2, 0, 20).problem());
        assertNull(q("a".repeat(Protocol.QUESTION_TEXT_MAX), 2, 0, 20).problem());
        assertNotNull(q("a".repeat(Protocol.QUESTION_TEXT_MAX + 1), 2, 0, 20).problem());
    }

    @Test
    @DisplayName("TC-V06 an empty answer is named in the message")
    void emptyOption() {
        Question bad = new Question("Q?", List.of("yes", ""), 0, 20);

        assertEquals("Answer 2 is empty.", bad.problem());
    }

    @Test
    @DisplayName("TC-V07 a quiz needs a title and 1 to 50 questions; problems name the question")
    void quizRules() {
        Question ok = q("Q?", 2, 0, 20);
        assertNotNull(new Quiz(0, "", "", List.of(ok)).problem());
        assertNotNull(new Quiz(0, "T", "", List.of()).problem());
        assertNull(new Quiz(0, "T", "", Collections.nCopies(Protocol.MAX_QUESTIONS, ok)).problem());
        assertNotNull(new Quiz(0, "T", "", Collections.nCopies(Protocol.MAX_QUESTIONS + 1, ok)).problem());

        String problem = new Quiz(0, "T", "", List.of(ok, q("", 2, 0, 20))).problem();
        assertTrue(problem.startsWith("Question 2:"), problem);
    }

    @Test
    @DisplayName("TC-V08 a quiz survives the trip to a map and back")
    void mapRoundTrip() {
        Quiz quiz = new Quiz(7, "Title", "About", List.of(q("Q1?", 3, 2, 30), q("Q2?", 2, 0, 5)));

        Quiz back = Quiz.fromMap(livequiz.common.Json.parseObject(Json.write(quiz.toMap())));

        assertEquals(quiz.toMap(), back.toMap());
    }
}
