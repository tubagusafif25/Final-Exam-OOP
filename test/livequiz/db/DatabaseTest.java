package livequiz.db;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import livequiz.common.Question;
import livequiz.common.Quiz;
import livequiz.server.GameResult;
import livequiz.server.GameResult.PlayerResult;

/** DAO tests against a real SQLite file in a temporary folder. */
class DatabaseTest {

    private Path dir;
    private Database db;
    private JdbcQuizDao quizzes;
    private JdbcGameDao games;

    @BeforeEach
    void open() throws Exception {
        dir = Files.createTempDirectory("livequiz-db");
        db = Database.open(dir.resolve("test.db").toString());
        quizzes = new JdbcQuizDao(db);
        games = new JdbcGameDao(db);
    }

    @AfterEach
    void close() throws Exception {
        db.close();
        for (File f : dir.toFile().listFiles()) {
            f.delete();
        }
        Files.deleteIfExists(dir);
    }

    private static Quiz sample() {
        return new Quiz(0, "DB quiz", "desc", List.of(
                new Question("One?", List.of("a", "b"), 0, 10),
                new Question("Two, with \"quotes\", commas?", List.of("x", "y", "z"), 2, 15)));
    }

    @Test
    @DisplayName("TC-D01 a new database has the two sample quizzes")
    void seeded() {
        List<Quiz> all = quizzes.findAll();

        assertEquals(2, all.size());
        assertTrue(all.stream().anyMatch(q -> q.title().equals("OOP Basics in Java")));
    }

    @Test
    @DisplayName("TC-D02 save gives an id; find returns the same quiz")
    void saveAndFind() {
        Quiz saved = quizzes.save(sample());

        Quiz found = quizzes.findById(saved.id()).orElseThrow();

        assertTrue(saved.id() > 0);
        assertEquals(sample().withId(saved.id()).toMap(), found.toMap());
    }

    @Test
    @DisplayName("TC-D03 saving again with the same id updates instead of copying")
    void update() {
        Quiz saved = quizzes.save(sample());
        Quiz edited = new Quiz(saved.id(), "Renamed", "", List.of(new Question("Only", List.of("a", "b"), 1, 5)));

        quizzes.save(edited);

        assertEquals(3, quizzes.findAll().size());
        Quiz found = quizzes.findById(saved.id()).orElseThrow();
        assertEquals("Renamed", found.title());
        assertEquals(1, found.size());
    }

    @Test
    @DisplayName("TC-D04 delete removes the quiz; deleting twice returns false")
    void delete() {
        Quiz saved = quizzes.save(sample());

        assertTrue(quizzes.delete(saved.id()));
        assertFalse(quizzes.delete(saved.id()));
        assertTrue(quizzes.findById(saved.id()).isEmpty());
    }

    @Test
    @DisplayName("TC-D05 a finished game is listed in history and exported as CSV")
    void recordAndExport() {
        Quiz quiz = quizzes.save(sample());
        GameResult result = new GameResult(quiz, "4321", 1_000, 61_000, 2, List.of(
                new PlayerResult("Ana, \"the best\"", 1750, 1, 2, List.of(
                        new livequiz.server.Player.Answer(0, 0, true, 1000, 950),
                        new livequiz.server.Player.Answer(1, 2, true, 2000, 800))),
                new PlayerResult("Ben", 0, 2, 0, List.of())));

        games.record(result);
        List<Map<String, Object>> list = games.listGames();
        long id = ((Number) list.get(0).get("id")).longValue();
        String csv = games.exportCsv(id);

        assertEquals(1, list.size());
        assertEquals("Ana, \"the best\"", list.get(0).get("winner"));
        String[] lines = csv.split("\r?\n");
        assertEquals("Rank,Name,Score,Correct,Q1 points,Q2 points", lines[0]);
        assertEquals("1,\"Ana, \"\"the best\"\"\",1750,2,950,800", lines[1], "commas and quotes are escaped");
        assertEquals("2,Ben,0,0,-,-", lines[2], "an unanswered question shows a dash");
    }

    @Test
    @DisplayName("TC-D06 exporting a game that does not exist raises DataAccessException")
    void exportMissing() {
        assertThrows(DataAccessException.class, () -> games.exportCsv(999));
    }

    @Test
    @DisplayName("TC-D07 data survives closing and reopening the file")
    void persistence() {
        quizzes.save(sample());
        db.close();

        db = Database.open(dir.resolve("test.db").toString());

        assertEquals(3, new JdbcQuizDao(db).findAll().size(), "and the samples are not added twice");
    }
}
