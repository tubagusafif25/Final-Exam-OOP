package livequiz.db;

import java.util.List;
import java.util.Optional;

import livequiz.common.Quiz;

/** Stores quizzes (FR-01). The server depends on this interface, not on JDBC. */
public interface QuizDao {

    /** All quizzes, newest first, with their questions. */
    List<Quiz> findAll();

    Optional<Quiz> findById(long id);

    /** Inserts a quiz with id 0, or replaces the quiz with the same id. Returns the saved quiz with its id. */
    Quiz save(Quiz quiz);

    /** Returns true if a quiz was deleted. Past games keep their own copy of the questions. */
    boolean delete(long id);
}
