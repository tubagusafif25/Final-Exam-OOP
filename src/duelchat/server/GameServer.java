package duelchat.server;

import duelchat.common.Constants;
import duelchat.common.Message;
import duelchat.common.MessageType;

import java.io.Closeable;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The DuelChat server.
 *
 * <p>Responsibilities:</p>
 * <ul>
 *   <li>accept connections and hand each one to a {@link ClientHandler}
 *       running on the cached thread pool (thread-per-connection);</li>
 *   <li>route every inbound frame to the matching {@link ServerCommand};</li>
 *   <li>own the shared {@link Lobby} and the {@link UserRepository} store.</li>
 * </ul>
 */
public final class GameServer implements Closeable {

    private final ServerSocket serverSocket;
    private final UserRepository users;
    private final Lobby lobby = new Lobby();
    private final List<ClientHandler> handlers = new CopyOnWriteArrayList<>();
    private final Map<MessageType, ServerCommand> commands = new EnumMap<>(MessageType.class);
    private final ExecutorService pool = Executors.newCachedThreadPool(runnable -> {
        Thread thread = new Thread(runnable, "duelchat-client");
        thread.setDaemon(true);
        return thread;
    });

    private volatile boolean running = true;

    public GameServer(int port, UserRepository users) throws IOException {
        this.serverSocket = new ServerSocket(port);
        this.users = users;
        registerCommands();
    }

    // -- lifecycle ----------------------------------------------------------

    /**
     * Accept loop; blocks until {@link #close()} is called (Ctrl-C or the
     * shutdown hook), then performs the cleanup in its {@code finally}.
     */
    public void start() throws IOException {
        log("listening on port " + serverSocket.getLocalPort());
        try {
            while (running) {
                Socket socket = serverSocket.accept();
                try {
                    ClientHandler handler = new ClientHandler(this, socket);
                    handlers.add(handler);
                    pool.execute(handler);
                } catch (IOException e) {
                    log("rejected connection: " + e.getMessage());
                    try {
                        socket.close();
                    } catch (IOException ignored) {
                        // already gone
                    }
                }
            }
        } catch (SocketException e) {
            if (running) {
                log("accept failed: " + e.getMessage());
            }
        } finally {
            close();
        }
    }

    /** Idempotent: tells clients why, drops every socket, releases the store. */
    @Override
    public synchronized void close() {
        if (!running) {
            return;
        }
        running = false;
        log("shutting down");
        Message stop = new Message(MessageType.SERVER_STOP, "Server is shutting down");
        for (ClientHandler handler : handlers) {
            handler.send(stop);
            handler.close();
        }
        handlers.clear();
        try {
            serverSocket.close();
        } catch (IOException ignored) {
            // already closed
        }
        pool.shutdownNow();
        try {
            users.close();
        } catch (IOException e) {
            log("closing the user store failed: " + e.getMessage());
        }
    }

    // -- dispatching --------------------------------------------------------

    /**
     * Validates and executes one inbound frame. Protocol-level misuse becomes
     * an {@code ERR}; business rules become {@link CommandException}s; anything
     * else is logged and answered with a generic error so no stack trace can
     * leak to the client.
     */
    public void dispatch(ClientHandler client, Message message) {
        MessageType type = message.type();
        if (type.direction() != MessageType.Direction.CLIENT_TO_SERVER) {
            client.sendError("Clients may not send " + type.code());
            return;
        }
        ServerCommand command = commands.get(type);
        if (command == null) {
            client.sendError("Unsupported command " + type.code());
            return;
        }
        try {
            command.execute(client, message);
        } catch (CommandException e) {
            client.sendError(e.getMessage());
        } catch (NumberFormatException e) {
            client.sendError("Numeric argument expected for " + type.code());
        } catch (Exception e) {
            log("error while handling " + type.code() + " from " + client.name() + ": " + e);
            client.sendError("Internal server error");
        }
    }

    /**
     * Called once per connection from its own thread: detaches the handler,
     * resolves any game it was taking part in and updates the roster.
     */
    void disconnect(ClientHandler client) {
        handlers.remove(client);

        GameSession game = client.game();
        if (game != null) {
            game.opponentLeft(client);
        }
        if (client.isAuthenticated() && lobby.leave(client)) {
            String username = client.username();
            lobby.broadcast(new Message(MessageType.LEAVE, username));
            broadcastUsers();
            log(username + " left the lobby");
        }
        log("connection closed: " + client.name());
    }

    // -- command table ------------------------------------------------------

    private void registerCommands() {

        commands.put(MessageType.REGISTER, (client, message) -> {
            if (client.isAuthenticated()) {
                throw new CommandException("You are already logged in");
            }
            String username = validateUsername(message.arg(0));
            String password = message.arg(1);
            if (password.length() < Constants.MIN_PASSWORD
                    || password.length() > Constants.MAX_PASSWORD) {
                throw new CommandException(
                        "Password must be " + Constants.MIN_PASSWORD + "-"
                                + Constants.MAX_PASSWORD + " characters");
            }
            if (users.find(username).isPresent()) {
                throw new CommandException("Username already taken");
            }
            User user = User.create(username, password);
            try {
                users.save(user);
            } catch (IOException e) {
                throw new CommandException("Could not store the new account");
            }
            authenticate(client, user, "REGISTERED");
        });

        commands.put(MessageType.LOGIN, (client, message) -> {
            if (client.isAuthenticated()) {
                throw new CommandException("You are already logged in");
            }
            String username = message.arg(0);
            String password = message.arg(1);
            User user = users.find(username).orElse(null);
            // Same message for "no such user" and "wrong password": the login
            // form must not reveal which accounts exist.
            if (user == null || !user.matchesPassword(password)) {
                throw new CommandException("Unknown username or password");
            }
            authenticate(client, user, "LOGGED_IN");
        });

        commands.put(MessageType.LOGOUT, (client, message) -> {
            requireLogin(client);
            GameSession game = client.game();
            if (game != null) {
                if (!game.isFinished()) {
                    game.forfeit(client);
                }
                game.leaveGame(client);
            }
            String username = client.username();
            if (lobby.leave(client)) {
                lobby.broadcast(new Message(MessageType.LEAVE, username));
                broadcastUsers();
            }
            client.setUser(null);
            client.sendOk("LOGGED_OUT");
            log(username + " logged out");
        });

        commands.put(MessageType.CHAT, (client, message) -> {
            requireLogin(client);
            String text = message.arg(0);
            if (text.isBlank()) {
                throw new CommandException("Message must not be empty");
            }
            if (text.length() > Constants.MAX_CHAT) {
                throw new CommandException(
                        "Message too long (max " + Constants.MAX_CHAT + " characters)");
            }
            Message chat = new Message(MessageType.MESSAGE, client.username(), text);
            lobby.record(chat);
            lobby.broadcast(chat);
        });

        commands.put(MessageType.USER_LIST, (client, message) -> {
            requireLogin(client);
            client.send(new Message(MessageType.USERS, String.join(",", lobby.usernames())));
        });

        commands.put(MessageType.HISTORY, (client, message) -> {
            requireLogin(client);
            for (Message past : lobby.history()) {
                client.send(past);
            }
        });

        commands.put(MessageType.PING, (client, message) ->
                client.send(new Message(MessageType.PONG)));

        commands.put(MessageType.INVITE, (client, message) -> {
            requireLogin(client);
            String targetName = message.arg(0);
            if (targetName.equals(client.username())) {
                throw new CommandException("You cannot play against yourself");
            }
            if (client.game() != null) {
                throw new CommandException("Finish your current game first");
            }
            ClientHandler target = lobby.find(targetName);
            if (target == null) {
                throw new CommandException(targetName + " is not online");
            }
            if (target.game() != null) {
                throw new CommandException(targetName + " is busy in a game");
            }
            lobby.invite(client.username(), targetName);
            target.send(new Message(MessageType.INVITATION, client.username()));
            client.sendOk("INVITE_SENT", targetName);
        });

        commands.put(MessageType.ACCEPT, (client, message) -> {
            requireLogin(client);
            String inviterName = message.arg(0);
            ClientHandler inviter = requirePendingInvitation(client, inviterName);
            if (inviter.game() != null || client.game() != null) {
                throw new CommandException("A player is already in a game");
            }
            lobby.clearInvitation(client.username());

            GameSession game = new GameSession(this, inviter, client);
            inviter.setGame(game);
            client.setGame(game);
            client.sendOk("INVITE_ACCEPTED", inviterName);
            game.start();
        });

        commands.put(MessageType.DECLINE, (client, message) -> {
            requireLogin(client);
            String inviterName = message.arg(0);
            requirePendingInvitation(client, inviterName);
            lobby.clearInvitation(client.username());

            ClientHandler inviter = lobby.find(inviterName);
            if (inviter != null) {
                inviter.send(new Message(MessageType.NOTICE,
                        client.username() + " declined your invitation"));
            }
            client.sendOk("INVITE_DECLINED", inviterName);
        });

        commands.put(MessageType.MOVE, (client, message) -> {
            requireLogin(client);
            int row;
            int col;
            try {
                row = message.intArg(0);
                col = message.intArg(1);
            } catch (NumberFormatException e) {
                throw new CommandException("MOVE expects two numbers: row and column (0-2)");
            }
            requireGame(client).handleMove(client, row, col);
        });

        commands.put(MessageType.REMATCH, (client, message) -> {
            requireLogin(client);
            requireGame(client).rematch(client);
        });

        commands.put(MessageType.FORFEIT, (client, message) -> {
            requireLogin(client);
            requireGame(client).forfeit(client);
        });

        commands.put(MessageType.LEAVE_GAME, (client, message) -> {
            requireLogin(client);
            requireGame(client).leaveGame(client);
        });
    }

    // -- shared helpers -----------------------------------------------------

    /**
     * Logs the player in: attaches the user, joins the lobby, acknowledges,
     * replays the roster and the chat history, then tells everyone else.
     */
    private void authenticate(ClientHandler client, User user, String okCode)
            throws CommandException {
        client.setUser(user);
        if (!lobby.join(client)) {
            client.setUser(null);
            throw new CommandException(
                    "This account is already logged in from another connection");
        }
        client.sendOk(okCode, user.username());
        lobby.broadcastExcept(client, new Message(MessageType.JOIN, user.username()));
        broadcastUsers();
        // The roster and the chat history are NOT pushed here: between this
        // reply and the lobby window taking over as listener they would race
        // the reader thread. The lobby asks for both explicitly on entry.
        log(user.username() + " logged in");
    }

    /**
     * Persists the outcome of a finished game: a win/loss pair, or two draws.
     */
    void recordResult(ClientHandler playerX, ClientHandler playerO, ClientHandler winner) {
        if (winner == null) {
            saveStat(playerX, Stat.DRAW);
            saveStat(playerO, Stat.DRAW);
        } else {
            ClientHandler loser = (winner == playerX) ? playerO : playerX;
            saveStat(winner, Stat.WIN);
            saveStat(loser, Stat.LOSS);
        }
    }

    private void saveStat(ClientHandler client, Stat stat) {
        User user = client.user();
        if (user == null) {
            return;
        }
        switch (stat) {
            case WIN:
                user.recordWin();
                break;
            case LOSS:
                user.recordLoss();
                break;
            default:
                user.recordDraw();
                break;
        }
        try {
            users.save(user);
        } catch (IOException e) {
            // The match result stays in memory; only persistence failed.
            log("could not persist statistics for " + user.username() + ": " + e.getMessage());
        }
    }

    private enum Stat {WIN, LOSS, DRAW}

    private void broadcastUsers() {
        lobby.broadcast(new Message(MessageType.USERS, String.join(",", lobby.usernames())));
    }

    private static void requireLogin(ClientHandler client) throws CommandException {
        if (!client.isAuthenticated()) {
            throw new CommandException("You must log in first");
        }
    }

    private static GameSession requireGame(ClientHandler client) throws CommandException {
        GameSession game = client.game();
        if (game == null) {
            throw new CommandException("You are not in a game");
        }
        return game;
    }

    /**
     * Validates that {@code inviterName} really has a pending invitation
     * addressed to {@code client} and that they are still connected.
     */
    private ClientHandler requirePendingInvitation(ClientHandler client, String inviterName)
            throws CommandException {
        String pending = lobby.inviterOf(client.username());
        if (pending == null || !pending.equals(inviterName)) {
            throw new CommandException("No pending invitation from " + inviterName);
        }
        ClientHandler inviter = lobby.find(inviterName);
        if (inviter == null) {
            lobby.clearInvitation(client.username());
            throw new CommandException(inviterName + " is no longer online");
        }
        return inviter;
    }

    private static String validateUsername(String raw) throws CommandException {
        if (raw.length() < Constants.MIN_USERNAME || raw.length() > Constants.MAX_USERNAME
                || !raw.matches("[A-Za-z0-9_]+")) {
            throw new CommandException("Username must be " + Constants.MIN_USERNAME + "-"
                    + Constants.MAX_USERNAME + " characters using letters, digits or _");
        }
        return raw;
    }

    public void log(String message) {
        System.out.printf("[%tT] %s%n", new java.util.Date(), message);
    }

    public int port() {
        return serverSocket.getLocalPort();
    }

    public Lobby lobby() {
        return lobby;
    }
}
