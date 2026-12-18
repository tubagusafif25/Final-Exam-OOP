package livequiz.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import livequiz.common.Question;
import livequiz.common.Quiz;

/** {@link QuizDao} on SQLite. Every query uses a prepared statement, so quiz text can never inject SQL. */
public final class JdbcQuizDao implements QuizDao {

    private static final String[] OPTION_COLUMNS = {"opt_a", "opt_b", "opt_c", "opt_d"};

    private final Database db;

    public JdbcQuizDao(Database db) {
        this.db = db;
    }

    @Override
    public List<Quiz> findAll() {
        return db.run(c -> {
            Map<Long, String[]> headers = new LinkedHashMap<>();
            try (Statement st = c.createStatement();
                 ResultSet rs = st.executeQuery(
                         "SELECT id, title, description FROM quiz ORDER BY updated_at DESC, id DESC")) {
                while (rs.next()) {
                    headers.put(rs.getLong(1), new String[] {rs.getString(2), rs.getString(3)});
                }
            }
            List<Quiz> result = new ArrayList<>();
            for (Map.Entry<Long, String[]> h : headers.entrySet()) {
                result.add(new Quiz(h.getKey(), h.getValue()[0], h.getValue()[1], loadQuestions(c, h.getKey())));
            }
            return result;
        });
    }

    @Override
    public Optional<Quiz> findById(long id) {
        return db.run(c -> {
            try (PreparedStatement ps = c.prepareStatement("SELECT title, description FROM quiz WHERE id = ?")) {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return Optional.empty();
                    }
                    return Optional.of(new Quiz(id, rs.getString(1), rs.getString(2), loadQuestions(c, id)));
                }
            }
        });
    }

    @Override
    public Quiz save(Quiz quiz) {
        String problem = quiz.problem();
        if (problem != null) {
            throw new DataAccessException(problem);
        }
        return db.run(c -> {
            long now = System.currentTimeMillis();
            long id = quiz.id();
            if (id > 0 && exists(c, id)) {
                try (PreparedStatement ps = c.prepareStatement(
                        "UPDATE quiz SET title = ?, description = ?, updated_at = ? WHERE id = ?")) {
                    ps.setString(1, quiz.title());
                    ps.setString(2, quiz.description());
                    ps.setLong(3, now);
                    ps.setLong(4, id);
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = c.prepareStatement("DELETE FROM question WHERE quiz_id = ?")) {
                    ps.setLong(1, id);
                    ps.executeUpdate();
                }
            } else {
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO quiz (title, description, created_at, updated_at) VALUES (?, ?, ?, ?)",
                        Statement.RETURN_GENERATED_KEYS)) {
                    ps.setString(1, quiz.title());
                    ps.setString(2, quiz.description());
                    ps.setLong(3, now);
                    ps.setLong(4, now);
                    ps.executeUpdate();
                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        keys.next();
                        id = keys.getLong(1);
                    }
                }
            }
            insertQuestions(c, id, quiz.questions());
            return quiz.withId(id);
        });
    }

    @Override
    public boolean delete(long id) {
        return db.run(c -> {
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM quiz WHERE id = ?")) {
                ps.setLong(1, id);
                return ps.executeUpdate() > 0;
            }
        });
    }

    private static boolean exists(Connection c, long id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT 1 FROM quiz WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private static void insertQuestions(Connection c, long quizId, List<Question> questions) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO question (quiz_id, position, text, opt_a, opt_b, opt_c, opt_d, correct, time_limit_s)"
                        + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            for (int i = 0; i < questions.size(); i++) {
                Question q = questions.get(i);
                List<String> options = q.options();
                ps.setLong(1, quizId);
                ps.setInt(2, i);
                ps.setString(3, q.text());
                for (int o = 0; o < OPTION_COLUMNS.length; o++) {
                    ps.setString(4 + o, o < options.size() ? options.get(o) : null);
                }
                ps.setInt(8, q.correctIndex());
                ps.setInt(9, q.timeLimitSeconds());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private static List<Question> loadQuestions(Connection c, long quizId) throws SQLException {
        List<Question> questions = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT text, opt_a, opt_b, opt_c, opt_d, correct, time_limit_s FROM question"
                        + " WHERE quiz_id = ? ORDER BY position")) {
            ps.setLong(1, quizId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    List<String> options = new ArrayList<>();
                    for (int o = 0; o < OPTION_COLUMNS.length; o++) {
                        String option = rs.getString(2 + o);
                        if (option != null) {
                            options.add(option);
                        }
                    }
                    questions.add(new Question(rs.getString(1), options, rs.getInt(6), rs.getInt(7)));
                }
            }
        }
        return questions;
    }
}
