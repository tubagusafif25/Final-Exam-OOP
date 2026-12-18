package livequiz.server;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import livequiz.common.Protocol;
import livequiz.common.Protocol.Errors;
import livequiz.common.Quiz;

/** Keeps every open room by its PIN (FR-02). Thread-safe. */
public final class RoomManager implements GameRoom.Listener {

    private static final int MAX_PIN_ATTEMPTS = 1_000;

    private final Map<String, GameRoom> rooms = new ConcurrentHashMap<>();
    private final Scheduler scheduler;
    private final GameRecorder recorder;
    private final SecureRandom random = new SecureRandom();

    public RoomManager(Scheduler scheduler, GameRecorder recorder) {
        this.scheduler = scheduler;
        this.recorder = recorder;
    }

    /** Opens a new room with a PIN no other open room is using. */
    public synchronized GameRoom create(Quiz quiz, Peer host) {
        String problem = quiz.problem();
        if (problem != null) {
            throw new RoomException(Errors.INVALID_QUIZ, problem);
        }
        String pin = uniquePin();
        GameRoom room = new GameRoom(pin, quiz, host, scheduler, recorder, this);
        rooms.put(pin, room);
        return room;
    }

    public GameRoom find(String pin) {
        GameRoom room = pin == null ? null : rooms.get(pin.trim());
        if (room == null) {
            throw new RoomException(Errors.NO_SUCH_ROOM,
                    "There is no game with PIN " + (pin == null ? "" : pin.trim()) + ". Check the host's screen.");
        }
        return room;
    }

    public List<GameRoom> rooms() {
        return new ArrayList<>(rooms.values());
    }

    @Override
    public void roomClosed(GameRoom room) {
        rooms.remove(room.pin(), room);
    }

    private String uniquePin() {
        int lowest = (int) Math.pow(10, Protocol.PIN_LENGTH - 1);
        int span = lowest * 9;
        for (int attempt = 0; attempt < MAX_PIN_ATTEMPTS; attempt++) {
            String pin = String.valueOf(lowest + random.nextInt(span));
            if (!rooms.containsKey(pin)) {
                return pin;
            }
        }
        throw new RoomException(Errors.SERVER_ERROR, "The server has too many open games.");
    }
}
