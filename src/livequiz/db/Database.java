package livequiz.db;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

import livequiz.common.Question;
import livequiz.common.Quiz;

/**
 * The SQLite database: one file, one connection, shared by the DAOs.
 *
 * <p>SQLite allows one writer at a time, so every use of the connection goes through
 * {@link #run}, which holds this object's lock and wraps the work in a transaction.
 * The game itself never waits on the database: a room only reads its quiz when it is
 * created and writes once, at the podium.
 */
public final class Database implements AutoCloseable {

    /** The work done inside one transaction. */
    @FunctionalInterface
    public interface Work<T> {
        T apply(Connection connection) throws SQLException;
    }

    private static final String[] SCHEMA = {
        """
        CREATE TABLE IF NOT EXISTS quiz (
            id          INTEGER PRIMARY KEY AUTOINCREMENT,
            title       TEXT    NOT NULL,
            description TEXT    NOT NULL DEFAULT '',
            created_at  INTEGER NOT NULL,
            updated_at  INTEGER NOT NULL
        )""",
        """
        CREATE TABLE IF NOT EXISTS question (
            id           INTEGER PRIMARY KEY AUTOINCREMENT,
            quiz_id      INTEGER NOT NULL REFERENCES quiz(id) ON DELETE CASCADE,
            position     INTEGER NOT NULL,
            text         TEXT    NOT NULL,
            opt_a        TEXT    NOT NULL,
            opt_b        TEXT    NOT NULL,
            opt_c        TEXT,
            opt_d        TEXT,
            correct      INTEGER NOT NULL CHECK (correct BETWEEN 0 AND 3),
            time_limit_s INTEGER NOT NULL,
            UNIQUE (quiz_id, position)
        )""",
        """
        CREATE TABLE IF NOT EXISTS game (
            id             INTEGER PRIMARY KEY AUTOINCREMENT,
            quiz_id        INTEGER REFERENCES quiz(id) ON DELETE SET NULL,
            quiz_title     TEXT    NOT NULL,
            pin            TEXT    NOT NULL,
            started_at     INTEGER NOT NULL,
            ended_at       INTEGER NOT NULL,
            question_count INTEGER NOT NULL
        )""",
        """
        CREATE TABLE IF NOT EXISTS game_question (
            id       INTEGER PRIMARY KEY AUTOINCREMENT,
            game_id  INTEGER NOT NULL REFERENCES game(id) ON DELETE CASCADE,
            position INTEGER NOT NULL,
            text     TEXT    NOT NULL,
            correct  INTEGER NOT NULL,
            UNIQUE (game_id, position)
        )""",
        """
        CREATE TABLE IF NOT EXISTS player (
            id            INTEGER PRIMARY KEY AUTOINCREMENT,
            game_id       INTEGER NOT NULL REFERENCES game(id) ON DELETE CASCADE,
            nickname      TEXT    NOT NULL,
            final_score   INTEGER NOT NULL,
            final_rank    INTEGER NOT NULL,
            correct_count INTEGER NOT NULL
        )""",
        """
        CREATE TABLE IF NOT EXISTS answer (
            id        INTEGER PRIMARY KEY AUTOINCREMENT,
            player_id INTEGER NOT NULL REFERENCES player(id) ON DELETE CASCADE,
            position  INTEGER NOT NULL,
            choice    INTEGER NOT NULL,
            correct   INTEGER NOT NULL,
            ms_taken  INTEGER NOT NULL,
            points    INTEGER NOT NULL
        )""",
        "CREATE INDEX IF NOT EXISTS idx_question_quiz ON question(quiz_id)",
        "CREATE INDEX IF NOT EXISTS idx_player_game ON player(game_id)",
        "CREATE INDEX IF NOT EXISTS idx_answer_player ON answer(player_id)",
        "CREATE INDEX IF NOT EXISTS idx_game_question_game ON game_question(game_id)"
    };

    private final Connection connection;

    private Database(Connection connection) {
        this.connection = connection;
    }

    /** Opens (or creates) the database file, creates the tables and adds sample quizzes if there are none. */
    public static Database open(String path) {
        try {
            File file = new File(path);
            File parent = file.getAbsoluteFile().getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                throw new DataAccessException("Could not create folder " + parent);
            }
            Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file.getPath());
            try (Statement st = connection.createStatement()) {
                st.execute("PRAGMA foreign_keys = ON");
                st.execute("PRAGMA journal_mode = WAL");
                st.execute("PRAGMA busy_timeout = 5000");
            }
            Database db = new Database(connection);
            db.createSchema();
            db.seedIfEmpty();
            return db;
        } catch (SQLException e) {
            throw new DataAccessException("Could not open the database at " + path + ": " + e.getMessage(), e);
        }
    }

    /** Runs {@code work} in one transaction: everything is saved, or nothing is. */
    public synchronized <T> T run(Work<T> work) {
        try {
            connection.setAutoCommit(false);
            try {
                T result = work.apply(connection);
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new DataAccessException("Database error: " + e.getMessage(), e);
        }
    }

    private void createSchema() {
        run(c -> {
            try (Statement st = c.createStatement()) {
                for (String sql : SCHEMA) {
                    st.execute(sql);
                }
            }
            return null;
        });
    }

    private void seedIfEmpty() {
        int count = run(c -> {
            try (Statement st = c.createStatement(); var rs = st.executeQuery("SELECT COUNT(*) FROM quiz")) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        });
        if (count == 0) {
            JdbcQuizDao quizzes = new JdbcQuizDao(this);
            for (Quiz quiz : SampleQuizzes.all()) {
                quizzes.save(quiz);
            }
        }
    }

    @Override
    public synchronized void close() {
        try {
            connection.close();
        } catch (SQLException e) {
            System.err.println("[db] close failed: " + e.getMessage());
        }
    }

    /** The quizzes a new installation starts with, so the app can be demonstrated straight away. */
    static final class SampleQuizzes {
        private SampleQuizzes() {
        }

        static List<Quiz> all() {
            return List.of(oopBasics(), networking());
        }

        private static Quiz oopBasics() {
            return new Quiz(0, "OOP Basics in Java", "Classes, inheritance, interfaces and more.", List.of(
                    new Question("Which keyword stops a class from being inherited?",
                            List.of("static", "final", "abstract", "private"), 1, 20),
                    new Question("A class can implement how many interfaces?",
                            List.of("Only one", "Up to two", "As many as it needs", "None"), 2, 15),
                    new Question("Which principle hides an object's data behind methods?",
                            List.of("Inheritance", "Polymorphism", "Encapsulation", "Abstraction"), 2, 20),
                    new Question("Method overriding happens…",
                            List.of("In the same class", "In a subclass", "Only in interfaces", "Only for static methods"), 1, 20),
                    new Question("An abstract class can be instantiated with new.",
                            List.of("True", "False"), 1, 10),
                    new Question("Which collection keeps keys unique and maps them to values?",
                            List.of("ArrayList", "HashMap", "LinkedList", "Stack"), 1, 15),
                    new Question("What does SRP stand for?",
                            List.of("Single Responsibility Principle", "Simple Reuse Pattern",
                                    "Static Reference Pointer", "Shared Resource Policy"), 0, 20),
                    new Question("Which Swing method safely updates the GUI from another thread?",
                            List.of("Thread.sleep", "SwingUtilities.invokeLater", "System.gc", "repaint only"), 1, 25)));
        }

        private static Quiz networking() {
            return new Quiz(0, "Sockets and Networking", "TCP, UDP and client-server basics.", List.of(
                    new Question("Which protocol guarantees ordered, reliable delivery?",
                            List.of("UDP", "TCP", "ICMP", "ARP"), 1, 15),
                    new Question("In Java, which class waits for incoming TCP connections?",
                            List.of("Socket", "ServerSocket", "DatagramSocket", "URLConnection"), 1, 20),
                    new Question("What does a heartbeat message help detect?",
                            List.of("Typos", "A dead connection", "Slow CPUs", "Full disks"), 1, 15),
                    new Question("Port numbers range from 0 to…",
                            List.of("1023", "8080", "65535", "99999"), 2, 15),
                    new Question("UDP broadcast is useful for…",
                            List.of("Finding servers on the LAN", "Encrypting data",
                                    "Compressing files", "Sorting lists"), 0, 20)));
        }
    }
}
