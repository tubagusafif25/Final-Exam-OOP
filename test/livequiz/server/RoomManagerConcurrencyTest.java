package livequiz.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import livequiz.common.MessageType;
import livequiz.common.Protocol;
import livequiz.common.Protocol.Errors;

/**
 * Multithreaded tests: many threads hit the same room at the same instant, released
 * together by a latch, to look for lost updates and races in the synchronized room.
 */
class RoomManagerConcurrencyTest {

    private static final int THREADS = 32;

    private static <T> List<T> runTogether(int n, java.util.function.IntFunction<T> work) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CountDownLatch ready = new CountDownLatch(n);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<T>> futures = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            final int id = i;
            futures.add(pool.submit(() -> {
                ready.countDown();
                go.await();
                return work.apply(id);
            }));
        }
        ready.await();
        go.countDown();
        List<T> results = new ArrayList<>();
        for (Future<T> f : futures) {
            results.add(f.get(10, TimeUnit.SECONDS));
        }
        pool.shutdown();
        return results;
    }

    @RepeatedTest(5)
    @DisplayName("TC-M01 60 players joining at once all get in, with unique ids")
    void concurrentJoins() throws Exception {
        GameRoom room = new GameRoom("1111", TestQuizzes.twoQuestions(), new FakePeer("host"),
                new FakeScheduler(), GameRecorder.NONE, r -> { });

        runTogether(Protocol.MAX_PLAYERS_PER_ROOM, i -> room.join(new FakePeer("p" + i), "player" + i));

        assertEquals(Protocol.MAX_PLAYERS_PER_ROOM, room.players().size());
        Set<Integer> ids = new HashSet<>();
        room.players().forEach(p -> ids.add(p.id()));
        assertEquals(Protocol.MAX_PLAYERS_PER_ROOM, ids.size(), "no two players share an id");
    }

    @RepeatedTest(5)
    @DisplayName("TC-M02 32 threads racing for the same name: exactly one wins")
    void sameNameRace() throws Exception {
        GameRoom room = new GameRoom("1111", TestQuizzes.twoQuestions(), new FakePeer("host"),
                new FakeScheduler(), GameRecorder.NONE, r -> { });
        AtomicInteger refused = new AtomicInteger();

        runTogether(THREADS, i -> {
            try {
                room.join(new FakePeer("p" + i), "Sam");
            } catch (RoomException e) {
                assertEquals(Errors.NAME_TAKEN, e.code());
                refused.incrementAndGet();
            }
            return null;
        });

        assertEquals(1, room.players().size());
        assertEquals(THREADS - 1, refused.get());
    }

    @RepeatedTest(5)
    @DisplayName("TC-M03 players answering at the same moment are all counted once")
    void concurrentAnswers() throws Exception {
        FakeScheduler clock = new FakeScheduler();
        FakePeer host = new FakePeer("host");
        GameRoom room = new GameRoom("1111", TestQuizzes.twoQuestions(), host, clock, GameRecorder.NONE, r -> { });
        List<FakePeer> peers = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            FakePeer p = new FakePeer("p" + i);
            room.join(p, "p" + i);
            peers.add(p);
        }
        room.start(host);
        clock.advance(GameRoom.COUNTDOWN_MS);

        runTogether(THREADS, i -> {
            room.answer(peers.get(i), 0, i % 3);
            return null;
        });

        assertEquals(RoomPhase.REVEAL, room.phase(), "the last answer ended the question exactly once");
        assertEquals(1, host.count(MessageType.REVEAL));
        long counted = host.last(MessageType.REVEAL).getList("counts").stream()
                .mapToLong(o -> ((Number) o).longValue()).sum();
        assertEquals(THREADS, counted);
    }

    @Test
    @DisplayName("TC-M04 100 rooms opened at once all get different PINs")
    void uniquePins() throws Exception {
        RoomManager manager = new RoomManager(new FakeScheduler(), GameRecorder.NONE);
        ConcurrentLinkedQueue<String> pins = new ConcurrentLinkedQueue<>();

        runTogether(100, i -> pins.add(manager.create(TestQuizzes.twoQuestions(), new FakePeer("h" + i)).pin()));

        assertEquals(100, new HashSet<>(pins).size());
        assertEquals(100, manager.rooms().size());
        pins.forEach(pin -> assertTrue(pin.matches("\\d{4}"), pin));
    }
}
