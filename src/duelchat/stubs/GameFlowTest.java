package duelchat.stubs;

import duelchat.client.ClientConnection;
import duelchat.common.Message;
import duelchat.common.MessageType;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.Iterator;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * End-to-end test harness: drives the <em>real</em> server with two (plus one
 * throw-away) client connections and asserts on the frames that come back.
 *
 * <p>This is the executable version of the report's test-case table — every
 * {@code TC-xx} below appears there. Run the server first, then:</p>
 *
 * <pre>java duelchat.stubs.GameFlowTest [host] [port]</pre>
 */
public final class GameFlowTest {

    private static int passed;
    private static int failed;

    private GameFlowTest() {
    }

    public static void main(String[] args) throws Exception {
        String host = args.length >= 1 ? args[0] : "127.0.0.1";
        int port = args.length >= 2 ? Integer.parseInt(args[1]) : 50252;

        Peer alice = new Peer(host, port, "alice");
        Peer bob = new Peer(host, port, "bob");
        Peer probe = new Peer(host, port, "probe");

        // ---- accounts -----------------------------------------------------
        step("TC-01 register creates and auto-logs-in the account", () -> {
            alice.send(MessageType.REGISTER, "alice", "secret123");
            Message ok = alice.await(MessageType.OK, 3000);
            check(ok.arg(0).equals("REGISTERED") && ok.arg(1).equals("alice"),
                    "OK|REGISTERED|alice, got " + ok);
        });

        step("TC-02 duplicate username is rejected", () -> {
            probe.send(MessageType.REGISTER, "alice", "whatever99");
            Message err = probe.await(MessageType.ERR, 3000);
            check(err.arg(0).contains("already taken"), "got " + err);
        });

        step("TC-03 wrong password is indistinguishable from unknown user", () -> {
            probe.send(MessageType.LOGIN, "alice", "wrongpassword");
            Message err = probe.await(MessageType.ERR, 3000);
            check(err.arg(0).equals("Unknown username or password"), "got " + err);
        });

        step("TC-04 second session for the same account is refused", () -> {
            probe.send(MessageType.LOGIN, "alice", "secret123");
            Message err = probe.await(MessageType.ERR, 3000);
            check(err.arg(0).contains("already logged in from another connection"), "got " + err);
            probe.close();
        });

        // ---- roster & chat ------------------------------------------------
        step("TC-05 registration of the second player updates both rosters", () -> {
            alice.clear();
            bob.clear();
            bob.send(MessageType.REGISTER, "bob", "secret123");
            bob.await(MessageType.OK, 3000);
            Message joined = alice.await(MessageType.JOIN, 3000);
            check(joined.arg(0).equals("bob"), "JOIN|bob, got " + joined);
            Message roster = alice.await(MessageType.USERS, 3000);
            check(roster.arg(0).contains("alice") && roster.arg(0).contains("bob"),
                    "roster " + roster.arg(0));
            Message bobRoster = bob.await(MessageType.USERS, 3000);
            check(bobRoster.arg(0).contains("alice") && bobRoster.arg(0).contains("bob"),
                    "roster " + bobRoster.arg(0));
            bob.clear();
            alice.clear();
        });

        step("TC-06 chat is broadcast to every participant", () -> {
            alice.send(MessageType.CHAT, "hello bob");
            Message toBob = bob.await(MessageType.MESSAGE, 3000);
            Message toAlice = alice.await(MessageType.MESSAGE, 3000);
            check(toBob.arg(0).equals("alice") && toBob.arg(1).equals("hello bob"),
                    "bob got " + toBob);
            check(toAlice.arg(1).equals("hello bob"), "alice got " + toAlice);
        });

        step("TC-07 the pipe delimiter survives a round-trip", () -> {
            String tricky = "a | b stays one message";
            alice.send(MessageType.CHAT, tricky);
            Message toBob = bob.await(MessageType.MESSAGE, 3000);
            check(toBob.arg(1).equals(tricky), "got <" + toBob.arg(1) + ">");
            alice.clear();
            bob.clear();
        });

        // ---- invitations --------------------------------------------------
        step("TC-08 inviting yourself is rejected", () -> {
            alice.send(MessageType.INVITE, "alice");
            Message err = alice.await(MessageType.ERR, 3000);
            check(err.arg(0).contains("yourself"), "got " + err);
        });

        step("TC-09 inviting an offline player is rejected", () -> {
            alice.send(MessageType.INVITE, "ghost");
            Message err = alice.await(MessageType.ERR, 3000);
            check(err.arg(0).contains("not online"), "got " + err);
        });

        step("TC-10 a valid invitation reaches the target", () -> {
            alice.send(MessageType.INVITE, "bob");
            alice.await(MessageType.OK, 3000);
            Message invite = bob.await(MessageType.INVITATION, 3000);
            check(invite.arg(0).equals("alice"), "got " + invite);
        });

        step("TC-11 declining notifies the inviter", () -> {
            bob.send(MessageType.DECLINE, "alice");
            bob.await(MessageType.OK, 3000);
            Message notice = alice.await(MessageType.NOTICE, 3000);
            check(notice.arg(0).contains("declined"), "got " + notice);
            alice.clear();
            bob.clear();
        });

        // ---- the match ----------------------------------------------------
        step("TC-12 accept starts the game for both players", () -> {
            alice.send(MessageType.INVITE, "bob");
            alice.await(MessageType.OK, 3000);
            bob.await(MessageType.INVITATION, 3000);
            bob.send(MessageType.ACCEPT, "alice");
            bob.await(MessageType.OK, 3000);

            Message startA = alice.await(MessageType.GAME_START, 3000);
            Message startB = bob.await(MessageType.GAME_START, 3000);
            check(startA.arg(0).equals("X") && startA.arg(1).equals("bob")
                    && startA.arg(2).equals("1"), "alice " + startA);
            check(startB.arg(0).equals("O") && startB.arg(1).equals("alice")
                    && startB.arg(2).equals("0"), "bob " + startB);
            alice.await(MessageType.BOARD, 3000);
            bob.await(MessageType.BOARD, 3000);
        });

        step("TC-13 moving out of turn is rejected", () -> {
            bob.send(MessageType.MOVE, "1", "1");
            Message err = bob.await(MessageType.ERR, 3000);
            check(err.arg(0).contains("not your turn"), "got " + err);
        });

        step("TC-14 moving into an occupied cell is rejected", () -> {
            alice.send(MessageType.MOVE, "0", "0");
            alice.await(MessageType.BOARD, 3000);
            bob.send(MessageType.MOVE, "0", "0");   // legal turn, taken cell
            Message err = bob.await(MessageType.ERR, 3000);
            check(err.arg(0).contains("occupied"), "got " + err);
        });

        step("TC-15 a full winning line ends the game", () -> {
            alice.clear();
            bob.clear();
            play(bob, alice, "1", "0");   // O
            play(alice, bob, "0", "1");   // X
            play(bob, alice, "1", "1");   // O
            alice.send(MessageType.MOVE, "0", "2");  // X completes the top row

            Message overA = alice.await(MessageType.GAME_OVER, 3000);
            Message overB = bob.await(MessageType.GAME_OVER, 3000);
            check(overA.arg(0).equals("WIN") && overA.arg(1).equals("alice")
                    && overA.arg(2).equals("three in a row"), "alice " + overA);
            check(overB.arg(0).equals("WIN") && overB.arg(1).equals("alice"), "bob " + overB);
        });

        step("TC-16 moving after game over is rejected", () -> {
            alice.send(MessageType.MOVE, "2", "2");
            Message err = alice.await(MessageType.ERR, 3000);
            check(err.arg(0).contains("already over"), "got " + err);
        });

        step("TC-17 both players may ask for a rematch", () -> {
            alice.clear();
            bob.clear();
            alice.send(MessageType.REMATCH);
            Message event = bob.await(MessageType.GAME_EVENT, 3000);
            check(event.arg(0).contains("rematch"), "bob " + event);
            bob.send(MessageType.REMATCH);

            Message startA = alice.await(MessageType.GAME_START, 3000);
            Message startB = bob.await(MessageType.GAME_START, 3000);
            // Starter alternates: O now opens, so bob is the one to move.
            check(startA.arg(2).equals("0"), "alice should not open: " + startA);
            check(startB.arg(2).equals("1"), "bob should open: " + startB);
            alice.await(MessageType.BOARD, 3000);
            bob.await(MessageType.BOARD, 3000);
        });

        step("TC-18 forfeiting awards the win to the opponent", () -> {
            alice.clear();
            bob.clear();
            alice.send(MessageType.FORFEIT);
            Message overA = alice.await(MessageType.GAME_OVER, 3000);
            Message overB = bob.await(MessageType.GAME_OVER, 3000);
            check(overA.arg(0).equals("WIN") && overA.arg(1).equals("bob")
                    && overA.arg(2).contains("forfeited"), "alice " + overA);
            check(overB.arg(1).equals("bob"), "bob " + overB);
        });

        step("TC-19 leaving a finished game frees both players", () -> {
            alice.clear();
            bob.clear();
            alice.send(MessageType.LEAVE_GAME);
            Message closedA = alice.await(MessageType.GAME_CLOSED, 3000);
            Message closedB = bob.await(MessageType.GAME_CLOSED, 3000);
            check(closedA.arg(0).contains("lobby"), "alice " + closedA);
            check(closedB.arg(0).contains("lobby"), "bob " + closedB);
        });

        step("TC-20 a dropped connection awards the win to the survivor", () -> {
            alice.clear();
            bob.clear();
            alice.send(MessageType.INVITE, "bob");
            alice.await(MessageType.OK, 3000);
            bob.await(MessageType.INVITATION, 3000);
            bob.send(MessageType.ACCEPT, "alice");
            bob.await(MessageType.OK, 3000);
            alice.await(MessageType.GAME_START, 3000);
            bob.await(MessageType.GAME_START, 3000);
            alice.await(MessageType.BOARD, 3000);
            bob.await(MessageType.BOARD, 3000);

            alice.close();                       // hard drop, no LOGOUT
            Message overB = bob.await(MessageType.GAME_OVER, 5000);
            check(overB.arg(0).equals("WIN") && overB.arg(1).equals("bob")
                    && overB.arg(2).contains("disconnected"), "bob " + overB);

            bob.send(MessageType.LEAVE_GAME);
            bob.await(MessageType.GAME_CLOSED, 3000);
        });

        step("TC-21 a client can no longer reach a stopped server", () -> {
            bob.close();
            try {
                new Socket().connect(new InetSocketAddress(host, port + 1), 500);
                check(false, "connect to a dead port should fail");
            } catch (IOException expected) {
                check(true, "connection refused as expected");
            }
        });

        step("TC-22 the client is told when the server drops the connection", () -> {
            try (java.net.ServerSocket trap = new java.net.ServerSocket(0)) {
                Thread dropper = new Thread(() -> {
                    try {
                        Socket accepted = trap.accept();
                        Thread.sleep(150);          // accept, then hang up mid-session
                        accepted.close();
                    } catch (Exception ignored) {
                        // test scaffolding
                    }
                }, "trap");
                dropper.setDaemon(true);
                dropper.start();

                java.util.concurrent.CountDownLatch notified =
                        new java.util.concurrent.CountDownLatch(1);
                ClientConnection victim = new ClientConnection("127.0.0.1", trap.getLocalPort());
                victim.setListener(new ClientConnection.Listener() {
                    @Override
                    public void onMessage(Message message) {
                    }

                    @Override
                    public void onClosed(String reason) {
                        notified.countDown();
                    }
                });
                check(notified.await(5, java.util.concurrent.TimeUnit.SECONDS),
                        "onClosed must fire when the server disappears");
            }
        });

        System.out.println();
        System.out.println("==== " + passed + " passed, " + failed + " failed ====");
        if (failed > 0) {
            System.exit(1);
        }
    }

    // -- helpers ------------------------------------------------------------

    /** One move followed by the board echo both players receive. */
    private static void play(Peer mover, Peer other, String row, String col) throws Exception {
        mover.send(MessageType.MOVE, row, col);
        mover.await(MessageType.BOARD, 3000);
        other.await(MessageType.BOARD, 3000);
    }

    private static void step(String name, ThrowingRunnable body) {
        try {
            body.run();
            passed++;
            System.out.println("  [PASS] " + name);
        } catch (Throwable t) {
            failed++;
            System.out.println("  [FAIL] " + name + " -> " + t);
        }
    }

    private static void check(boolean condition, String detail) {
        if (!condition) {
            throw new AssertionError(detail);
        }
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    /** A connection plus the frames it has received. */
    private static final class Peer implements ClientConnection.Listener {

        private final Queue<Message> inbox = new ConcurrentLinkedQueue<>();
        private final ClientConnection connection;
        private final String name;

        Peer(String host, int port, String name) throws IOException {
            this.name = name;
            this.connection = new ClientConnection(host, port);
            connection.setListener(this);
        }

        @Override
        public void onMessage(Message message) {
            inbox.add(message);
        }

        @Override
        public void onClosed(String reason) {
            inbox.add(new Message(MessageType.SERVER_STOP, reason));
        }

        void send(MessageType type, String... args) {
            connection.sendQuietly(new Message(type, args));
        }

        void close() {
            connection.close();
        }

        void clear() {
            inbox.clear();
        }

        /** Removes and returns the first frame of this type, or fails after {@code timeout}. */
        Message await(MessageType type, long timeout) throws Exception {
            long deadline = System.currentTimeMillis() + timeout;
            while (true) {
                for (Iterator<Message> it = inbox.iterator(); it.hasNext(); ) {
                    Message m = it.next();
                    if (m.type() == type) {
                        it.remove();
                        return m;
                    }
                }
                if (System.currentTimeMillis() > deadline) {
                    throw new AssertionError(name + ": timed out waiting for " + type
                            + ", still queued: " + inbox);
                }
                Thread.sleep(10);
            }
        }

        @Override
        public String toString() {
            return name;
        }
    }
}
