package livequiz.server;

import java.util.List;

import livequiz.common.Question;
import livequiz.common.Quiz;

/** Small quizzes for tests. */
public final class TestQuizzes {

    private TestQuizzes() {
    }

    /** Two questions, 10 s each; the correct answers are 1 then 0. */
    public static Quiz twoQuestions() {
        return new Quiz(1, "Test quiz", "", List.of(
                new Question("2 + 2 = ?", List.of("3", "4", "5"), 1, 10),
                new Question("Java is…", List.of("a language", "an island only"), 0, 10)));
    }
}
