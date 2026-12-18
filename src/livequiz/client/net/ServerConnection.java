package livequiz.client.net;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import livequiz.common.LineChannel;
import livequiz.common.Message;
import livequiz.common.MessageType;
import livequiz.common.Protocol;
import livequiz.common.ProtocolException;

/**
 * The client's link to the server. It has no Swing code, so the GUI, the bot swarm
 * and the tests all use it. Callbacks run on the {@link Executor} given to the
 * constructor: the GUI passes {@code SwingUtilities::invokeLater}, so listeners
 * always run on the Swing event thread.
 *
 * <p>Failure handling (spec: "server down, the client should know this"):
 * <ul>
 *   <li>a PING every 5 s keeps the line alive; 15 s of silence closes it;</li>
 *   <li>an unexpected close switches to {@link Status#RECONNECTING} and retries after
 *       1, 2, 4, 8, 8 and 8 seconds;</li>
 *   <li>after reconnecting it sends HELLO and, if it was in a game, REJOIN with its
 *       token, so the player keeps their score (FR-10);</li>
 *   <li>if every retry fails the status becomes {@link Status#LOST}.</li>
 * </ul>
 */
public final class ServerConnection {

    public enum Status { DISCONNECTED, CONNECTING, CONNECTED, RECONNECTING, LOST }

    public interface Listener {
        void onMessage(Message message);

        default void onStatus(Status status, String detail) {
        }
    }

    private static final int CONNECT_TIMEOUT_MS = 4_000;
    private static final int[] RETRY_DELAYS_S = {1, 2, 4, 8, 8, 8};

    private final Executor callbacks;
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private final ScheduledExecutorService background = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "connection");
        t.setDaemon(true);
        return t;
    });

    private volatile LineChannel channel;
    private volatile Status status = Status.DISCONNECTED;
    private volatile String host;
    private volatile int port;
    private volatile String role = "player";
    private volatile String sessionPin;
    private volatile String sessionToken;
    private volatile boolean wantConnected;
    private volatile String serverName = "";
    private volatile long lastPingSentAt;
    private volatile long latencyMs = -1;

    public ServerConnection(Executor callbacks) {
        this.callbacks = callbacks;
        background.scheduleAtFixedRate(this::heartbeat,
                Protocol.HEARTBEAT_INTERVAL_MS, Protocol.HEARTBEAT_INTERVAL_MS, TimeUnit.MILLISECONDS);
    }

    public void addListener(Listener listener) {
        listeners.add(listener);
    }

    public void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    public Status status() {
        return status;
    }

    public boolean isConnected() {
        return status == Status.CONNECTED;
    }

    public String host() {
        return host;
    }

    public int port() {
        return port;
    }

    public String serverName() {
        return serverName;
    }

    /** Round-trip time of the last heartbeat, or -1 before the first one. Shown as a hint on the status badge. */
    public long latencyMs() {
        return latencyMs;
    }

    /**
     * Connects and says hello. Blocks for up to a few seconds, so the GUI calls it off
     * the event thread. Throws if the server cannot be reached.
     */
    public synchronized void connect(String newHost, int newPort, String newRole) throws IOException {
        if (isConnected() && newHost.equals(host) && newPort == port) {
            if (!newRole.equals(role)) {
                role = newRole;
                send(hello());
            }
            return;
        }
        closeChannel();
        this.host = newHost;
        this.port = newPort;
        this.role = newRole;
        this.wantConnected = true;
        setStatus(Status.CONNECTING, newHost + ":" + newPort);
        try {
            openChannel();
        } catch (IOException e) {
            wantConnected = false;
            setStatus(Status.DISCONNECTED, e.getMessage());
            throw e;
        }
        setStatus(Status.CONNECTED, newHost + ":" + newPort);
    }

    /** Remembers the game this client is in, so a reconnect can rejoin it. */
    public void setSession(String pin, String token) {
        this.sessionPin = pin;
        this.sessionToken = token;
    }

    public void clearSession() {
        this.sessionPin = null;
        this.sessionToken = null;
    }

    public boolean hasSession() {
        return sessionToken != null;
    }

    public void send(Message message) {
        LineChannel current = channel;
        if (current != null) {
            current.send(message);
        }
    }

    /** The user chose to leave: say goodbye and do not reconnect. */
    public synchronized void disconnect() {
        wantConnected = false;
        clearSession();
        LineChannel current = channel;
        if (current != null) {
            current.send(Message.of(MessageType.BYE));
            // Give the writer a moment to send BYE before the socket closes.
            background.schedule(() -> current.close("Left"), 150, TimeUnit.MILLISECONDS);
        }
        channel = null;
        setStatus(Status.DISCONNECTED, "Left");
    }

    public void shutdown() {
        disconnect();
        background.shutdownNow();
    }

    // ================================================================ internals

    private void openChannel() throws IOException {
        Socket socket = new Socket();
        socket.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT_MS);
        LineChannel created = new LineChannel(socket, "server");
        channel = created;
        created.start(new LineChannel.Listener() {
            @Override
            public void onMessage(LineChannel source, Message message) {
                handleIncoming(message);
            }

            @Override
            public void onBadLine(LineChannel source, ProtocolException problem) {
                System.err.println("[client] bad line from server: " + problem.getMessage());
            }

            @Override
            public void onClosed(LineChannel source, String reason) {
                channelClosed(source, reason);
            }
        });
        created.send(hello());
        if (sessionToken != null) {
            created.send(Message.of(MessageType.REJOIN).with("pin", sessionPin).with("token", sessionToken));
        }
    }

    private Message hello() {
        return Message.of(MessageType.HELLO).with("role", role).with("version", Protocol.VERSION);
    }

    private void handleIncoming(Message message) {
        if (message.type() == MessageType.PONG) {
            long sent = message.getLong("ts", 0);
            if (sent > 0) {
                latencyMs = System.currentTimeMillis() - sent;
            }
            return;
        }
        if (message.type() == MessageType.WELCOME) {
            serverName = message.getString("serverName", "");
        }
        if (message.type() == MessageType.ERROR && "BAD_TOKEN".equals(message.getString("code"))) {
            clearSession();
        }
        for (Listener listener : listeners) {
            callbacks.execute(() -> listener.onMessage(message));
        }
    }

    private void channelClosed(LineChannel source, String reason) {
        if (source != channel) {
            return; // An old channel we already replaced.
        }
        channel = null;
        if (!wantConnected) {
            setStatus(Status.DISCONNECTED, reason);
            return;
        }
        setStatus(Status.RECONNECTING, reason);
        background.execute(() -> reconnect(0));
    }

    private void reconnect(int attempt) {
        if (!wantConnected || channel != null) {
            return;
        }
        if (attempt >= RETRY_DELAYS_S.length) {
            wantConnected = false;
            setStatus(Status.LOST, "Could not reach the server at " + host + ":" + port + ".");
            return;
        }
        int delay = RETRY_DELAYS_S[attempt];
        setStatus(Status.RECONNECTING, "Trying again in " + delay + " s (attempt " + (attempt + 1) + " of "
                + RETRY_DELAYS_S.length + ")");
        background.schedule(() -> {
            if (!wantConnected) {
                return;
            }
            try {
                synchronized (this) {
                    openChannel();
                }
                setStatus(Status.CONNECTED, "Reconnected");
            } catch (IOException e) {
                reconnect(attempt + 1);
            }
        }, delay, TimeUnit.SECONDS);
    }

    private void heartbeat() {
        LineChannel current = channel;
        if (current != null && current.isOpen()) {
            lastPingSentAt = System.currentTimeMillis();
            current.send(Message.of(MessageType.PING).with("ts", lastPingSentAt));
        }
    }

    private synchronized void closeChannel() {
        LineChannel current = channel;
        channel = null;
        if (current != null) {
            current.close("Replaced");
        }
    }

    private void setStatus(Status newStatus, String detail) {
        status = newStatus;
        for (Listener listener : listeners) {
            callbacks.execute(() -> listener.onStatus(newStatus, detail));
        }
    }
}
