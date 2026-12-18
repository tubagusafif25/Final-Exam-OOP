package livequiz.server;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import livequiz.common.Message;
import livequiz.common.MessageType;
import livequiz.common.Protocol;
import livequiz.common.Protocol.Errors;
import livequiz.common.Question;
import livequiz.common.Quiz;

/**
 * One live game: a quiz, a host, players and the state machine that runs it.
 *
 * <p>The room is the single authority on timing and scoring. Every public method is
 * {@code synchronized}, so the network threads (one per client) and the timer thread
 * never see the room half-changed. Messages leave through {@link Peer#send}, which only
 * queues them, so holding the lock never waits on the network.
 *
 * <p>Timers carry a generation number: when the phase changes, older timers that
 * fire late see a different number and do nothing.
 */
public final class GameRoom {

    public static final long COUNTDOWN_MS = 3_000;
    public static final long REVEAL_MS = 4_000;
    /** How long a dropped host has to come back before the game ends (FR-11). */
    public static final long HOST_GRACE_MS = 60_000;
    /** How long a finished room stays so late players can still see the podium. */
    public static final long PODIUM_LINGER_MS = 10 * 60_000;
    public static final int LEADERBOARD_ROWS = 5;
    public static final int PODIUM_ROWS = 10;

    private static final Pattern VALID_NAME = Pattern.compile("[\\p{L}\\p{N} _.\\-]+");
    private static final SecureRandom RANDOM = new SecureRandom();

    /** Told when the room closes, so the {@link RoomManager} can forget it. */
    public interface Listener {
        void roomClosed(GameRoom room);
    }

    private final String pin;
    private final Quiz quiz;
    private final Scheduler scheduler;
    private final GameRecorder recorder;
    private final Listener listener;
    private final String hostToken = newToken();
    private final Map<String, Player> players = new LinkedHashMap<>();

    private Peer host;
    private RoomPhase phase = RoomPhase.LOBBY;
    private int questionIndex = -1;
    private long questionStartedAt;
    private long startedAt;
    private int nextPlayerId = 1;

    private int generation;
    private Scheduler.Cancellable timer;
    private Runnable timerAction;
    private long timerDueAt;

    private boolean paused;
    private long pausedAt;
    private long pausedRemainingMs;
    private Scheduler.Cancellable graceTimer;

    public GameRoom(String pin, Quiz quiz, Peer host, Scheduler scheduler, GameRecorder recorder, Listener listener) {
        this.pin = pin;
        this.quiz = quiz;
        this.host = host;
        this.scheduler = scheduler;
        this.recorder = recorder;
        this.listener = listener;
    }

    // ================================================================ queries

    public String pin() {
        return pin;
    }

    public Quiz quiz() {
        return quiz;
    }

    public String hostToken() {
        return hostToken;
    }

    public synchronized RoomPhase phase() {
        return phase;
    }

    public synchronized boolean isPaused() {
        return paused;
    }

    public synchronized int questionIndex() {
        return questionIndex;
    }

    public synchronized boolean isHost(Peer peer) {
        return peer != null && peer == host;
    }

    public synchronized boolean hostConnected() {
        return host != null;
    }

    public synchronized List<Player> players() {
        return new ArrayList<>(players.values());
    }

    public synchronized int connectedPlayerCount() {
        return (int) players.values().stream().filter(Player::isConnected).count();
    }

    // ================================================================ joining

    /** A new player joins in the lobby (FR-04). */
    public synchronized Player join(Peer peer, String rawName) {
        String name = rawName == null ? "" : rawName.trim().replaceAll("\\s+", " ");
        if (phase != RoomPhase.LOBBY) {
            throw new RoomException(Errors.GAME_STARTED, "This game has already started.");
        }
        if (name.length() < Protocol.NAME_MIN_LENGTH || name.length() > Protocol.NAME_MAX_LENGTH
                || !VALID_NAME.matcher(name).matches()) {
            throw new RoomException(Errors.BAD_NAME, "Use 1 to " + Protocol.NAME_MAX_LENGTH
                    + " letters, numbers, spaces, dots, dashes or underscores.");
        }
        if (players.size() >= Protocol.MAX_PLAYERS_PER_ROOM) {
            throw new RoomException(Errors.ROOM_FULL, "This game is full.");
        }
        String key = name.toLowerCase(Locale.ROOT);
        for (Player other : players.values()) {
            if (other.name().toLowerCase(Locale.ROOT).equals(key)) {
                throw new RoomException(Errors.NAME_TAKEN, "Someone in this game is already called " + name + ".");
            }
        }
        Player player = new Player(nextPlayerId++, name, newToken(), peer);
        players.put(player.token(), player);
        peer.send(Message.of(MessageType.JOINED)
                .with("pin", pin)
                .with("token", player.token())
                .with("playerId", player.id())
                .with("name", player.name())
                .with("quizTitle", quiz.title()));
        broadcastLobby();
        return player;
    }

    /** Result of {@link #rejoin}: tells the connection which role it now has. */
    public enum Role { HOST, PLAYER }

    /** A host or player comes back after a dropped connection (FR-10, FR-11). */
    public synchronized Role rejoin(Peer peer, String token) {
        if (phase == RoomPhase.CLOSED) {
            throw new RoomException(Errors.NO_SUCH_ROOM, "This game has closed.");
        }
        if (hostToken.equals(token)) {
            host = peer;
            boolean wasWaitingForHost = graceTimer != null;
            if (graceTimer != null) {
                graceTimer.cancel();
                graceTimer = null;
            }
            peer.send(roomCreatedMessage());
            if (paused) {
                resume();
            } else {
                if (wasWaitingForHost) {
                    broadcast(Message.of(MessageType.RESUMED));
                }
                sendSnapshotToHost();
            }
            return Role.HOST;
        }
        Player player = players.get(token);
        if (player == null) {
            throw new RoomException(Errors.BAD_TOKEN, "That session has expired. Join again with the PIN.");
        }
        player.attach(peer);
        peer.send(Message.of(MessageType.JOINED)
                .with("pin", pin)
                .with("token", player.token())
                .with("playerId", player.id())
                .with("name", player.name())
                .with("quizTitle", quiz.title())
                .with("rejoined", true));
        broadcastLobby();
        sendSnapshotToPlayer(player);
        return Role.PLAYER;
    }

    /** Called when any connection in this room closes. */
    public synchronized void disconnected(Peer peer) {
        if (peer == host) {
            host = null;
            hostLeft();
            return;
        }
        for (Player player : players.values()) {
            if (player.peer() == peer) {
                player.detach();
                broadcastLobby();
                if (phase == RoomPhase.QUESTION && !paused && everyoneConnectedHasAnswered()) {
                    endQuestion();
                }
                break;
            }
        }
        if (phase == RoomPhase.PODIUM && host == null && connectedPlayerCount() == 0) {
            close("Everyone has left.");
        }
    }

    public Message roomCreatedMessage() {
        return Message.of(MessageType.ROOM_CREATED)
                .with("pin", pin)
                .with("hostToken", hostToken)
                .with("quizTitle", quiz.title())
                .with("questionCount", quiz.size());
    }

    // ================================================================ host commands

    /** FR-05: the host starts the game. */
    public synchronized void start(Peer peer) {
        requireHost(peer);
        if (phase != RoomPhase.LOBBY) {
            throw new RoomException(Errors.NOT_ALLOWED, "The game has already started.");
        }
        if (connectedPlayerCount() == 0) {
            throw new RoomException(Errors.NO_PLAYERS, "Wait for at least one player to join.");
        }
        startedAt = scheduler.now();
        beginCountdown(0);
    }

    /** FR-05: the host moves on. From REVEAL it skips to the scores; from LEADERBOARD to the next question. */
    public synchronized void next(Peer peer) {
        requireHost(peer);
        if (paused) {
            return;
        }
        switch (phase) {
            case QUESTION -> endQuestion();
            case REVEAL -> showLeaderboard();
            case LEADERBOARD -> {
                if (questionIndex + 1 < quiz.size()) {
                    beginCountdown(questionIndex + 1);
                } else {
                    finish();
                }
            }
            default -> {
                // NEXT means nothing in the other phases; ignore it rather than fail.
            }
        }
    }

    /** The host ends the game early: straight to the podium with the scores so far. */
    public synchronized void end(Peer peer) {
        requireHost(peer);
        if (phase == RoomPhase.LOBBY) {
            close("The host closed the game.");
        } else if (phase != RoomPhase.PODIUM && phase != RoomPhase.CLOSED) {
            finish();
        }
    }

    // ================================================================ player commands

    /** FR-06: a player answers the current question. One answer per question; late answers are refused. */
    public synchronized void answer(Peer peer, int index, int choice) {
        Player player = playerOf(peer);
        if (phase != RoomPhase.QUESTION || paused || index != questionIndex) {
            throw new RoomException(Errors.TOO_LATE, "Time is up for that question.");
        }
        Question question = quiz.question(questionIndex);
        if (choice < 0 || choice >= question.options().size()) {
            throw new RoomException(Errors.BAD_MESSAGE, "That answer does not exist.");
        }
        if (player.hasAnswered(index)) {
            return; // Double click or resend: the first answer stands.
        }
        long elapsed = Math.max(0, scheduler.now() - questionStartedAt);
        player.recordChoice(index, choice, elapsed);
        peer.send(Message.of(MessageType.ANSWER_ACK).with("index", index).with("choice", choice));
        sendToHost(Message.of(MessageType.ANSWER_COUNT)
                .with("answered", answeredCount())
                .with("total", connectedPlayerCount()));
        if (everyoneConnectedHasAnswered()) {
            endQuestion();
        }
    }

    /** FR-12: chat from the host or a player, shown to everyone in the room. */
    public synchronized void chat(Peer peer, String text) {
        String from = senderName(peer);
        String clean = text == null ? "" : text.strip();
        if (clean.isEmpty()) {
            return;
        }
        if (clean.length() > Protocol.CHAT_MAX_LENGTH) {
            clean = clean.substring(0, Protocol.CHAT_MAX_LENGTH);
        }
        broadcast(Message.of(MessageType.CHAT).with("from", from).with("text", clean)
                .with("host", peer == host));
    }

    /** FR-12: an emoji reaction. Only the reactions in {@link Protocol#REACTIONS} are passed on. */
    public synchronized void react(Peer peer, String emoji) {
        String from = senderName(peer);
        for (String allowed : Protocol.REACTIONS) {
            if (allowed.equals(emoji)) {
                broadcast(Message.of(MessageType.REACT).with("from", from).with("emoji", emoji));
                return;
            }
        }
    }

    // ================================================================ state machine

    private void beginCountdown(int index) {
        questionIndex = index;
        phase = RoomPhase.COUNTDOWN;
        Question question = quiz.question(index);
        broadcast(Message.of(MessageType.COUNTDOWN)
                .with("seconds", COUNTDOWN_MS / 1000)
                .with("index", index)
                .with("total", quiz.size())
                .with("text", question.text()));
        scheduleTransition(COUNTDOWN_MS, this::beginQuestion);
    }

    private void beginQuestion() {
        phase = RoomPhase.QUESTION;
        questionStartedAt = scheduler.now();
        Question question = quiz.question(questionIndex);
        broadcast(questionMessage(question.timeLimitMs()));
        sendToHost(Message.of(MessageType.ANSWER_COUNT).with("answered", 0).with("total", connectedPlayerCount()));
        scheduleTransition(question.timeLimitMs(), this::endQuestion);
    }

    private void endQuestion() {
        if (phase != RoomPhase.QUESTION) {
            return;
        }
        cancelTimer();
        Question question = quiz.question(questionIndex);
        List<Player> ranked = ranking();
        for (int i = 0; i < ranked.size(); i++) {
            ranked.get(i).rememberRank(i + 1);
        }
        for (Player player : players.values()) {
            player.settle(questionIndex, question.correctIndex(), question.timeLimitMs());
        }
        phase = RoomPhase.REVEAL;
        sendToHost(revealMessage(null));
        for (Player player : players.values()) {
            player.send(revealMessage(player));
        }
        scheduleTransition(REVEAL_MS, this::showLeaderboard);
    }

    private void showLeaderboard() {
        if (phase != RoomPhase.REVEAL) {
            return;
        }
        cancelTimer();
        phase = RoomPhase.LEADERBOARD;
        List<Player> ranked = ranking();
        sendToHost(leaderboardMessage(ranked, null));
        for (Player player : players.values()) {
            player.send(leaderboardMessage(ranked, player));
        }
        // The host decides when to go on; there is no timer here.
    }

    private void finish() {
        cancelTimer();
        phase = RoomPhase.PODIUM;
        paused = false;
        List<Player> ranked = ranking();
        sendToHost(podiumMessage(ranked, null));
        for (Player player : players.values()) {
            player.send(podiumMessage(ranked, player));
        }
        saveResult(ranked);
        scheduleTransition(PODIUM_LINGER_MS, () -> close("The game has finished."));
    }

    private void close(String reason) {
        if (phase == RoomPhase.CLOSED) {
            return;
        }
        cancelTimer();
        if (graceTimer != null) {
            graceTimer.cancel();
            graceTimer = null;
        }
        boolean wasFinished = phase == RoomPhase.PODIUM;
        phase = RoomPhase.CLOSED;
        if (!wasFinished) {
            broadcast(Message.of(MessageType.ROOM_CLOSED).with("reason", reason));
        }
        listener.roomClosed(this);
    }

    private void saveResult(List<Player> ranked) {
        List<GameResult.PlayerResult> results = new ArrayList<>();
        for (int i = 0; i < ranked.size(); i++) {
            Player p = ranked.get(i);
            results.add(new GameResult.PlayerResult(p.name(), p.score(), i + 1, p.correctCount(),
                    new ArrayList<>(p.answers().values())));
        }
        GameResult result = new GameResult(quiz, pin, startedAt, scheduler.now(), questionIndex + 1, results);
        try {
            recorder.record(result);
        } catch (RuntimeException e) {
            // A failed save must not spoil the podium; the server log shows it.
            System.err.println("[room " + pin + "] could not save the result: " + e.getMessage());
        }
    }

    // ================================================================ host loss

    private void hostLeft() {
        if (phase == RoomPhase.PODIUM || phase == RoomPhase.CLOSED) {
            if (connectedPlayerCount() == 0) {
                close("Everyone has left.");
            }
            return;
        }
        if (phase.isPlaying()) {
            pause();
        }
        broadcast(Message.of(MessageType.PAUSED)
                .with("reason", "The host lost connection. Waiting for them to come back…")
                .with("graceMs", HOST_GRACE_MS));
        graceTimer = scheduler.schedule(this::hostGraceExpired, HOST_GRACE_MS);
    }

    private synchronized void hostGraceExpired() {
        if (host != null || graceTimer == null) {
            return;
        }
        graceTimer = null;
        if (phase == RoomPhase.LOBBY) {
            close("The host did not come back.");
        } else if (phase.isPlaying()) {
            finish();
        }
    }

    private void pause() {
        paused = true;
        pausedAt = scheduler.now();
        pausedRemainingMs = Math.max(0, timerDueAt - pausedAt);
        if (timer != null) {
            timer.cancel();
            timer = null;
        }
    }

    private void resume() {
        paused = false;
        long pausedFor = scheduler.now() - pausedAt;
        if (phase == RoomPhase.QUESTION) {
            // Paused time does not count towards anyone's answer time.
            questionStartedAt += pausedFor;
        }
        broadcast(Message.of(MessageType.RESUMED));
        if (timerAction != null && phase.isPlaying() && phase != RoomPhase.LEADERBOARD) {
            scheduleTransition(pausedRemainingMs, timerAction);
        }
        sendSnapshotToHost();
        for (Player player : players.values()) {
            sendSnapshotToPlayer(player);
        }
    }

    // ================================================================ snapshots (rejoin)

    private void sendSnapshotToHost() {
        if (host == null) {
            return;
        }
        List<Player> ranked = ranking();
        host.send(lobbyMessage());
        switch (phase) {
            case COUNTDOWN -> host.send(countdownSnapshot());
            case QUESTION -> {
                host.send(questionMessage(remainingQuestionMs()));
                host.send(Message.of(MessageType.ANSWER_COUNT)
                        .with("answered", answeredCount()).with("total", connectedPlayerCount()));
            }
            case REVEAL -> host.send(revealMessage(null));
            case LEADERBOARD -> host.send(leaderboardMessage(ranked, null));
            case PODIUM -> host.send(podiumMessage(ranked, null));
            default -> {
                // LOBBY: the lobby message above is the whole state.
            }
        }
        if (paused) {
            host.send(Message.of(MessageType.PAUSED).with("reason", "Paused").with("graceMs", HOST_GRACE_MS));
        }
    }

    private void sendSnapshotToPlayer(Player player) {
        if (!player.isConnected()) {
            return;
        }
        List<Player> ranked = ranking();
        switch (phase) {
            case LOBBY -> player.send(lobbyMessage());
            case COUNTDOWN -> player.send(countdownSnapshot());
            case QUESTION -> {
                player.send(questionMessage(remainingQuestionMs()));
                Player.Answer answer = player.answerTo(questionIndex);
                if (answer != null) {
                    player.send(Message.of(MessageType.ANSWER_ACK)
                            .with("index", questionIndex).with("choice", answer.choice()));
                }
            }
            case REVEAL -> player.send(revealMessage(player));
            case LEADERBOARD -> player.send(leaderboardMessage(ranked, player));
            case PODIUM -> player.send(podiumMessage(ranked, player));
            default -> {
                // CLOSED: nothing to show.
            }
        }
        if (paused) {
            player.send(Message.of(MessageType.PAUSED)
                    .with("reason", "The host lost connection. Waiting for them to come back…")
                    .with("graceMs", HOST_GRACE_MS));
        }
    }

    private Message countdownSnapshot() {
        long remaining = paused ? pausedRemainingMs : Math.max(0, timerDueAt - scheduler.now());
        return Message.of(MessageType.COUNTDOWN)
                .with("seconds", Math.max(1, (remaining + 999) / 1000))
                .with("index", questionIndex)
                .with("total", quiz.size())
                .with("text", quiz.question(questionIndex).text());
    }

    private long remainingQuestionMs() {
        if (paused) {
            return pausedRemainingMs;
        }
        return Math.max(0, timerDueAt - scheduler.now());
    }

    // ================================================================ message builders

    private Message lobbyMessage() {
        List<Object> list = new ArrayList<>();
        for (Player p : players.values()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", p.id());
            row.put("name", p.name());
            row.put("online", p.isConnected());
            row.put("score", p.score());
            list.add(row);
        }
        return Message.of(MessageType.LOBBY)
                .with("pin", pin)
                .with("quizTitle", quiz.title())
                .with("players", list)
                .with("hostOnline", host != null);
    }

    private Message questionMessage(long remainingMs) {
        Question q = quiz.question(questionIndex);
        return Message.of(MessageType.QUESTION)
                .with("index", questionIndex)
                .with("total", quiz.size())
                .with("text", q.text())
                .with("options", q.options())
                .with("limitMs", q.timeLimitMs())
                .with("remainingMs", remainingMs)
                .with("sentAt", scheduler.now());
    }

    /** {@code forPlayer == null} builds the host's version. */
    private Message revealMessage(Player forPlayer) {
        Question q = quiz.question(questionIndex);
        int[] counts = new int[q.options().size()];
        for (Player p : players.values()) {
            Player.Answer a = p.answerTo(questionIndex);
            if (a != null && a.choice() >= 0 && a.choice() < counts.length) {
                counts[a.choice()]++;
            }
        }
        List<Object> countList = new ArrayList<>();
        for (int c : counts) {
            countList.add(c);
        }
        Message m = Message.of(MessageType.REVEAL)
                .with("index", questionIndex)
                .with("total", quiz.size())
                .with("text", q.text())
                .with("options", q.options())
                .with("correct", q.correctIndex())
                .with("counts", countList)
                .with("sentAt", scheduler.now());
        if (forPlayer != null) {
            Player.Answer a = forPlayer.answerTo(questionIndex);
            m.with("yourChoice", a == null ? -1 : a.choice())
                    .with("youWereRight", a != null && a.correct())
                    .with("points", forPlayer.lastPoints())
                    .with("streak", forPlayer.streak())
                    .with("score", forPlayer.score());
        }
        return m;
    }

    private Message leaderboardMessage(List<Player> ranked, Player forPlayer) {
        List<Object> rows = new ArrayList<>();
        for (int i = 0; i < Math.min(LEADERBOARD_ROWS, ranked.size()); i++) {
            rows.add(rowFor(ranked.get(i), i + 1));
        }
        Message m = Message.of(MessageType.LEADERBOARD)
                .with("index", questionIndex)
                .with("total", quiz.size())
                .with("rows", rows)
                .with("playerCount", ranked.size())
                .with("last", questionIndex + 1 >= quiz.size());
        if (forPlayer != null) {
            int rank = ranked.indexOf(forPlayer) + 1;
            m.with("yourRank", rank)
                    .with("yourScore", forPlayer.score())
                    .with("yourPrevRank", forPlayer.previousRank())
                    .with("yourPoints", forPlayer.lastPoints())
                    .with("streak", forPlayer.streak());
            if (rank > 1) {
                Player ahead = ranked.get(rank - 2);
                m.with("behindName", ahead.name()).with("behindBy", ahead.score() - forPlayer.score());
            }
        }
        return m;
    }

    private Message podiumMessage(List<Player> ranked, Player forPlayer) {
        List<Object> rows = new ArrayList<>();
        for (int i = 0; i < Math.min(PODIUM_ROWS, ranked.size()); i++) {
            rows.add(rowFor(ranked.get(i), i + 1));
        }
        Message m = Message.of(MessageType.PODIUM)
                .with("rows", rows)
                .with("playerCount", ranked.size())
                .with("questionCount", quiz.size())
                .with("quizTitle", quiz.title());
        if (forPlayer != null) {
            m.with("yourRank", ranked.indexOf(forPlayer) + 1)
                    .with("yourScore", forPlayer.score())
                    .with("yourCorrect", forPlayer.correctCount());
        }
        return m;
    }

    private Map<String, Object> rowFor(Player p, int rank) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("rank", rank);
        row.put("prevRank", p.previousRank());
        row.put("name", p.name());
        row.put("score", p.score());
        row.put("gained", p.lastPoints());
        row.put("correct", p.correctCount());
        row.put("streak", p.streak());
        row.put("online", p.isConnected());
        return row;
    }

    // ================================================================ helpers

    /** Highest score first; ties go to whoever was faster on their correct answers, then by name. */
    private List<Player> ranking() {
        List<Player> list = new ArrayList<>(players.values());
        list.sort(Comparator.comparingInt(Player::score).reversed()
                .thenComparingLong(Player::correctTimeMs)
                .thenComparing(Player::name, String.CASE_INSENSITIVE_ORDER));
        return list;
    }

    private int answeredCount() {
        int n = 0;
        for (Player p : players.values()) {
            if (p.hasAnswered(questionIndex)) {
                n++;
            }
        }
        return n;
    }

    private boolean everyoneConnectedHasAnswered() {
        boolean anyoneConnected = false;
        for (Player p : players.values()) {
            if (p.isConnected()) {
                anyoneConnected = true;
                if (!p.hasAnswered(questionIndex)) {
                    return false;
                }
            }
        }
        return anyoneConnected;
    }

    private void scheduleTransition(long delayMs, Runnable action) {
        cancelTimer();
        final int expected = ++generation;
        timerAction = action;
        timerDueAt = scheduler.now() + delayMs;
        timer = scheduler.schedule(() -> runIfCurrent(expected, action), delayMs);
    }

    private synchronized void runIfCurrent(int expectedGeneration, Runnable action) {
        if (expectedGeneration == generation && !paused && phase != RoomPhase.CLOSED) {
            timer = null;
            action.run();
        }
    }

    private void cancelTimer() {
        generation++;
        if (timer != null) {
            timer.cancel();
            timer = null;
        }
        timerAction = null;
    }

    private void requireHost(Peer peer) {
        if (peer != host) {
            throw new RoomException(Errors.NOT_ALLOWED, "Only the host can do that.");
        }
    }

    private Player playerOf(Peer peer) {
        for (Player p : players.values()) {
            if (p.peer() == peer) {
                return p;
            }
        }
        throw new RoomException(Errors.NOT_ALLOWED, "You are not a player in this game.");
    }

    private String senderName(Peer peer) {
        if (peer == host) {
            return "Host";
        }
        return playerOf(peer).name();
    }

    private void sendToHost(Message message) {
        Peer current = host;
        if (current != null) {
            current.send(message);
        }
    }

    private void broadcast(Message message) {
        sendToHost(message);
        for (Player p : players.values()) {
            p.send(message);
        }
    }

    private void broadcastLobby() {
        broadcast(lobbyMessage());
    }

    private static String newToken() {
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }
}
