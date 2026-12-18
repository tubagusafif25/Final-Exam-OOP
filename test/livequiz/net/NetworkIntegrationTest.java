package livequiz.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import livequiz.client.net.ServerConnection;
import livequiz.client.net.ServerConnection.Status;
import livequiz.common.Message;
import livequiz.common.MessageType;
import livequiz.common.Protocol.Errors;
import livequiz.common.Question;
import livequiz.common.Quiz;
import livequiz.db.Database;
import livequiz.db.JdbcGameDao;
import livequiz.db.JdbcQuizDao;
import livequiz.server.LiveQuizServer;

/**
 * Integration tests over real TCP sockets: a real server on a free port, a real
 * database file, and scripted clients. Covers the full game path, bad input,
 * "client down → server knows" and "server down → client knows" (NFR-03).
 */
@Timeout(60)
class NetworkIntegrationTest {

    private Path dir;
    private Database db;
    private LiveQuizServer server;
    private int port;

    @BeforeEach
    void startServer() throws IOException {
        dir = Files.createTempDirectory("livequiz-net");
        db = Database.open(dir.resolve("test.db").toString());
        server = new LiveQuizServer("test", 0, new JdbcQuizDao(db), new JdbcGameDao(db));
        server.start();
        port = server.port();
    }

    @AfterEach
    void stopServer() throws IOException {
        server.close();
        db.close();
        for (File f : dir.toFile().listFiles()) {
            f.delete();
        }
        Files.deleteIfExists(dir);
    }

    private static Quiz oneQuestionQuiz() {
        return new Quiz(0, "Net test", "", List.of(new Question("Pick B", List.of("A", "B"), 1, 10)));
    }

    /** Saves a quiz and opens a room; returns the PIN. */
    private String openRoom(TestClient host) {
        host.send(Message.of(MessageType.QUIZ_SAVE).with("quiz", oneQuestionQuiz().toMap()));
        long id = host.await(MessageType.QUIZ_SAVED).getLong("id", -1);
        host.send(Message.of(MessageType.CREATE_ROOM).with("quizId", id));
        return host.await(MessageType.ROOM_CREATED).getString("pin");
    }

    private static void waitUntil(String what, long timeoutMs, java.util.function.BooleanSupplier condition)
            throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (!condition.getAsBoolean()) {
            if (System.currentTimeMillis() > deadline) {
                throw new AssertionError("Timed out waiting for: " + what);
            }
            Thread.sleep(20);
        }
    }

    @Test
    @DisplayName("TC-N01 a whole game over TCP: create, join, start, answer, reveal, podium, saved in history")
    void fullGameOverTcp() throws Exception {
        try (TestClient host = new TestClient(port, "host"); TestClient ana = new TestClient(port, "player")) {
            String pin = openRoom(host);

            ana.send(Message.of(MessageType.JOIN).with("pin", pin).with("name", "Ana"));
            ana.await(MessageType.JOINED);
            host.send(Message.of(MessageType.START));
            ana.await(MessageType.COUNTDOWN);
            Message q = ana.await(MessageType.QUESTION);
            ana.send(Message.of(MessageType.ANSWER).with("index", q.getInt("index", 0)).with("choice", 1));
            ana.await(MessageType.ANSWER_ACK);
            Message reveal = ana.await(MessageType.REVEAL);
            host.send(Message.of(MessageType.NEXT));   // REVEAL → scores
            ana.await(MessageType.LEADERBOARD);
            host.send(Message.of(MessageType.NEXT));   // scores → podium (last question)
            Message podium = ana.await(MessageType.PODIUM);

            assertTrue(reveal.getBool("youWereRight", false));
            assertEquals(1, podium.getInt("yourRank", -1));
            host.send(Message.of(MessageType.HISTORY));
            List<Map<String, Object>> games = host.await(MessageType.GAMES).getObjects("games");
            assertEquals("Ana", games.get(0).get("winner"));
        }
    }

    @Test
    @DisplayName("TC-N02 a garbage line gets an ERROR and the connection stays usable")
    void badLineKeepsConnection() throws Exception {
        try (TestClient c = new TestClient(port, "player")) {
            c.sendRaw("this is not json");
            Message error = c.await(MessageType.ERROR);
            c.send(Message.of(MessageType.PING).with("ts", 7));

            assertEquals(Errors.BAD_MESSAGE, error.getString("code"));
            assertEquals(7, c.await(MessageType.PONG).getLong("ts", -1));
        }
    }

    @Test
    @DisplayName("TC-N03 a wrong PIN and a player trying host commands get clear errors")
    void errorsAreReported() throws Exception {
        try (TestClient c = new TestClient(port, "player")) {
            c.send(Message.of(MessageType.JOIN).with("pin", "0000").with("name", "Ana"));
            Message noRoom = c.await(MessageType.ERROR);
            c.send(Message.of(MessageType.QUIZ_DELETE).with("id", 1));
            Message notAllowed = c.await(MessageType.ERROR);

            assertEquals(Errors.NO_SUCH_ROOM, noRoom.getString("code"));
            assertEquals("JOIN", noRoom.getString("re"));
            assertEquals(Errors.NOT_ALLOWED, notAllowed.getString("code"));
        }
    }

    @Test
    @DisplayName("TC-N04 client down → server knows: a crashed player shows as offline to the host")
    void clientCrashDetected() throws Exception {
        try (TestClient host = new TestClient(port, "host")) {
            String pin = openRoom(host);
            TestClient ana = new TestClient(port, "player");
            ana.send(Message.of(MessageType.JOIN).with("pin", pin).with("name", "Ana"));
            ana.await(MessageType.JOINED);
            host.await(MessageType.LOBBY);
            int before = server.clients().size();

            ana.crash();

            Message lobby = host.await(MessageType.LOBBY, 3_000);
            assertEquals(false, lobby.getObjects("players").get(0).get("online"));
            waitUntil("server forgets the client", 3_000, () -> server.clients().size() == before - 1);
        }
    }

    @Test
    @Timeout(40)
    @DisplayName("TC-N05 client down → server knows: a silent client is dropped after the 15 s timeout")
    void silentClientTimesOut() throws Exception {
        try (Socket silent = new Socket("127.0.0.1", port)) {
            waitUntil("server accepts", 2_000, () -> server.clients().size() == 1);
            long start = System.currentTimeMillis();

            waitUntil("server drops the silent client", 25_000, () -> server.clients().isEmpty());

            long took = System.currentTimeMillis() - start;
            assertTrue(took >= 14_000, "dropped too early: " + took + " ms");
        }
    }

    @Test
    @DisplayName("TC-N06 server down → client knows: the client reports RECONNECTING, then reconnects")
    void serverDownDetected() throws Exception {
        BlockingQueue<Status> statuses = new LinkedBlockingQueue<>();
        ServerConnection connection = new ServerConnection(Runnable::run);
        connection.addListener(new ServerConnection.Listener() {
            @Override
            public void onMessage(Message message) {
            }

            @Override
            public void onStatus(Status status, String detail) {
                statuses.add(status);
            }
        });
        connection.connect("127.0.0.1", port, "player");
        assertEquals(Status.CONNECTED, connection.status());
        statuses.clear();

        server.close();
        Status first = statuses.poll(3, TimeUnit.SECONDS);

        assertEquals(Status.RECONNECTING, first, "the client noticed within 3 s");

        // Bring a server back on the same port: the client gets back in on its own.
        server = new LiveQuizServer("test", port, new JdbcQuizDao(db), new JdbcGameDao(db));
        server.start();
        Status s;
        do {
            s = statuses.poll(10, TimeUnit.SECONDS);
        } while (s != null && s != Status.CONNECTED);
        assertEquals(Status.CONNECTED, s);
        connection.shutdown();
    }

    @Test
    @DisplayName("TC-N07 no server at that address: connect fails with an IOException, not a hang")
    void connectionRefused() throws Exception {
        int freePort;
        try (ServerSocket probe = new ServerSocket(0)) {
            freePort = probe.getLocalPort();
        }
        ServerConnection connection = new ServerConnection(Runnable::run);

        long start = System.currentTimeMillis();
        assertThrows(IOException.class, () -> connection.connect("127.0.0.1", freePort, "player"));

        assertTrue(System.currentTimeMillis() - start < 5_000);
        assertEquals(Status.DISCONNECTED, connection.status());
        connection.shutdown();
    }

    @Test
    @DisplayName("TC-N08 a player whose connection drops mid-game is put back in automatically")
    void playerReconnectsMidGame() throws Exception {
        try (TestClient host = new TestClient(port, "host")) {
            String pin = openRoom(host);
            BlockingQueue<Message> inbox = new LinkedBlockingQueue<>();
            ServerConnection ana = new ServerConnection(Runnable::run);
            ana.addListener(inbox::add);
            ana.connect("127.0.0.1", port, "player");
            ana.send(Message.of(MessageType.JOIN).with("pin", pin).with("name", "Ana"));
            Message joined = take(inbox, MessageType.JOINED);
            ana.setSession(pin, joined.getString("token"));
            host.send(Message.of(MessageType.START));
            take(inbox, MessageType.QUESTION);

            // The server side of Ana's connection dies (like a Wi-Fi drop).
            server.clients().stream().filter(c -> c.room() != null && !c.room().isHost(c))
                    .forEach(c -> c.close("simulated network drop"));

            Message rejoined = take(inbox, MessageType.JOINED);
            assertTrue(rejoined.getBool("rejoined", false));
            Message snapshot = take(inbox, MessageType.QUESTION);
            assertTrue(snapshot.getLong("remainingMs", 0) > 0, "the question is still running");
            ana.shutdown();
        }
    }

    private static Message take(BlockingQueue<Message> inbox, MessageType type) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 8_000;
        while (System.currentTimeMillis() < deadline) {
            Message m = inbox.poll(100, TimeUnit.MILLISECONDS);
            if (m != null && m.type() == type) {
                return m;
            }
        }
        throw new AssertionError("No " + type);
    }

    @Test
    @DisplayName("TC-N09 30 clients connect and join at the same time over real sockets")
    void manyConcurrentClients() throws Exception {
        try (TestClient host = new TestClient(port, "host")) {
            String pin = openRoom(host);
            int n = 30;
            TestClient[] clients = new TestClient[n];
            Thread[] threads = new Thread[n];
            java.util.concurrent.atomic.AtomicInteger joinedCount = new java.util.concurrent.atomic.AtomicInteger();
            for (int i = 0; i < n; i++) {
                final int id = i;
                threads[i] = new Thread(() -> {
                    try {
                        clients[id] = new TestClient(port, "player");
                        clients[id].send(Message.of(MessageType.JOIN).with("pin", pin).with("name", "bot" + id));
                        clients[id].await(MessageType.JOINED);
                        joinedCount.incrementAndGet();
                    } catch (IOException e) {
                        throw new AssertionError(e);
                    }
                });
                threads[i].start();
            }
            for (Thread t : threads) {
                t.join(10_000);
            }

            assertEquals(n, joinedCount.get());
            assertEquals(n, server.rooms().find(pin).connectedPlayerCount());
            for (TestClient c : clients) {
                c.close();
            }
        }
    }

    @Test
    @DisplayName("TC-N10 the server keeps working after a client disappears mid-message")
    void halfLine() throws Exception {
        try (Socket s = new Socket("127.0.0.1", port)) {
            s.getOutputStream().write("{\"t\":\"HELLO\",\"role\":".getBytes());
            s.getOutputStream().flush();
        }
        try (TestClient c = new TestClient(port, "player")) {
            assertFalse(c.closedReason != null);
        }
    }
}
