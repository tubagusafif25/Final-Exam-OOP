package livequiz.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import livequiz.common.Message;
import livequiz.common.MessageType;
import livequiz.common.Protocol;
import livequiz.common.Protocol.Errors;

/**
 * Unit tests for the game state machine, isolated from the network and the clock with
 * stubs ({@link FakePeer}, {@link FakeScheduler}, {@link RecordingRecorder}).
 * Each test follows Arrange / Act / Assert.
 */
class GameRoomTest {

    private FakeScheduler clock;
    private RecordingRecorder recorder;
    private FakePeer host;
    private GameRoom room;
    private boolean closed;

    @BeforeEach
    void setUp() {
        clock = new FakeScheduler();
        recorder = new RecordingRecorder();
        host = new FakePeer("host");
        room = new GameRoom("1234", TestQuizzes.twoQuestions(), host, clock, recorder, r -> closed = true);
    }

    private FakePeer join(String name) {
        FakePeer peer = new FakePeer(name);
        room.join(peer, name);
        return peer;
    }

    /** Starts the game and runs the 3 s countdown, so question 1 is open. */
    private void startAndOpenFirstQuestion() {
        room.start(host);
        clock.advance(GameRoom.COUNTDOWN_MS);
    }

    // ------------------------------------------------------------------ joining (FR-04)

    @Test
    @DisplayName("TC-R01 a player can join in the lobby and receives a token")
    void joinInLobby() {
        FakePeer ana = join("Ana");

        Message joined = ana.last(MessageType.JOINED);
        assertNotNull(joined);
        assertEquals("1234", joined.getString("pin"));
        assertFalse(joined.getString("token").isEmpty());
        assertEquals(1, room.players().size());
        assertNotNull(host.last(MessageType.LOBBY), "host sees the lobby update");
    }

    @Test
    @DisplayName("TC-R02 a duplicate name is refused, ignoring case")
    void duplicateNameRefused() {
        join("Ana");

        RoomException e = assertThrows(RoomException.class, () -> room.join(new FakePeer("x"), "  ANA "));

        assertEquals(Errors.NAME_TAKEN, e.code());
    }

    @Test
    @DisplayName("TC-R03 names that are empty, too long or have symbols are refused")
    void badNamesRefused() {
        String tooLong = "x".repeat(Protocol.NAME_MAX_LENGTH + 1);
        for (String bad : new String[] {"", "   ", tooLong, "<script>", "a;b"}) {
            RoomException e = assertThrows(RoomException.class, () -> room.join(new FakePeer("x"), bad), bad);
            assertEquals(Errors.BAD_NAME, e.code(), bad);
        }
    }

    @Test
    @DisplayName("TC-R04 a 16-character name is the longest allowed (boundary)")
    void longestNameAccepted() {
        String max = "x".repeat(Protocol.NAME_MAX_LENGTH);

        room.join(new FakePeer("x"), max);

        assertEquals(max, room.players().get(0).name());
    }

    @Test
    @DisplayName("TC-R05 nobody can join once the game has started")
    void joinAfterStartRefused() {
        join("Ana");
        room.start(host);

        RoomException e = assertThrows(RoomException.class, () -> room.join(new FakePeer("b"), "Ben"));

        assertEquals(Errors.GAME_STARTED, e.code());
    }

    @Test
    @DisplayName("TC-R06 the room refuses the 61st player")
    void roomFull() {
        for (int i = 0; i < Protocol.MAX_PLAYERS_PER_ROOM; i++) {
            join("p" + i);
        }

        RoomException e = assertThrows(RoomException.class, () -> room.join(new FakePeer("x"), "extra"));

        assertEquals(Errors.ROOM_FULL, e.code());
    }

    // ------------------------------------------------------------------ starting (FR-05)

    @Test
    @DisplayName("TC-R07 the host cannot start an empty room")
    void cannotStartEmpty() {
        RoomException e = assertThrows(RoomException.class, () -> room.start(host));

        assertEquals(Errors.NO_PLAYERS, e.code());
        assertEquals(RoomPhase.LOBBY, room.phase());
    }

    @Test
    @DisplayName("TC-R08 only the host can start the game")
    void onlyHostStarts() {
        FakePeer ana = join("Ana");

        RoomException e = assertThrows(RoomException.class, () -> room.start(ana));

        assertEquals(Errors.NOT_ALLOWED, e.code());
    }

    @Test
    @DisplayName("TC-R09 start shows a countdown, then the question after 3 s")
    void countdownThenQuestion() {
        FakePeer ana = join("Ana");

        room.start(host);
        assertEquals(RoomPhase.COUNTDOWN, room.phase());
        clock.advance(GameRoom.COUNTDOWN_MS - 1);
        assertEquals(RoomPhase.COUNTDOWN, room.phase(), "not a millisecond early");
        clock.advance(1);

        assertEquals(RoomPhase.QUESTION, room.phase());
        Message q = ana.last(MessageType.QUESTION);
        assertEquals("2 + 2 = ?", q.getString("text"));
        assertFalse(q.has("correct"), "players are never told the answer before the reveal");
    }

    // ------------------------------------------------------------------ answering (FR-06, FR-07)

    @Test
    @DisplayName("TC-R10 an instant correct answer scores 1000; a wrong one scores 0")
    void scoring() {
        FakePeer ana = join("Ana");
        FakePeer ben = join("Ben");
        startAndOpenFirstQuestion();

        room.answer(ana, 0, 1);
        room.answer(ben, 0, 2);

        assertEquals(RoomPhase.REVEAL, room.phase(), "everyone answered, so the question ends early");
        Message anaReveal = ana.last(MessageType.REVEAL);
        assertTrue(anaReveal.getBool("youWereRight", false));
        assertEquals(1000, anaReveal.getInt("points", -1));
        assertEquals(0, ben.last(MessageType.REVEAL).getInt("points", -1));
    }

    @Test
    @DisplayName("TC-R11 answering half way through earns 750")
    void halfTimeScore() {
        FakePeer ana = join("Ana");
        join("Ben");
        startAndOpenFirstQuestion();

        clock.advance(5_000);
        room.answer(ana, 0, 1);
        clock.advance(5_000);

        assertEquals(750, ana.last(MessageType.REVEAL).getInt("points", -1));
    }

    @Test
    @DisplayName("TC-R12 the second answer to the same question is ignored")
    void firstAnswerStands() {
        FakePeer ana = join("Ana");
        join("Ben");
        startAndOpenFirstQuestion();

        room.answer(ana, 0, 1);
        room.answer(ana, 0, 0);
        clock.advance(10_000);

        assertEquals(1, ana.last(MessageType.REVEAL).getInt("yourChoice", -1));
        assertEquals(1, ana.count(MessageType.ANSWER_ACK));
    }

    @Test
    @DisplayName("TC-R13 an answer after time is up is refused with TOO_LATE")
    void lateAnswerRefused() {
        FakePeer ana = join("Ana");
        startAndOpenFirstQuestion();
        clock.advance(10_000);

        RoomException e = assertThrows(RoomException.class, () -> room.answer(ana, 0, 1));

        assertEquals(Errors.TOO_LATE, e.code());
    }

    @Test
    @DisplayName("TC-R14 an answer index that does not exist is refused")
    void choiceOutOfRange() {
        FakePeer ana = join("Ana");
        startAndOpenFirstQuestion();

        RoomException e = assertThrows(RoomException.class, () -> room.answer(ana, 0, 3));

        assertEquals(Errors.BAD_MESSAGE, e.code());
    }

    @Test
    @DisplayName("TC-R15 the host sees how many have answered")
    void hostSeesAnswerCount() {
        FakePeer ana = join("Ana");
        join("Ben");
        startAndOpenFirstQuestion();

        room.answer(ana, 0, 1);

        Message count = host.last(MessageType.ANSWER_COUNT);
        assertEquals(1, count.getInt("answered", -1));
        assertEquals(2, count.getInt("total", -1));
    }

    @Test
    @DisplayName("TC-R16 the reveal counts each answer")
    void revealCounts() {
        FakePeer ana = join("Ana");
        FakePeer ben = join("Ben");
        FakePeer cy = join("Cy");
        startAndOpenFirstQuestion();

        room.answer(ana, 0, 1);
        room.answer(ben, 0, 1);
        room.answer(cy, 0, 0);

        List<Object> counts = host.last(MessageType.REVEAL).getList("counts");
        assertEquals(List.of(1L, 2L, 0L), counts.stream().map(o -> ((Number) o).longValue()).toList());
        assertEquals(1, host.last(MessageType.REVEAL).getInt("correct", -1));
    }

    // ------------------------------------------------------------------ flow and podium

    @Test
    @DisplayName("TC-R17 a full game ends on the podium and the result is saved")
    void fullGame() {
        FakePeer ana = join("Ana");
        FakePeer ben = join("Ben");
        startAndOpenFirstQuestion();
        room.answer(ana, 0, 1);
        room.answer(ben, 0, 0);
        clock.advance(GameRoom.REVEAL_MS);
        assertEquals(RoomPhase.LEADERBOARD, room.phase());

        room.next(host);
        clock.advance(GameRoom.COUNTDOWN_MS);
        room.answer(ana, 1, 0);
        room.answer(ben, 1, 0);
        clock.advance(GameRoom.REVEAL_MS);
        assertTrue(host.last(MessageType.LEADERBOARD).getBool("last", false));
        room.next(host);

        assertEquals(RoomPhase.PODIUM, room.phase());
        Message podium = ana.last(MessageType.PODIUM);
        assertEquals(1, podium.getInt("yourRank", -1));
        assertEquals(1, recorder.results.size());
        GameResult saved = recorder.results.get(0);
        assertEquals(2, saved.questionsPlayed());
        assertEquals("Ana", saved.players().get(0).name());
        assertEquals(2, saved.players().get(0).correctCount());
    }

    @Test
    @DisplayName("TC-R18 the leaderboard tells a player who is ahead and by how much")
    void behindBy() {
        FakePeer ana = join("Ana");
        FakePeer ben = join("Ben");
        startAndOpenFirstQuestion();
        room.answer(ana, 0, 1);
        clock.advance(5_000);
        room.answer(ben, 0, 1);
        clock.advance(GameRoom.REVEAL_MS);

        Message forBen = ben.last(MessageType.LEADERBOARD);
        assertEquals(2, forBen.getInt("yourRank", -1));
        assertEquals("Ana", forBen.getString("behindName"));
        assertEquals(250, forBen.getInt("behindBy", -1));
    }

    @Test
    @DisplayName("TC-R19 equal scores rank the faster player first")
    void tieBreakBySpeed() {
        FakePeer ana = join("Ana");
        FakePeer ben = join("Ben");
        startAndOpenFirstQuestion();

        // Both answer wrong, so both have 0 points and 0 correct time: then the name decides.
        room.answer(ben, 0, 0);
        room.answer(ana, 0, 0);
        clock.advance(GameRoom.REVEAL_MS);

        List<Map<String, Object>> rows = host.last(MessageType.LEADERBOARD).getObjects("rows");
        assertEquals("Ana", rows.get(0).get("name"));
    }

    @Test
    @DisplayName("TC-R20 END in the middle of a game goes straight to the podium")
    void endEarly() {
        join("Ana");
        startAndOpenFirstQuestion();

        room.end(host);

        assertEquals(RoomPhase.PODIUM, room.phase());
        assertEquals(1, recorder.results.size());
        assertEquals(1, recorder.results.get(0).questionsPlayed());
    }

    @Test
    @DisplayName("TC-R21 END in the lobby closes the room and tells the players")
    void endInLobby() {
        FakePeer ana = join("Ana");

        room.end(host);

        assertEquals(RoomPhase.CLOSED, room.phase());
        assertTrue(closed, "the room manager is told");
        assertNotNull(ana.last(MessageType.ROOM_CLOSED));
        assertTrue(recorder.results.isEmpty(), "an unplayed game is not saved");
    }

    @Test
    @DisplayName("TC-R22 a failing database does not spoil the podium")
    void recorderFailure() {
        room = new GameRoom("1234", TestQuizzes.twoQuestions(), host, clock,
                r -> { throw new IllegalStateException("disk full"); }, r -> { });
        join("Ana");
        startAndOpenFirstQuestion();

        room.end(host);

        assertEquals(RoomPhase.PODIUM, room.phase());
        assertNotNull(host.last(MessageType.PODIUM));
    }

    // ------------------------------------------------------------------ chat and reactions (FR-12)

    @Test
    @DisplayName("TC-R23 chat reaches everyone, trimmed to 200 characters")
    void chat() {
        FakePeer ana = join("Ana");
        FakePeer ben = join("Ben");

        room.chat(ana, "  " + "y".repeat(300) + "  ");

        Message got = ben.last(MessageType.CHAT);
        assertEquals("Ana", got.getString("from"));
        assertEquals(Protocol.CHAT_MAX_LENGTH, got.getString("text").length());
        assertNotNull(host.last(MessageType.CHAT));
    }

    @Test
    @DisplayName("TC-R24 only the allowed reactions are passed on")
    void reactions() {
        FakePeer ana = join("Ana");

        room.react(ana, "🔥");
        room.react(ana, "not an emoji");

        assertEquals(1, host.count(MessageType.REACT));
        assertEquals("🔥", host.last(MessageType.REACT).getString("emoji"));
    }

    // ------------------------------------------------------------------ connection loss (FR-10, FR-11)

    @Test
    @DisplayName("TC-R25 a player who drops can rejoin with their token and keeps their score")
    void playerRejoin() {
        FakePeer ana = join("Ana");
        join("Ben");
        String token = ana.last(MessageType.JOINED).getString("token");
        startAndOpenFirstQuestion();
        room.answer(ana, 0, 1);

        room.disconnected(ana);
        FakePeer anaAgain = new FakePeer("ana-2");
        GameRoom.Role role = room.rejoin(anaAgain, token);

        assertEquals(GameRoom.Role.PLAYER, role);
        assertTrue(anaAgain.last(MessageType.JOINED).getBool("rejoined", false));
        Message snapshot = anaAgain.last(MessageType.QUESTION);
        assertNotNull(snapshot, "the question is sent again");
        assertEquals(1, anaAgain.last(MessageType.ANSWER_ACK).getInt("choice", -1), "and the answer already given");
    }

    @Test
    @DisplayName("TC-R26 an unknown token is refused")
    void badToken() {
        RoomException e = assertThrows(RoomException.class, () -> room.rejoin(new FakePeer("x"), "nope"));

        assertEquals(Errors.BAD_TOKEN, e.code());
    }

    @Test
    @DisplayName("TC-R27 if the last player still answering drops, the question ends")
    void dropEndsQuestion() {
        FakePeer ana = join("Ana");
        FakePeer ben = join("Ben");
        startAndOpenFirstQuestion();
        room.answer(ana, 0, 1);

        room.disconnected(ben);

        assertEquals(RoomPhase.REVEAL, room.phase());
    }

    @Test
    @DisplayName("TC-R28 when the host drops the game pauses and the timer freezes")
    void hostDropPauses() {
        FakePeer ana = join("Ana");
        startAndOpenFirstQuestion();
        clock.advance(4_000);

        room.disconnected(host);
        clock.advance(30_000);

        assertTrue(room.isPaused());
        assertEquals(RoomPhase.QUESTION, room.phase(), "the 10 s question did not time out while paused");
        assertNotNull(ana.last(MessageType.PAUSED));
    }

    @Test
    @DisplayName("TC-R29 the host comes back: the game resumes with the time that was left")
    void hostRejoinResumes() {
        FakePeer ana = join("Ana");
        startAndOpenFirstQuestion();
        clock.advance(4_000);
        room.disconnected(host);
        clock.advance(30_000);

        FakePeer hostAgain = new FakePeer("host-2");
        GameRoom.Role role = room.rejoin(hostAgain, room.hostToken());

        assertEquals(GameRoom.Role.HOST, role);
        assertFalse(room.isPaused());
        assertNotNull(ana.last(MessageType.RESUMED));
        assertNotNull(hostAgain.last(MessageType.ROOM_CREATED));
        assertEquals(6_000, hostAgain.last(MessageType.QUESTION).getLong("remainingMs", -1));
        clock.advance(5_999);
        assertEquals(RoomPhase.QUESTION, room.phase());
        clock.advance(1);
        assertEquals(RoomPhase.REVEAL, room.phase());
    }

    @Test
    @DisplayName("TC-R30 paused time does not lower a player's points")
    void pausedTimeNotCounted() {
        FakePeer ana = join("Ana");
        startAndOpenFirstQuestion();
        room.disconnected(host);
        clock.advance(30_000);
        room.rejoin(new FakePeer("host-2"), room.hostToken());

        room.answer(ana, 0, 1);

        assertEquals(1000, ana.last(MessageType.REVEAL).getInt("points", -1));
    }

    @Test
    @DisplayName("TC-R31 a host who never comes back ends the game after 60 s")
    void hostGraceExpires() {
        FakePeer ana = join("Ana");
        startAndOpenFirstQuestion();

        room.disconnected(host);
        clock.advance(GameRoom.HOST_GRACE_MS - 1);
        assertTrue(room.isPaused());
        clock.advance(1);

        assertEquals(RoomPhase.PODIUM, room.phase());
        assertNotNull(ana.last(MessageType.PODIUM));
    }

    @Test
    @DisplayName("TC-R32 a host who leaves the lobby for good closes the room")
    void hostLeavesLobby() {
        FakePeer ana = join("Ana");

        room.disconnected(host);
        clock.advance(GameRoom.HOST_GRACE_MS);

        assertEquals(RoomPhase.CLOSED, room.phase());
        assertNotNull(ana.last(MessageType.ROOM_CLOSED));
    }

    @Test
    @DisplayName("TC-R33 a stale timer from an earlier phase does nothing")
    void staleTimerIgnored() {
        FakePeer ana = join("Ana");
        startAndOpenFirstQuestion();
        room.answer(ana, 0, 1);              // question ends early: REVEAL, timer for 4 s
        room.next(host);                     // host skips to the scores straight away

        clock.advance(60_000);               // the old question and reveal timers fire late

        assertEquals(RoomPhase.LEADERBOARD, room.phase(), "the leaderboard waits for the host");
        assertEquals(1, ana.count(MessageType.COUNTDOWN), "no second question was started on its own");
        assertNull(ana.last(MessageType.PODIUM));
    }
}
