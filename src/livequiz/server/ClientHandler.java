package livequiz.server;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import livequiz.common.LineChannel;
import livequiz.common.Log;
import livequiz.common.Message;
import livequiz.common.MessageType;
import livequiz.common.Protocol;
import livequiz.common.Protocol.Errors;
import livequiz.common.ProtocolException;
import livequiz.common.Quiz;
import livequiz.db.DataAccessException;
import livequiz.db.GameDao;
import livequiz.db.QuizDao;

/**
 * The server's side of one client connection. It reads each message, checks the
 * sender may send it, and passes it to the right place: the quiz library, the
 * history, or the client's {@link GameRoom}. Any refusal goes back as an
 * {@code ERROR} message and the connection stays open (NFR-05).
 */
public final class ClientHandler implements Peer, LineChannel.Listener {

    /** What the client said it is in its HELLO. */
    private enum Role { UNKNOWN, HOST, PLAYER }

    private final LineChannel channel;
    private final RoomManager rooms;
    private final QuizDao quizzes;
    private final GameDao games;
    private final LiveQuizServer server;

    private Role role = Role.UNKNOWN;
    private volatile GameRoom room;

    public ClientHandler(LineChannel channel, LiveQuizServer server, RoomManager rooms, QuizDao quizzes, GameDao games) {
        this.channel = channel;
        this.server = server;
        this.rooms = rooms;
        this.quizzes = quizzes;
        this.games = games;
    }

    public void start() {
        channel.start(this);
    }

    @Override
    public void send(Message message) {
        channel.send(message);
    }

    @Override
    public String label() {
        return channel.name();
    }

    public GameRoom room() {
        return room;
    }

    public void close(String reason) {
        channel.close(reason);
    }

    // ================================================================ LineChannel.Listener

    @Override
    public void onMessage(LineChannel source, Message message) {
        server.countMessage();
        try {
            handle(message);
        } catch (RoomException e) {
            sendError(e.code(), e.getMessage(), message.type());
        } catch (DataAccessException e) {
            Log.warn(label(), "database: " + e.getMessage());
            sendError(Errors.SERVER_ERROR, "The server could not reach its database. " + e.getMessage(), message.type());
        }
    }

    @Override
    public void onBadLine(LineChannel source, ProtocolException problem) {
        Log.warn(label(), "bad line: " + problem.getMessage());
        sendError(Errors.BAD_MESSAGE, "The server did not understand that message: " + problem.getMessage(), null);
    }

    @Override
    public void onClosed(LineChannel source, String reason) {
        Log.info(label(), "disconnected: " + reason);
        GameRoom current = room;
        if (current != null) {
            current.disconnected(this);
        }
        server.removeClient(this);
    }

    // ================================================================ dispatch

    private void handle(Message m) {
        switch (m.type()) {
            case HELLO -> hello(m);
            case PING -> send(Message.of(MessageType.PONG).with("ts", m.getLong("ts", 0)));
            case BYE -> channel.close("Client left");
            case QUIZ_LIST -> quizList();
            case QUIZ_GET -> quizGet(m);
            case QUIZ_SAVE -> quizSave(m);
            case QUIZ_DELETE -> quizDelete(m);
            case HISTORY -> history();
            case EXPORT_CSV -> exportCsv(m);
            case CREATE_ROOM -> createRoom(m);
            case JOIN -> join(m);
            case REJOIN -> rejoin(m);
            case START -> requireRoom().start(this);
            case NEXT -> requireRoom().next(this);
            case END -> requireRoom().end(this);
            case ANSWER -> requireRoom().answer(this, m.getInt("index", -1), m.getInt("choice", -1));
            case CHAT -> requireRoom().chat(this, m.getString("text", ""));
            case REACT -> requireRoom().react(this, m.getString("emoji", ""));
            default -> throw new RoomException(Errors.BAD_MESSAGE, "A client cannot send " + m.type() + ".");
        }
    }

    private void hello(Message m) {
        String requested = m.getString("role", "");
        role = "host".equalsIgnoreCase(requested) ? Role.HOST : Role.PLAYER;
        Log.info(label(), "hello as " + role + " (client " + m.getString("version", "?") + ")");
        send(Message.of(MessageType.WELCOME)
                .with("serverName", server.name())
                .with("version", Protocol.VERSION));
    }

    // ================================================================ quiz library (host)

    private void quizList() {
        requireHostRole();
        List<Object> list = new ArrayList<>();
        for (Quiz quiz : quizzes.findAll()) {
            list.add(quiz.toSummaryMap());
        }
        send(Message.of(MessageType.QUIZZES).with("quizzes", list));
    }

    private void quizGet(Message m) {
        requireHostRole();
        Quiz quiz = quizzes.findById(m.getLong("id", -1))
                .orElseThrow(() -> new RoomException(Errors.NOT_FOUND, "That quiz no longer exists."));
        send(Message.of(MessageType.QUIZ).with("quiz", quiz.toMap()));
    }

    private void quizSave(Message m) {
        requireHostRole();
        Quiz quiz = Quiz.fromMap(m.getMap("quiz"));
        String problem = quiz.problem();
        if (problem != null) {
            throw new RoomException(Errors.INVALID_QUIZ, problem);
        }
        Quiz saved = quizzes.save(quiz);
        Log.info(label(), "saved quiz " + saved.id() + " '" + saved.title() + "'");
        send(Message.of(MessageType.QUIZ_SAVED).with("id", saved.id()).with("quiz", saved.toMap()));
    }

    private void quizDelete(Message m) {
        requireHostRole();
        long id = m.getLong("id", -1);
        if (!quizzes.delete(id)) {
            throw new RoomException(Errors.NOT_FOUND, "That quiz no longer exists.");
        }
        send(Message.of(MessageType.QUIZ_DELETED).with("id", id));
    }

    // ================================================================ history (host)

    private void history() {
        requireHostRole();
        send(Message.of(MessageType.GAMES).with("games", games.listGames()));
    }

    private void exportCsv(Message m) {
        requireHostRole();
        long gameId = m.getLong("gameId", -1);
        String csv = games.exportCsv(gameId);
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmm").format(new Date());
        send(Message.of(MessageType.CSV)
                .with("gameId", gameId)
                .with("fileName", "livequiz-game-" + gameId + "-" + stamp + ".csv")
                .with("text", csv));
    }

    // ================================================================ rooms

    private void createRoom(Message m) {
        requireHostRole();
        leaveCurrentRoom();
        Quiz quiz = quizzes.findById(m.getLong("quizId", -1))
                .orElseThrow(() -> new RoomException(Errors.NOT_FOUND, "That quiz no longer exists."));
        GameRoom created = rooms.create(quiz, this);
        room = created;
        Log.info(label(), "opened room " + created.pin() + " for '" + quiz.title() + "'");
        send(created.roomCreatedMessage());
    }

    private void join(Message m) {
        GameRoom target = rooms.find(m.getString("pin", ""));
        leaveCurrentRoom();
        Player player = target.join(this, m.getString("name", ""));
        role = Role.PLAYER;
        room = target;
        Log.info(label(), "'" + player.name() + "' joined room " + target.pin());
    }

    private void rejoin(Message m) {
        GameRoom target = rooms.find(m.getString("pin", ""));
        if (target != room) {
            leaveCurrentRoom();
        }
        GameRoom.Role result = target.rejoin(this, m.getString("token", ""));
        role = result == GameRoom.Role.HOST ? Role.HOST : Role.PLAYER;
        room = target;
        Log.info(label(), "rejoined room " + target.pin() + " as " + result);
    }

    private void leaveCurrentRoom() {
        GameRoom current = room;
        if (current != null) {
            room = null;
            current.disconnected(this);
        }
    }

    private GameRoom requireRoom() {
        GameRoom current = room;
        if (current == null) {
            throw new RoomException(Errors.NOT_ALLOWED, "You are not in a game.");
        }
        return current;
    }

    private void requireHostRole() {
        if (role != Role.HOST) {
            throw new RoomException(Errors.NOT_ALLOWED, "Only a host can do that.");
        }
    }

    private void sendError(String code, String text, MessageType inReplyTo) {
        Message error = Message.of(MessageType.ERROR).with("code", code).with("message", text);
        if (inReplyTo != null) {
            error.with("re", inReplyTo.name());
        }
        send(error);
    }
}
