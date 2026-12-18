package duelchat.server;

import duelchat.common.LineProtocol;
import duelchat.common.Message;
import duelchat.common.MessageType;
import duelchat.common.Protocol;
import duelchat.common.ProtocolException;

import java.io.Closeable;
import java.io.EOFException;
import java.io.IOException;
import java.net.Socket;

/**
 * One connected peer: owns its socket, its reader thread and its per-connection
 * state (authenticated {@link User}, current {@link GameSession}).
 *
 * <p>Threading: the server submits every handler to a cached thread pool, so
 * the model is "one thread per connection" — a blocked client only ever blocks
 * itself.</p>
 */
public final class ClientHandler implements Runnable, Closeable {

    private final GameServer server;
    private final Socket socket;
    private final Protocol protocol;
    private final String remote;

    private volatile User user;
    private volatile String username;
    private volatile GameSession game;
    private volatile boolean closed;

    public ClientHandler(GameServer server, Socket socket) throws IOException {
        this.server = server;
        this.socket = socket;
        socket.setTcpNoDelay(true);
        this.remote = String.valueOf(socket.getRemoteSocketAddress());
        this.protocol = new LineProtocol(socket);
    }

    @Override
    public void run() {
        server.log("connection opened: " + remote);
        try {
            while (!closed) {
                Message message;
                try {
                    message = protocol.read();
                } catch (ProtocolException e) {
                    // The reader is still aligned on the next newline, so the
                    // connection survives a malformed frame: report and continue.
                    send(new Message(MessageType.ERR, "Protocol error: " + e.getMessage()));
                    server.log(remote + " protocol error: " + e.getMessage());
                    continue;
                }
                server.dispatch(this, message);
            }
        } catch (EOFException e) {
            server.log(name() + " closed the connection");
        } catch (IOException e) {
            server.log(name() + " I/O error: " + e.getMessage());
        } finally {
            close();
            server.disconnect(this);
        }
    }

    // -- outbound -----------------------------------------------------------

    /** Sends a frame; a dead socket closes the handler instead of throwing. */
    public void send(Message message) {
        if (closed) {
            return;
        }
        try {
            protocol.write(message);
        } catch (IOException e) {
            server.log("dropping " + name() + " (" + e.getMessage() + ")");
            close();
        }
    }

    public void sendOk(String... args) {
        send(new Message(MessageType.OK, args));
    }

    public void sendError(String reason) {
        send(new Message(MessageType.ERR, reason));
    }

    @Override
    public synchronized void close() {
        if (closed) {
            return;
        }
        closed = true;
        try {
            protocol.close();
        } catch (IOException ignored) {
            // Nothing left to salvage.
        }
    }

    public boolean isClosed() {
        return closed;
    }

    // -- per-connection state ----------------------------------------------

    /** Display name: the username once authenticated, the socket otherwise. */
    public String name() {
        String known = username;
        return known != null ? known : remote;
    }

    /**
     * The authenticated username. Unlike {@link #user()} it survives a
     * {@code LOGOUT}, so the lobby can still remove the entry.
     *
     * @return {@code null} if this connection never authenticated
     */
    public String username() {
        return username;
    }

    public User user() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
        // Cleared together with the user: after a rejected login the connection
        // must not keep claiming someone else's name in the logs.
        this.username = (user != null) ? user.username() : null;
    }

    public boolean isAuthenticated() {
        return user != null;
    }

    public GameSession game() {
        return game;
    }

    public void setGame(GameSession game) {
        this.game = game;
    }

    public String remote() {
        return remote;
    }

    @Override
    public String toString() {
        return name() + "@" + remote;
    }
}
