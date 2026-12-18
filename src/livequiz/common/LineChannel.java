package livequiz.common;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * A socket that sends and receives {@link Message}s, one JSON line each.
 *
 * <p>Used by both the server (one per client) and the client (one to the server), so the
 * framing rules live in one place. Each channel has two threads:
 * <ul>
 *   <li>a <b>reader</b> that turns lines into messages and hands them to the {@link Listener};</li>
 *   <li>a <b>writer</b> that drains an outgoing queue, so {@link #send} never blocks the caller.
 *       A slow or frozen peer therefore cannot stall a game for everyone else.</li>
 * </ul>
 * A connection silent for {@link Protocol#CONNECTION_TIMEOUT_MS} is closed (NFR-02).
 */
public final class LineChannel implements Closeable {

    /** Receives what happens on the channel. Called on the channel's reader thread. */
    public interface Listener {
        void onMessage(LineChannel channel, Message message);

        /** A line arrived that is not a valid message. The channel stays open. */
        void onBadLine(LineChannel channel, ProtocolException problem);

        /** Called exactly once, when the channel closes for any reason. */
        void onClosed(LineChannel channel, String reason);
    }

    /** More queued messages than this means the peer is not reading: drop it. */
    private static final int MAX_QUEUED_MESSAGES = 2_000;
    private static final String POISON = "\u0000close";

    private final Socket socket;
    private final String name;
    private final BlockingQueue<String> outgoing = new LinkedBlockingQueue<>();
    private final AtomicBoolean closed = new AtomicBoolean(false);
    private volatile Listener listener;
    private volatile long lastReceivedAt = System.currentTimeMillis();

    public LineChannel(Socket socket, String name) {
        this.socket = socket;
        this.name = name;
    }

    public String name() {
        return name;
    }

    public String remoteAddress() {
        return String.valueOf(socket.getRemoteSocketAddress());
    }

    public long lastReceivedAt() {
        return lastReceivedAt;
    }

    public boolean isOpen() {
        return !closed.get();
    }

    /** Starts the reader and writer threads. */
    public void start(Listener channelListener) {
        this.listener = channelListener;
        try {
            socket.setSoTimeout(Protocol.CONNECTION_TIMEOUT_MS);
            socket.setTcpNoDelay(true);
        } catch (IOException e) {
            close("Could not configure socket: " + e.getMessage());
            return;
        }
        Thread reader = new Thread(this::readLoop, name + "-reader");
        Thread writer = new Thread(this::writeLoop, name + "-writer");
        reader.setDaemon(true);
        writer.setDaemon(true);
        reader.start();
        writer.start();
    }

    /** Queues a message for sending. Never blocks. Ignored after the channel has closed. */
    public void send(Message message) {
        if (closed.get()) {
            return;
        }
        if (outgoing.size() >= MAX_QUEUED_MESSAGES) {
            close("Peer is not reading its messages");
            return;
        }
        outgoing.offer(message.toLine());
    }

    @Override
    public void close() {
        close("Closed locally");
    }

    public void close(String reason) {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        outgoing.clear();
        outgoing.offer(POISON);
        try {
            socket.close();
        } catch (IOException ignored) {
            // Already closing; nothing more to do.
        }
        Listener current = listener;
        if (current != null) {
            current.onClosed(this, reason);
        }
    }

    private void readLoop() {
        try (BufferedReader in = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))) {
            while (!closed.get()) {
                String line = readBoundedLine(in);
                if (line == null) {
                    close("Connection closed by peer");
                    return;
                }
                lastReceivedAt = System.currentTimeMillis();
                if (line.isBlank()) {
                    continue;
                }
                dispatch(line);
            }
        } catch (SocketTimeoutException e) {
            close("No response for " + Protocol.CONNECTION_TIMEOUT_MS / 1000 + " seconds");
        } catch (IOException e) {
            close("Connection lost: " + e.getMessage());
        }
    }

    private void dispatch(String line) {
        Message message;
        try {
            message = Message.parse(line);
        } catch (ProtocolException e) {
            listener.onBadLine(this, e);
            return;
        }
        try {
            listener.onMessage(this, message);
        } catch (RuntimeException e) {
            // A bug in handling one message must not kill the connection.
            System.err.println("[" + name + "] error handling " + message.type() + ": " + e);
            e.printStackTrace();
        }
    }

    /**
     * Reads one line, refusing lines longer than {@link Protocol#MAX_LINE_LENGTH}
     * ({@code BufferedReader.readLine} has no limit, so a hostile peer could exhaust memory).
     */
    private static String readBoundedLine(BufferedReader in) throws IOException {
        StringBuilder line = new StringBuilder();
        while (true) {
            int c = in.read();
            if (c == -1) {
                return line.length() == 0 ? null : line.toString();
            }
            if (c == '\n') {
                return line.toString();
            }
            if (c != '\r') {
                line.append((char) c);
            }
            if (line.length() > Protocol.MAX_LINE_LENGTH) {
                // Skip the rest of the oversized line, then report it as bad.
                while (c != -1 && c != '\n') {
                    c = in.read();
                }
                return "{\"t\":\"__too_long__\"}";
            }
        }
    }

    private void writeLoop() {
        try (Writer out = new BufferedWriter(
                new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8))) {
            while (true) {
                String line = outgoing.take();
                if (POISON.equals(line)) {
                    return;
                }
                out.write(line);
                out.write('\n');
                if (outgoing.isEmpty()) {
                    out.flush();
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException e) {
            close("Could not send: " + e.getMessage());
        }
    }
}
