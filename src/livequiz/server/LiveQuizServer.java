package livequiz.server;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import livequiz.common.LineChannel;
import livequiz.common.Log;
import livequiz.db.GameDao;
import livequiz.db.QuizDao;

/**
 * Accepts TCP connections and gives each one a {@link ClientHandler}.
 * Start it with {@link #start()}; stop it with {@link #close()}. Tests start one
 * on port 0 (any free port) and read the real port from {@link #port()}.
 */
public final class LiveQuizServer implements AutoCloseable {

    private final String name;
    private final int requestedPort;
    private final QuizDao quizzes;
    private final GameDao games;
    private final ExecutorScheduler scheduler = new ExecutorScheduler();
    private final RoomManager rooms;
    private final Set<ClientHandler> clients = ConcurrentHashMap.newKeySet();
    private final AtomicInteger connectionCounter = new AtomicInteger();
    private final AtomicLong messageCounter = new AtomicLong();

    private ServerSocket serverSocket;
    private Thread acceptThread;

    public LiveQuizServer(String name, int port, QuizDao quizzes, GameDao games) {
        this.name = name;
        this.requestedPort = port;
        this.quizzes = quizzes;
        this.games = games;
        this.rooms = new RoomManager(scheduler, games);
    }

    public void start() throws IOException {
        serverSocket = new ServerSocket(requestedPort);
        acceptThread = new Thread(this::acceptLoop, "acceptor");
        acceptThread.setDaemon(true);
        acceptThread.start();
        Log.info("server", "listening on TCP port " + port());
    }

    public String name() {
        return name;
    }

    public int port() {
        return serverSocket == null ? requestedPort : serverSocket.getLocalPort();
    }

    public RoomManager rooms() {
        return rooms;
    }

    public List<ClientHandler> clients() {
        return List.copyOf(clients);
    }

    /** Total messages received since start: shown on the server console. */
    public long messageCount() {
        return messageCounter.get();
    }

    void countMessage() {
        messageCounter.incrementAndGet();
    }

    void removeClient(ClientHandler client) {
        clients.remove(client);
    }

    private void acceptLoop() {
        while (!serverSocket.isClosed()) {
            try {
                Socket socket = serverSocket.accept();
                String label = "client-" + connectionCounter.incrementAndGet();
                LineChannel channel = new LineChannel(socket, label);
                ClientHandler handler = new ClientHandler(channel, this, rooms, quizzes, games);
                clients.add(handler);
                Log.info(label, "connected from " + socket.getRemoteSocketAddress());
                handler.start();
            } catch (SocketException e) {
                if (!serverSocket.isClosed()) {
                    Log.warn("server", "accept failed: " + e.getMessage());
                }
            } catch (IOException e) {
                Log.warn("server", "accept failed: " + e.getMessage());
            }
        }
    }

    @Override
    public void close() {
        try {
            if (serverSocket != null) {
                serverSocket.close();
            }
        } catch (IOException ignored) {
            // Shutting down anyway.
        }
        for (ClientHandler client : clients) {
            client.close("Server shutting down");
        }
        scheduler.close();
        Log.info("server", "stopped");
    }
}
