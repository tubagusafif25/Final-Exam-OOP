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

import livequiz.common.Question;
import livequiz.server.GameResult;
import livequiz.server.Player;

/** {@link GameDao} on SQLite. */
public final class JdbcGameDao implements GameDao {

    private final Database db;

    public JdbcGameDao(Database db) {
        this.db = db;
    }

    // ============================================================ saving

    @Override
    public void record(GameResult result) {
        db.run(c -> {
            long gameId = insertGame(c, result);
            insertGameQuestions(c, gameId, result);
            for (GameResult.PlayerResult player : result.players()) {
                long playerId = insertPlayer(c, gameId, player);
                insertAnswers(c, playerId, player.answers());
            }
            return gameId;
        });
    }

    private static long insertGame(Connection c, GameResult r) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO game (quiz_id, quiz_title, pin, started_at, ended_at, question_count)"
                        + " VALUES (?, ?, ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS)) {
            if (r.quiz().id() > 0 && quizExists(c, r.quiz().id())) {
                ps.setLong(1, r.quiz().id());
            } else {
                ps.setNull(1, java.sql.Types.INTEGER);
            }
            ps.setString(2, r.quiz().title());
            ps.setString(3, r.pin());
            ps.setLong(4, r.startedAt());
            ps.setLong(5, r.endedAt());
            ps.setInt(6, r.questionsPlayed());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    private static boolean quizExists(Connection c, long quizId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT 1 FROM quiz WHERE id = ?")) {
            ps.setLong(1, quizId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private static void insertGameQuestions(Connection c, long gameId, GameResult r) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO game_question (game_id, position, text, correct) VALUES (?, ?, ?, ?)")) {
            for (int i = 0; i < r.questionsPlayed() && i < r.quiz().size(); i++) {
                Question q = r.quiz().question(i);
                ps.setLong(1, gameId);
                ps.setInt(2, i);
                ps.setString(3, q.text());
                ps.setInt(4, q.correctIndex());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private static long insertPlayer(Connection c, long gameId, GameResult.PlayerResult p) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO player (game_id, nickname, final_score, final_rank, correct_count) VALUES (?, ?, ?, ?, ?)",
                Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, gameId);
            ps.setString(2, p.name());
            ps.setInt(3, p.score());
            ps.setInt(4, p.rank());
            ps.setInt(5, p.correctCount());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    private static void insertAnswers(Connection c, long playerId, List<Player.Answer> answers) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO answer (player_id, position, choice, correct, ms_taken, points) VALUES (?, ?, ?, ?, ?, ?)")) {
            for (Player.Answer a : answers) {
                ps.setLong(1, playerId);
                ps.setInt(2, a.questionIndex());
                ps.setInt(3, a.choice());
                ps.setInt(4, a.correct() ? 1 : 0);
                ps.setLong(5, a.elapsedMs());
                ps.setInt(6, a.points());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    // ============================================================ reading

    @Override
    public List<Map<String, Object>> listGames() {
        return db.run(c -> {
            List<Map<String, Object>> games = new ArrayList<>();
            String sql = """
                    SELECT g.id, g.quiz_title, g.pin, g.started_at, g.ended_at, g.question_count,
                           (SELECT COUNT(*) FROM player p WHERE p.game_id = g.id) AS players,
                           (SELECT nickname FROM player p WHERE p.game_id = g.id AND p.final_rank = 1) AS winner,
                           (SELECT final_score FROM player p WHERE p.game_id = g.id AND p.final_rank = 1) AS winner_score
                    FROM game g ORDER BY g.ended_at DESC, g.id DESC LIMIT 200""";
            try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
                while (rs.next()) {
                    Map<String, Object> g = new LinkedHashMap<>();
                    g.put("id", rs.getLong("id"));
                    g.put("quizTitle", rs.getString("quiz_title"));
                    g.put("pin", rs.getString("pin"));
                    g.put("startedAt", rs.getLong("started_at"));
                    g.put("endedAt", rs.getLong("ended_at"));
                    g.put("questionCount", rs.getInt("question_count"));
                    g.put("playerCount", rs.getInt("players"));
                    g.put("winner", rs.getString("winner"));
                    g.put("winnerScore", rs.getInt("winner_score"));
                    games.add(g);
                }
            }
            for (Map<String, Object> g : games) {
                List<Map<String, Object>> questions = questionStats(c, (Long) g.get("id"), (Integer) g.get("playerCount"));
                g.put("questions", questions);
                g.put("accuracy", averageCorrectRate(questions));
            }
            return games;
        });
    }

    private static List<Map<String, Object>> questionStats(Connection c, long gameId, int playerCount)
            throws SQLException {
        List<Map<String, Object>> stats = new ArrayList<>();
        String sql = """
                SELECT gq.position, gq.text,
                       (SELECT COUNT(*) FROM answer a JOIN player p ON a.player_id = p.id
                         WHERE p.game_id = gq.game_id AND a.position = gq.position AND a.correct = 1) AS right_count,
                       (SELECT AVG(a.ms_taken) FROM answer a JOIN player p ON a.player_id = p.id
                         WHERE p.game_id = gq.game_id AND a.position = gq.position) AS avg_ms
                FROM game_question gq WHERE gq.game_id = ? ORDER BY gq.position""";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, gameId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> q = new LinkedHashMap<>();
                    q.put("position", rs.getInt("position"));
                    q.put("text", rs.getString("text"));
                    int right = rs.getInt("right_count");
                    q.put("correctRate", playerCount == 0 ? 0 : Math.round(100.0 * right / playerCount));
                    q.put("avgMs", Math.round(rs.getDouble("avg_ms")));
                    stats.add(q);
                }
            }
        }
        return stats;
    }

    private static long averageCorrectRate(List<Map<String, Object>> questions) {
        if (questions.isEmpty()) {
            return 0;
        }
        long sum = 0;
        for (Map<String, Object> q : questions) {
            sum += ((Number) q.get("correctRate")).longValue();
        }
        return Math.round((double) sum / questions.size());
    }

    @Override
    public String exportCsv(long gameId) {
        return db.run(c -> {
            int questionCount = questionCount(c, gameId);
            StringBuilder csv = new StringBuilder();
            List<String> header = new ArrayList<>(List.of("Rank", "Name", "Score", "Correct"));
            for (int i = 1; i <= questionCount; i++) {
                header.add("Q" + i + " points");
            }
            appendRow(csv, header);
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT id, final_rank, nickname, final_score, correct_count FROM player"
                            + " WHERE game_id = ? ORDER BY final_rank")) {
                ps.setLong(1, gameId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        List<String> row = new ArrayList<>(List.of(
                                String.valueOf(rs.getInt("final_rank")), rs.getString("nickname"),
                                String.valueOf(rs.getInt("final_score")), String.valueOf(rs.getInt("correct_count"))));
                        row.addAll(pointsPerQuestion(c, rs.getLong("id"), questionCount));
                        appendRow(csv, row);
                    }
                }
            }
            return csv.toString();
        });
    }

    private static int questionCount(Connection c, long gameId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT question_count FROM game WHERE id = ?")) {
            ps.setLong(1, gameId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new DataAccessException("There is no game " + gameId + ".");
                }
                return rs.getInt(1);
            }
        }
    }

    private static List<String> pointsPerQuestion(Connection c, long playerId, int questionCount) throws SQLException {
        String[] cells = new String[questionCount];
        java.util.Arrays.fill(cells, "-");
        try (PreparedStatement ps = c.prepareStatement("SELECT position, points FROM answer WHERE player_id = ?")) {
            ps.setLong(1, playerId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    int position = rs.getInt(1);
                    if (position >= 0 && position < questionCount) {
                        cells[position] = String.valueOf(rs.getInt(2));
                    }
                }
            }
        }
        return List.of(cells);
    }

    /** Writes one CSV row, quoting fields that contain commas, quotes or line breaks (RFC 4180). */
    static void appendRow(StringBuilder csv, List<String> cells) {
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) {
                csv.append(',');
            }
            csv.append(csvField(cells.get(i)));
        }
        csv.append("\r\n");
    }

    static String csvField(String value) {
        String v = value == null ? "" : value;
        // A leading = + - @ makes spreadsheets run the cell as a formula; prefix it so it stays text.
        if (v.length() > 1 && "=+-@".indexOf(v.charAt(0)) >= 0 && !v.matches("-?\\d+")) {
            v = "'" + v;
        }
        if (v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
            return "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }
}
