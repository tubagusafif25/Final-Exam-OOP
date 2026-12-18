package duelchat.client;

import duelchat.common.Message;
import duelchat.common.MessageType;

import javax.imageio.ImageIO;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import java.awt.Point;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Drives the real GUI against the real server and saves screenshots for the
 * report: login window, lobby, incoming invitation and a match in progress.
 *
 * <pre>java duelchat.client.ScreenshotDemo [host] [port]</pre>
 */
public final class ScreenshotDemo {

    private static final int STEP_MS = 700;

    private ScreenshotDemo() {
    }

    public static void main(String[] args) throws Exception {
        String host = args.length >= 1 ? args[0] : "127.0.0.1";
        int port = args.length >= 2 ? Integer.parseInt(args[1]) : 50252;

        Files.createDirectories(Paths.get("evidence"));

        // 1. Login window, exactly as a first-time user sees it.
        LoginFrame login = new LoginFrame(host, port);
        SwingUtilities.invokeAndWait(() -> login.setVisible(true));
        pause();
        capture(login, "evidence/gui-01-login.png");

        // 2. Two authenticated lobbies.
        Session alice = openLobby(host, port, "alice", "secret123", new Point(10, 10));
        Session bob = openLobby(host, port, "bob", "secret123", new Point(10, 10));
        SwingUtilities.invokeAndWait(login::dispose);
        pause();
        capture(alice.frame, "evidence/gui-02-lobby.png");

        // 3. Incoming invitation (inline accept/decline banner).
        alice.connection.sendQuietly(new Message(MessageType.INVITE, "bob"));
        pause();
        capture(bob.frame, "evidence/gui-03-invitation.png");

        // 4. Start the match and play a few moves.
        bob.connection.sendQuietly(new Message(MessageType.ACCEPT, "alice"));
        pause();
        alice.connection.sendQuietly(new Message(MessageType.MOVE, "0", "0"));
        pause();
        bob.connection.sendQuietly(new Message(MessageType.MOVE, "1", "0"));
        pause();
        alice.connection.sendQuietly(new Message(MessageType.MOVE, "0", "1"));
        pause();
        capture(alice.frame, "evidence/gui-04-game.png");
        capture(bob.frame, "evidence/gui-05-game-opponent.png");

        // 5. Leave the table and shut down cleanly.
        alice.connection.sendQuietly(new Message(MessageType.FORFEIT));
        pause();
        alice.connection.sendQuietly(new Message(MessageType.LEAVE_GAME));
        bob.connection.sendQuietly(new Message(MessageType.LEAVE_GAME));
        pause();

        alice.connection.close();
        bob.connection.close();
        SwingUtilities.invokeAndWait(() -> {
            alice.frame.dispose();
            bob.frame.dispose();
        });
        System.out.println("Screenshots written to evidence\\");
        System.exit(0);
    }

    // -- helpers ------------------------------------------------------------

    private static final class Session {
        final JFrame frame;
        final ClientConnection connection;

        Session(JFrame frame, ClientConnection connection) {
            this.frame = frame;
            this.connection = connection;
        }
    }

    private static Session openLobby(String host, int port, String user, String password,
                                     Point location) throws Exception {
        ClientConnection connection = new ClientConnection(host, port);
        Queue<Message> inbox = new ConcurrentLinkedQueue<>();
        connection.setListener(new ClientConnection.Listener() {
            @Override
            public void onMessage(Message message) {
                inbox.add(message);
            }

            @Override
            public void onClosed(String reason) {
                inbox.add(new Message(MessageType.SERVER_STOP, reason));
            }
        });

        connection.sendQuietly(new Message(MessageType.LOGIN, user, password));
        Message reply = await(inbox, 5000);
        if (reply.type() == MessageType.ERR) {
            connection.sendQuietly(new Message(MessageType.REGISTER, user, password));
            reply = await(inbox, 5000);
        }
        if (reply.type() != MessageType.OK) {
            throw new IllegalStateException("Could not authenticate " + user + ": " + reply);
        }

        Session[] holder = new Session[1];
        SwingUtilities.invokeAndWait(() -> {
            LobbyFrame frame = new LobbyFrame(connection, user, host + ":" + port);
            frame.setLocation(location);
            frame.setVisible(true);
            holder[0] = new Session(frame, connection);
        });
        return holder[0];
    }

    private static Message await(Queue<Message> inbox, long timeout) throws Exception {
        long deadline = System.currentTimeMillis() + timeout;
        while (System.currentTimeMillis() < deadline) {
            Message m = inbox.poll();
            if (m != null) {
                return m;
            }
            Thread.sleep(20);
        }
        throw new AssertionError("timed out waiting for the authentication reply");
    }

    /**
     * Renders the frame into a BufferedImage instead of grabbing the screen.
     *
     * <p>Screen capture was tried first and proved unreliable: it raced with
     * whatever else the user had in the foreground and, because the JVM is
     * DPI-aware at 125%, {@link Robot} returned device pixels for a
     * user-space rectangle and cropped ~17% off every shot. Painting the
     * component tree directly is deterministic and resolution independent.</p>
     */
    private static void capture(JFrame frame, String path) throws Exception {
        BufferedImage[] holder = new BufferedImage[1];
        SwingUtilities.invokeAndWait(() -> {
            java.awt.Insets insets = frame.getInsets();
            int width = Math.max(1, frame.getWidth() - insets.left - insets.right);
            int height = Math.max(1, frame.getHeight() - insets.top - insets.bottom);
            BufferedImage image = new BufferedImage(width, height,
                    BufferedImage.TYPE_INT_RGB);
            java.awt.Graphics2D g = image.createGraphics();
            g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING,
                    java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setColor(frame.getContentPane().getBackground());
            g.fillRect(0, 0, width, height);
            g.translate(-insets.left, -insets.top);
            frame.paint(g);          // paints the whole component tree
            g.dispose();
            holder[0] = image;
        });
        ImageIO.write(holder[0], "png", Paths.get(path).toFile());
        System.out.println("saved " + path + "  " + holder[0].getWidth() + "x"
                + holder[0].getHeight());
    }

    private static void pause() throws InterruptedException {
        Thread.sleep(STEP_MS);
    }
}
