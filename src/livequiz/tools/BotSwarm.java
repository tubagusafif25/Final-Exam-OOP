package livequiz.tools;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import livequiz.client.net.ServerConnection;
import livequiz.common.Message;
import livequiz.common.MessageType;

/**
 * Load and distributed test tool: connects many bot players to a server (NFR-01).
 *
 * <pre>
 *   # Bots join a game you are hosting in the GUI:
 *   java -cp "out;lib/*" livequiz.tools.BotSwarm --pin 4821 --bots 30
 *
 *   # Fully automatic: a bot host runs quiz 1 and 50 bots play it, then the stats are printed:
 *   java -cp "out;lib/*" livequiz.tools.BotSwarm --auto 1 --bots 50
 * </pre>
 *
 * Each bot answers after a random delay with a set accuracy. The tool measures how long
 * QUESTION and REVEAL take to reach every bot (server send time to bot receive time; both on
 * the same clock when run on the server machine) and counts lost or refused answers.
 */
public final class BotSwarm {

    private static final String[] NAMES = {"Ayu", "Budi", "Citra", "Dewi", "Eko", "Fajar", "Gita", "Hadi", "Indah",
        "Joko", "Kiki", "Lina", "Made", "Nisa", "Oki", "Putri", "Rani", "Sari", "Tono", "Umi", "Vino", "Wati",
        "Yoga", "Zaki"};

    private final String host;
    private final int port;
    private final int botCount;
    private final double accuracy;
    private final int maxThinkMs;
    private final Random random = new Random();
    private final ScheduledExecutorService timers = Executors.newScheduledThreadPool(4);
    private final ConcurrentLinkedQueue<Long> questionLatencies = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedQueue<Long> revealLatencies = new ConcurrentLinkedQueue<>();
    private final AtomicInteger answersSent = new AtomicInteger();
    private final AtomicInteger answersAcked = new AtomicInteger();
    private final AtomicInteger errors = new AtomicInteger();
    private final AtomicInteger joined = new AtomicInteger();
    private final CountDownLatch podiums;
    private final List<ServerConnection> connections = Collections.synchronizedList(new ArrayList<>());

    public BotSwarm(String host, int port, int botCount, double accuracy, int maxThinkMs) {
        this.host = host;
        this.port = port;
        this.botCount = botCount;
        this.accuracy = accuracy;
        this.maxThinkMs = maxThinkMs;
        this.podiums = new CountDownLatch(botCount);
    }

    public static void main(String[] args) throws Exception {
        String host = "localhost";
        int port = 5555;
        String pin = null;
        long autoQuiz = -1;
        int bots = 20;
        double accuracy = 0.7;
        int think = 4000;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--host" -> host = args[++i];
                case "--port" -> port = Integer.parseInt(args[++i]);
                case "--pin" -> pin = args[++i];
                case "--auto" -> autoQuiz = Long.parseLong(args[++i]);
                case "--bots" -> bots = Integer.parseInt(args[++i]);
                case "--accuracy" -> accuracy = Double.parseDouble(args[++i]);
                case "--think" -> think = Integer.parseInt(args[++i]);
                default -> {
                    System.err.println("Options: --host H --port P (--pin PIN | --auto QUIZ_ID) --bots N"
                            + " --accuracy 0..1 --think MAX_MS");
                    System.exit(2);
                }
            }
        }
        if (pin == null && autoQuiz < 0) {
            System.err.println("Give --pin to join a game, or --auto QUIZ_ID to host one automatically.");
            System.exit(2);
        }
        BotSwarm swarm = new BotSwarm(host, port, bots, accuracy, think);
        Report report = autoQuiz >= 0 ? swarm.runAutomatic(autoQuiz) : swarm.joinAndPlay(pin, TimeUnit.MINUTES.toMillis(30));
        System.out.println(report);
        System.exit(report.passed() ? 0 : 1);
    }

    /** Hosts quiz {@code quizId} with a bot host, plays it to the end with the bots and returns the stats. */
    public Report runAutomatic(long quizId) throws Exception {
        CompletableFuture<String> pinFuture = new CompletableFuture<>();
        ServerConnection hostConnection = new ServerConnection(Runnable::run);
        AtomicInteger hostQuestions = new AtomicInteger();
        hostConnection.addListener(m -> {
            switch (m.type()) {
                case ROOM_CREATED -> pinFuture.complete(m.getString("pin"));
                case LOBBY -> {
                    int online = (int) m.getObjects("players").stream()
                            .filter(p -> Boolean.TRUE.equals(p.get("online"))).count();
                    if (online >= botCount && hostQuestions.get() == 0) {
                        hostQuestions.incrementAndGet();
                        hostConnection.send(Message.of(MessageType.START));
                    }
                }
                case LEADERBOARD -> timers.schedule(() -> hostConnection.send(Message.of(MessageType.NEXT)),
                        800, TimeUnit.MILLISECONDS);
                case ERROR -> {
                    System.err.println("[host] " + m.getString("message"));
                    if (!pinFuture.isDone()) {
                        pinFuture.completeExceptionally(new IllegalStateException(m.getString("message")));
                    }
                }
                default -> {
                }
            }
        });
        hostConnection.connect(host, port, "host");
        hostConnection.send(Message.of(MessageType.CREATE_ROOM).with("quizId", quizId));
        String pin = pinFuture.get(10, TimeUnit.SECONDS);
        System.out.println("Bot host opened room " + pin);
        Report report = joinAndPlay(pin, TimeUnit.MINUTES.toMillis(10));
        hostConnection.shutdown();
        return report;
    }

    /** Connects every bot to room {@code pin} and waits until they all reach the podium. */
    public Report joinAndPlay(String pin, long timeoutMs) throws Exception {
        long started = System.currentTimeMillis();
        for (int i = 0; i < botCount; i++) {
            String name = NAMES[i % NAMES.length] + (i >= NAMES.length ? String.valueOf(i / NAMES.length + 1) : "");
            startBot(pin, name);
        }
        boolean finished = podiums.await(timeoutMs, TimeUnit.MILLISECONDS);
        for (ServerConnection c : connections) {
            c.shutdown();
        }
        timers.shutdownNow();
        return new Report(botCount, joined.get(), (int) (botCount - podiums.getCount()), finished,
                answersSent.get(), answersAcked.get(), errors.get(),
                new ArrayList<>(questionLatencies), new ArrayList<>(revealLatencies),
                System.currentTimeMillis() - started);
    }

    private void startBot(String pin, String name) throws Exception {
        ServerConnection connection = new ServerConnection(Runnable::run);
        connections.add(connection);
        connection.addListener(m -> onBotMessage(connection, m));
        connection.connect(host, port, "player");
        connection.send(Message.of(MessageType.JOIN).with("pin", pin).with("name", name));
    }

    private void onBotMessage(ServerConnection connection, Message m) {
        long now = System.currentTimeMillis();
        switch (m.type()) {
            case JOINED -> {
                connection.setSession(m.getString("pin"), m.getString("token"));
                if (!m.getBool("rejoined", false)) {
                    joined.incrementAndGet();
                }
            }
            case QUESTION -> {
                questionLatencies.add(now - m.getLong("sentAt", now));
                int index = m.getInt("index", 0);
                int options = m.getList("options").size();
                int delay = 300 + random.nextInt(Math.max(1, maxThinkMs));
                timers.schedule(() -> {
                    answersSent.incrementAndGet();
                    connection.send(Message.of(MessageType.ANSWER).with("index", index)
                            .with("choice", random.nextInt(options)));
                }, delay, TimeUnit.MILLISECONDS);
            }
            case REVEAL -> revealLatencies.add(now - m.getLong("sentAt", now));
            case ANSWER_ACK -> answersAcked.incrementAndGet();
            case PODIUM -> podiums.countDown();
            case ERROR -> {
                if (!"TOO_LATE".equals(m.getString("code"))) {
                    errors.incrementAndGet();
                    System.err.println("[bot] " + m.getString("code") + ": " + m.getString("message"));
                }
            }
            default -> {
            }
        }
    }

    /** What a swarm run measured. */
    public record Report(int bots, int joined, int finished, boolean completed, int answersSent, int answersAcked,
                         int errors, List<Long> questionLatencies, List<Long> revealLatencies, long durationMs) {

        public boolean passed() {
            return completed && joined == bots && errors == 0;
        }

        public long percentile(List<Long> values, double p) {
            if (values.isEmpty()) {
                return -1;
            }
            List<Long> sorted = new ArrayList<>(values);
            Collections.sort(sorted);
            int index = (int) Math.ceil(p / 100.0 * sorted.size()) - 1;
            return sorted.get(Math.max(0, Math.min(sorted.size() - 1, index)));
        }

        @Override
        public String toString() {
            return String.join(System.lineSeparator(),
                    "=== liveQuiz bot swarm report ===",
                    "bots joined         : " + joined + " / " + bots,
                    "reached podium      : " + finished + " / " + bots,
                    "answers sent / acked: " + answersSent + " / " + answersAcked
                            + " (the rest arrived after time was up)",
                    "errors              : " + errors,
                    "QUESTION delivery ms: p50 " + percentile(questionLatencies, 50) + ", p95 "
                            + percentile(questionLatencies, 95) + ", max " + percentile(questionLatencies, 100)
                            + "  (" + questionLatencies.size() + " samples)",
                    "REVEAL delivery ms  : p50 " + percentile(revealLatencies, 50) + ", p95 "
                            + percentile(revealLatencies, 95) + ", max " + percentile(revealLatencies, 100)
                            + "  (" + revealLatencies.size() + " samples)",
                    "duration            : " + durationMs / 1000.0 + " s",
                    "result              : " + (passed() ? "PASS" : "FAIL"));
        }
    }
}
