package livequiz.client;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.prefs.Preferences;

import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;

import livequiz.client.net.ServerConnection;
import livequiz.client.net.ServerConnection.Status;
import livequiz.client.screens.HomeScreen;
import livequiz.client.screens.HostRoomScreen;
import livequiz.client.screens.PlayerRoomScreen;
import livequiz.client.ui.OverlayLayer;
import livequiz.client.ui.RoundedPanel;
import livequiz.client.ui.Theme;
import livequiz.client.ui.Ui;
import livequiz.common.Message;
import livequiz.common.MessageType;
import livequiz.common.Protocol;

/**
 * The client window. It owns the connection, shows one {@link Screen} at a time,
 * routes server messages to it, and shows the connection banner when the
 * server goes away (FR-10: "server down → the client knows").
 */
public final class App {

    private static final int RECENT_MAX = 5;

    private final JFrame frame = new JFrame("liveQuiz");
    private final JPanel holder = new JPanel(new BorderLayout());
    private final OverlayLayer overlay = new OverlayLayer();
    private final ConnectionBanner banner = new ConnectionBanner();
    private final ServerConnection connection = new ServerConnection(SwingUtilities::invokeLater);
    private final Preferences prefs = Preferences.userNodeForPackage(App.class);
    private Screen current;
    private Status lastStatus = Status.DISCONNECTED;

    public App() {
        frame.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                quit();
            }
        });
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(Theme.BACKGROUND);
        root.add(banner, BorderLayout.NORTH);
        root.add(holder, BorderLayout.CENTER);
        frame.setContentPane(root);
        frame.setGlassPane(overlay);
        frame.setMinimumSize(new Dimension(960, 660));
        frame.setSize(new Dimension(1200, 800));
        frame.setLocationRelativeTo(null);

        connection.addListener(new ServerConnection.Listener() {
            @Override
            public void onMessage(Message message) {
                route(message);
            }

            @Override
            public void onStatus(Status status, String detail) {
                statusChanged(status, detail);
            }
        });
        show(new HomeScreen(this));
        frame.setVisible(true);
    }

    public JFrame frame() {
        return frame;
    }

    public ServerConnection connection() {
        return connection;
    }

    public Preferences prefs() {
        return prefs;
    }

    // ================================================================ navigation

    public void show(Screen next) {
        if (current != null) {
            current.onHidden();
        }
        current = next;
        holder.removeAll();
        holder.add(next, BorderLayout.CENTER);
        holder.revalidate();
        holder.repaint();
        JButton def = next.defaultButton();
        frame.getRootPane().setDefaultButton(def);
        next.onShown();
    }

    public Screen current() {
        return current;
    }

    /** Leaves any game and goes back to the start. */
    public void goHome() {
        connection.clearSession();
        show(new HomeScreen(this));
    }

    public void toast(String text) {
        overlay.toast(text, false);
    }

    public void error(String text) {
        overlay.toast(text, true);
    }

    public void send(Message message) {
        connection.send(message);
    }

    /**
     * Connects in the background (connecting can take seconds and must not freeze the
     * window), then runs {@code then} on the event thread, or {@code failed} with a
     * plain-language reason.
     */
    public void connect(String host, int port, String role, Runnable then, Consumer<String> failed) {
        Thread worker = new Thread(() -> {
            try {
                connection.connect(host, port, role);
                rememberServer(host, port);
                SwingUtilities.invokeLater(then);
            } catch (java.net.UnknownHostException e) {
                SwingUtilities.invokeLater(() -> failed.accept("Unknown address \"" + host + "\". Check the spelling."));
            } catch (java.net.SocketTimeoutException e) {
                SwingUtilities.invokeLater(() -> failed.accept("No answer from " + host + ":" + port
                        + ". Is the server on the same network?"));
            } catch (java.io.IOException e) {
                SwingUtilities.invokeLater(() -> failed.accept("Can't reach a liveQuiz server at " + host + ":" + port
                        + ". Is it running?"));
            }
        }, "connect");
        worker.setDaemon(true);
        worker.start();
    }

    // ================================================================ saved servers and name

    public String serverHost() {
        return prefs.get("host", "localhost");
    }

    public int serverPort() {
        return prefs.getInt("port", Protocol.DEFAULT_TCP_PORT);
    }

    public void chooseServer(String host, int port) {
        prefs.put("host", host);
        prefs.putInt("port", port);
    }

    public List<String> recentServers() {
        List<String> list = new ArrayList<>();
        for (String s : prefs.get("recent", "").split(",")) {
            if (!s.isBlank()) {
                list.add(s);
            }
        }
        return list;
    }

    private void rememberServer(String host, int port) {
        Set<String> list = new LinkedHashSet<>();
        list.add(host + ":" + port);
        list.addAll(recentServers());
        prefs.put("recent", String.join(",", list.stream().limit(RECENT_MAX).toList()));
    }

    // ================================================================ routing

    private void route(Message m) {
        switch (m.type()) {
            case ERROR -> {
                String code = m.getString("code", "");
                String text = m.getString("message", "Something went wrong.");
                if ("REJOIN".equals(m.getString("re", ""))) {
                    // We came back, but the game is gone (server restarted, or it ended meanwhile).
                    goHome();
                    error("Could not get back into the game: " + text);
                    return;
                }
                if (current == null || !current.onError(code, text, m.getString("re", ""))) {
                    error(text);
                }
            }
            case ROOM_CLOSED -> {
                if (current instanceof HostRoomScreen || current instanceof PlayerRoomScreen) {
                    String reason = m.getString("reason", "The game was closed.");
                    goHome();
                    toast(reason);
                }
            }
            case REACT -> overlay.reaction(m.getString("emoji", ""), m.getString("from", ""));
            case ROOM_CREATED -> {
                connection.setSession(m.getString("pin", ""), m.getString("hostToken", ""));
                if (!(current instanceof HostRoomScreen)) {
                    show(new HostRoomScreen(this));
                }
                current.onMessage(m);
            }
            case JOINED -> {
                connection.setSession(m.getString("pin", ""), m.getString("token", ""));
                if (!(current instanceof PlayerRoomScreen)) {
                    show(new PlayerRoomScreen(this));
                }
                current.onMessage(m);
            }
            default -> {
                if (current != null) {
                    current.onMessage(m);
                }
            }
        }
    }

    private void statusChanged(Status status, String detail) {
        Status before = lastStatus;
        lastStatus = status;
        switch (status) {
            case RECONNECTING -> banner.reconnecting(detail);
            case LOST -> banner.lost(detail);
            case CONNECTED -> {
                banner.hideBanner();
                if (before == Status.RECONNECTING || before == Status.LOST) {
                    toast("Back online.");
                }
            }
            default -> banner.hideBanner();
        }
        if (current != null) {
            current.onStatus(status, detail);
        }
    }

    private void retry() {
        banner.reconnecting("Trying again…");
        connect(connection.host(), connection.port(), current instanceof PlayerRoomScreen ? "player" : "host",
                () -> { }, reason -> banner.lost(reason));
    }

    public void quit() {
        if (current != null && current.isInGame()) {
            int answer = JOptionPane.showConfirmDialog(frame,
                    "You are in a game. Leave it and close liveQuiz?", "Close liveQuiz",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
            if (answer != JOptionPane.OK_OPTION) {
                return;
            }
        }
        if (current != null) {
            current.onHidden();
        }
        connection.shutdown();
        frame.dispose();
        System.exit(0);
    }

    // ================================================================ connection banner

    /** The bar across the top while the connection is down: what happened, and what to do. */
    private final class ConnectionBanner extends RoundedPanel {
        private static final long serialVersionUID = 1L;
        private final JLabel text = Ui.label(" ", Theme.semibold(Theme.SMALL), Theme.WARNING_INK);
        private final JButton retryButton = Ui.secondary("Try again", e -> retry());
        private final JButton leaveButton = Ui.ghost("Disconnect", e -> {
            connection.disconnect();
            goHome();
        });

        ConnectionBanner() {
            super(new BorderLayout(12, 0), Theme.WARNING_BG, Theme.WARNING_BG, 0);
            setBorder(Ui.pad(8, 20, 8, 20));
            add(text, BorderLayout.CENTER);
            add(Ui.rowRight(8, retryButton, leaveButton), BorderLayout.EAST);
            setVisible(false);
        }

        void reconnecting(String detail) {
            text.setText("\u26A0  Connection to the server lost. Reconnecting…  " + detail);
            retryButton.setVisible(false);
            leaveButton.setVisible(true);
            setVisible(true);
        }

        void lost(String detail) {
            text.setText("\u26A0  The server is not responding. " + detail);
            retryButton.setVisible(true);
            leaveButton.setVisible(true);
            setVisible(true);
        }

        void hideBanner() {
            setVisible(false);
        }
    }

    /** Sends a message type with no fields. */
    public void send(MessageType type) {
        connection.send(Message.of(type));
    }
}
