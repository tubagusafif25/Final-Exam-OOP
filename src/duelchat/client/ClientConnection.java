package duelchat.client;

import duelchat.common.Constants;
import duelchat.common.LineProtocol;
import duelchat.common.Message;
import duelchat.common.Protocol;
import duelchat.common.ProtocolException;

import java.io.Closeable;
import java.io.EOFException;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Client side of the connection: owns the socket, runs the reader thread and
 * forwards every inbound frame to a {@link Listener}.
 *
 * <p>The listener is called from the reader thread, so GUI implementations must
 * hop onto the Event Dispatch Thread (they do, via
 * {@code SwingUtilities.invokeLater}).</p>
 */
public final class ClientConnection implements Closeable {

    /** Callbacks raised by the reader thread. */
    public interface Listener {
        /** A well-formed frame arrived. */
        void onMessage(Message message);

        /** The connection is gone; {@code reason} is safe to show to the user. */
        void onClosed(String reason);
    }

    private final Protocol protocol;
    private final Thread reader;
    private final AtomicBoolean closeNotified = new AtomicBoolean();

    private volatile Listener listener;
    private volatile boolean closed;
    private volatile boolean userInitiated;
    private volatile String closedReason;

    public ClientConnection(String host, int port) throws IOException {
        Socket socket = new Socket();
        socket.connect(new InetSocketAddress(host, port), Constants.CONNECT_TIMEOUT_MS);
        socket.setTcpNoDelay(true);
        this.protocol = new LineProtocol(socket);
        this.reader = new Thread(this::readLoop, "duelchat-reader");
        this.reader.setDaemon(true);
        this.reader.start();
    }

    /**
     * Attaches the listener. If the connection died before anyone attached one,
     * the pending {@code onClosed} is delivered right here instead of being
     * lost — the GUI must always learn that the server went away.
     */
    public synchronized void setListener(Listener listener) {
        this.listener = listener;
        notifyClosed();
    }

    /** @throws IOException if the socket cannot carry the frame. */
    public void send(Message message) throws IOException {
        protocol.write(message);
    }

    /** UI-friendly variant: failures are reported through {@code onClosed}. */
    public void sendQuietly(Message message) {
        if (closed) {
            return;
        }
        try {
            protocol.write(message);
        } catch (IOException e) {
            closeWithReason("Connection lost: " + e.getMessage());
        }
    }

    /** Closes from the UI side; the listener is told "Disconnected". */
    @Override
    public void close() {
        userInitiated = true;
        closeSocket();
    }

    public boolean isClosed() {
        return closed;
    }

    // -- internals ----------------------------------------------------------

    private void readLoop() {
        String reason = "Connection closed by server";
        try {
            while (true) {
                Message message = protocol.read();
                Listener current = listener;
                if (current != null) {
                    current.onMessage(message);
                }
            }
        } catch (ProtocolException e) {
            reason = "Protocol error: " + e.getMessage();
        } catch (EOFException e) {
            reason = "Connection closed by server";
        } catch (IOException e) {
            reason = "Connection error: " + e.getMessage();
        } finally {
            closeSocket();
            closedReason = userInitiated ? "Disconnected" : reason;
            notifyClosed();
        }
    }

    private void closeWithReason(String reason) {
        if (closed) {
            return;
        }
        closeSocket();
        closedReason = reason;
        notifyClosed();
    }

    /** Delivers {@code onClosed} exactly once, as soon as a listener exists. */
    private void notifyClosed() {
        Listener current = listener;
        String reason = closedReason;
        if (current == null || reason == null) {
            return;
        }
        if (closeNotified.compareAndSet(false, true)) {
            current.onClosed(reason);
        }
    }

    private synchronized void closeSocket() {
        if (closed) {
            return;
        }
        closed = true;
        try {
            protocol.close();
        } catch (IOException ignored) {
            // Nothing left to release.
        }
    }
}
