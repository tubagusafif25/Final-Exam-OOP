package livequiz.client.screens;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.KeyboardFocusManager;
import java.awt.event.KeyEvent;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import javax.swing.AbstractAction;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import javax.swing.text.JTextComponent;

import livequiz.client.App;
import livequiz.client.Screen;
import livequiz.client.ui.AnswerTile;
import livequiz.client.ui.ChatPanel;
import livequiz.client.ui.CountdownNumber;
import livequiz.client.ui.Fmt;
import livequiz.client.ui.LeaderboardView;
import livequiz.client.ui.PodiumView;
import livequiz.client.ui.RevealBars;
import livequiz.client.ui.RoundedPanel;
import livequiz.client.ui.TextWrap;
import livequiz.client.ui.PaintedComponent;
import livequiz.client.ui.Theme;
import livequiz.client.ui.TimerRing;
import livequiz.client.ui.Ui;
import livequiz.client.ui.WidthTrackingPanel;
import livequiz.client.ui.WrapLayout;
import livequiz.common.Message;
import livequiz.common.MessageType;

/**
 * The host's big screen, meant for a projector: dark stage, large type. One
 * screen with a card per game phase; the server's messages decide which card
 * shows (the server is the source of truth, the screen only draws it).
 * Space moves the game on, so the host can run it from the keyboard.
 */
public final class HostRoomScreen extends Screen {

    private static final long serialVersionUID = 1L;
    private static final String LOBBY = "lobby";
    private static final String COUNTDOWN = "countdown";
    private static final String QUESTION = "question";
    private static final String SCORES = "scores";
    private static final String PODIUM = "podium";

    private final CardLayout cards = new CardLayout();
    private final JPanel stage = new JPanel(cards);
    private String card = LOBBY;

    // Top strip
    private final JLabel pinSmall = Ui.label(" ", Theme.bold(Theme.H3), Theme.ON_STAGE);
    private final JLabel quizTitle = Ui.label(" ", Theme.semibold(Theme.BODY), Theme.ON_STAGE_MUTED);
    private final JLabel playerCount = Ui.label(" ", Theme.semibold(Theme.BODY), Theme.ON_STAGE_MUTED);
    private final RoundedPanel pausedBanner = new RoundedPanel(new BorderLayout(), Theme.WARNING_BG, Theme.WARNING_BG, 0);
    private final JLabel pausedText = Ui.label(" ", Theme.semibold(Theme.BODY), Theme.WARNING_INK);

    // Lobby
    private final JLabel bigPin = Ui.label("----", Theme.bold(112f), Theme.ON_STAGE);
    private final JLabel joinAt = Ui.label(" ", Theme.semibold(Theme.H3), Theme.ON_STAGE_MUTED);
    private final JPanel chips = new WidthTrackingPanel(new WrapLayout(FlowLayout.CENTER, 10, 10));
    private final JLabel waiting = Ui.label("Waiting for players to join…", Theme.semibold(Theme.H3),
            Theme.ON_STAGE_MUTED);
    private final JButton start = Ui.primary("Start game", e -> app.send(MessageType.START));
    private final ChatPanel chat;

    // Countdown
    private final JLabel countdownTitle = Ui.label(" ", Theme.semibold(Theme.H3), Theme.ON_STAGE_MUTED);
    private final QuestionText countdownText = new QuestionText(Theme.ON_STAGE);
    private final CountdownNumber countdown = new CountdownNumber();

    // Question and reveal
    private final JLabel questionTitle = Ui.label(" ", Theme.semibold(Theme.H3), Theme.ON_STAGE_MUTED);
    private final QuestionText questionText = new QuestionText(Theme.INK);
    private final TimerRing timer = new TimerRing(140);
    private final JLabel answered = Ui.label("0", Theme.bold(64f), Theme.ON_STAGE);
    private final JLabel answeredLabel = Ui.label("answered", Theme.semibold(Theme.H3), Theme.ON_STAGE_MUTED);
    private final CardLayout middleCards = new CardLayout();
    private final JPanel middle = Ui.transparent(middleCards);
    private final RevealBars bars = new RevealBars();
    private final JPanel tiles = Ui.transparent(new GridLayout(2, 2, 14, 14));
    private final List<AnswerTile> tileList = new ArrayList<>();
    private final JButton questionNext = Ui.onStage("Skip question", e -> app.send(MessageType.NEXT));

    // Scores
    private final LeaderboardView leaderboard = new LeaderboardView();
    private final JLabel scoresTitle = Ui.label("Scoreboard", Theme.bold(Theme.H1), Theme.ON_STAGE);
    private final JButton scoresNext = Ui.primary("Next question", e -> app.send(MessageType.NEXT));

    // Podium
    private final PodiumView podium = new PodiumView();
    private final JLabel podiumTitle = Ui.label("Final results", Theme.bold(Theme.H1), Theme.ON_STAGE);

    public HostRoomScreen(App app) {
        super(app, new BorderLayout());
        setBackground(Theme.STAGE);
        chat = new ChatPanel(text -> app.send(Message.of(MessageType.CHAT).with("text", text)), null);

        add(topStrip(), BorderLayout.NORTH);
        stage.setOpaque(false);
        stage.add(lobbyCard(), LOBBY);
        stage.add(countdownCard(), COUNTDOWN);
        stage.add(questionCard(), QUESTION);
        stage.add(scoresCard(), SCORES);
        stage.add(podiumCard(), PODIUM);
        add(stage, BorderLayout.CENTER);
        bindKeys();
        refreshStart(0);
    }

    // ================================================================ layout

    private JComponent topStrip() {
        JPanel strip = Ui.transparent(new BorderLayout());
        JPanel bar = Ui.transparent(new BorderLayout());
        bar.setBorder(Ui.pad(14, 28, 14, 28));
        bar.add(Ui.row(16, pinSmall, quizTitle), BorderLayout.WEST);
        JButton end = Ui.onStage("End game", e -> endGame());
        bar.add(Ui.rowRight(16, playerCount, end), BorderLayout.EAST);
        strip.add(bar, BorderLayout.CENTER);
        pausedBanner.setBorder(Ui.pad(10, 28, 10, 28));
        pausedBanner.add(pausedText, BorderLayout.CENTER);
        pausedBanner.setVisible(false);
        strip.add(pausedBanner, BorderLayout.SOUTH);
        return strip;
    }

    private JComponent lobbyCard() {
        JPanel root = Ui.transparent(new BorderLayout(24, 0));
        root.setBorder(Ui.pad(8, 32, 28, 32));

        JPanel center = Ui.transparent(new BorderLayout(0, 16));
        joinAt.setHorizontalAlignment(SwingConstants.CENTER);
        JLabel pinLabel = Ui.label("Game PIN", Theme.semibold(Theme.H3), Theme.ON_STAGE_MUTED);
        pinLabel.setHorizontalAlignment(SwingConstants.CENTER);
        bigPin.setHorizontalAlignment(SwingConstants.CENTER);
        RoundedPanel pinCard = new RoundedPanel(new BorderLayout(0, 4), new Color(0x2C2E3B), new Color(0x2C2E3B),
                24);
        pinCard.setBorder(Ui.pad(18, 32, 18, 32));
        pinCard.add(joinAt, BorderLayout.NORTH);
        pinCard.add(bigPin, BorderLayout.CENTER);
        pinCard.add(pinLabel, BorderLayout.SOUTH);
        JPanel pinWrap = Ui.transparent(new FlowLayout(FlowLayout.CENTER));
        pinWrap.add(pinCard);
        center.add(pinWrap, BorderLayout.NORTH);

        JPanel players = Ui.transparent(new BorderLayout(0, 8));
        waiting.setHorizontalAlignment(SwingConstants.CENTER);
        players.add(waiting, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(chips);
        scroll.setBorder(null);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        players.add(scroll, BorderLayout.CENTER);
        center.add(players, BorderLayout.CENTER);

        start.setPreferredSize(new Dimension(260, 56));
        start.setFont(Theme.bold(20f));
        JPanel startRow = Ui.transparent(new FlowLayout(FlowLayout.CENTER));
        startRow.add(start);
        center.add(startRow, BorderLayout.SOUTH);

        root.add(center, BorderLayout.CENTER);
        root.add(chat, BorderLayout.EAST);
        return root;
    }

    private JComponent countdownCard() {
        JPanel root = Ui.transparent(new BorderLayout(0, 24));
        root.setBorder(Ui.pad(40, 60, 60, 60));
        countdownTitle.setHorizontalAlignment(SwingConstants.CENTER);
        root.add(countdownTitle, BorderLayout.NORTH);
        countdownText.setPreferredSize(new Dimension(800, 140));
        root.add(countdownText, BorderLayout.CENTER);
        JPanel numberRow = Ui.transparent(new FlowLayout(FlowLayout.CENTER));
        numberRow.add(countdown);
        root.add(numberRow, BorderLayout.SOUTH);
        return root;
    }

    private JComponent questionCard() {
        JPanel root = Ui.transparent(new BorderLayout(0, 18));
        root.setBorder(Ui.pad(4, 32, 24, 32));

        JPanel top = Ui.transparent(new BorderLayout(0, 10));
        JPanel titleRow = Ui.transparent(new BorderLayout());
        titleRow.add(questionTitle, BorderLayout.WEST);
        titleRow.add(questionNext, BorderLayout.EAST);
        top.add(titleRow, BorderLayout.NORTH);
        RoundedPanel textCard = new RoundedPanel(new BorderLayout(), Theme.SURFACE, Theme.SURFACE, 18);
        textCard.setBorder(Ui.pad(18, 28, 18, 28));
        questionText.setPreferredSize(new Dimension(800, 110));
        textCard.add(questionText, BorderLayout.CENTER);
        top.add(textCard, BorderLayout.CENTER);
        root.add(top, BorderLayout.NORTH);

        JPanel timing = Ui.transparent(new GridBagLayout());
        JPanel count = Ui.transparent(new GridLayout(2, 1));
        answered.setHorizontalAlignment(SwingConstants.CENTER);
        answeredLabel.setHorizontalAlignment(SwingConstants.CENTER);
        count.add(answered);
        count.add(answeredLabel);
        JPanel timingRow = Ui.transparent(new FlowLayout(FlowLayout.CENTER, 80, 0));
        timingRow.add(timer);
        timingRow.add(count);
        timing.add(timingRow);
        middle.add(timing, "timing");
        bars.labelColor(Theme.ON_STAGE);
        middle.add(bars, "bars");
        root.add(middle, BorderLayout.CENTER);

        tiles.setPreferredSize(new Dimension(800, 250));
        root.add(tiles, BorderLayout.SOUTH);
        return root;
    }

    private JComponent scoresCard() {
        JPanel root = Ui.transparent(new BorderLayout(0, 20));
        root.setBorder(Ui.pad(8, 80, 28, 80));
        scoresTitle.setHorizontalAlignment(SwingConstants.CENTER);
        root.add(scoresTitle, BorderLayout.NORTH);
        root.add(Ui.centered(leaderboardHolder()), BorderLayout.CENTER);
        scoresNext.setPreferredSize(new Dimension(260, 56));
        scoresNext.setFont(Theme.bold(20f));
        JPanel row = Ui.transparent(new FlowLayout(FlowLayout.CENTER));
        row.add(scoresNext);
        JLabel hint = Ui.label("or press Space", Theme.regular(Theme.SMALL), Theme.ON_STAGE_MUTED);
        row.add(hint);
        root.add(row, BorderLayout.SOUTH);
        return root;
    }

    private JComponent leaderboardHolder() {
        JPanel holder = Ui.transparent(new BorderLayout());
        leaderboard.setPreferredSize(new Dimension(760, 5 * 74));
        holder.add(leaderboard, BorderLayout.CENTER);
        return holder;
    }

    private JComponent podiumCard() {
        JPanel root = Ui.transparent(new BorderLayout(0, 12));
        root.setBorder(Ui.pad(8, 40, 24, 40));
        podiumTitle.setHorizontalAlignment(SwingConstants.CENTER);
        root.add(podiumTitle, BorderLayout.NORTH);
        root.add(podium, BorderLayout.CENTER);
        JPanel row = Ui.transparent(new FlowLayout(FlowLayout.CENTER, 12, 0));
        row.add(Ui.onStage("Game history", e -> app.show(new HistoryScreen(app))));
        row.add(Ui.primary("Back to quizzes", e -> app.show(new QuizLibraryScreen(app))));
        root.add(row, BorderLayout.SOUTH);
        return root;
    }

    private void bindKeys() {
        getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0), "next");
        getActionMap().put("next", new AbstractAction() {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                boolean typing = KeyboardFocusManager.getCurrentKeyboardFocusManager()
                        .getFocusOwner() instanceof JTextComponent;
                if (!typing && (QUESTION.equals(card) || SCORES.equals(card))) {
                    app.send(MessageType.NEXT);
                }
            }
        });
    }

    // ================================================================ messages

    @Override
    public void onMessage(Message m) {
        switch (m.type()) {
            case ROOM_CREATED -> {
                String pin = m.getString("pin", "");
                bigPin.setText(spaced(pin));
                pinSmall.setText("PIN " + pin);
                quizTitle.setText(m.getString("quizTitle", ""));
                joinAt.setText("Join at " + joinAddress());
            }
            case LOBBY -> showPlayers(m.getObjects("players"));
            case CHAT -> chat.add(m.getString("from", ""), m.getString("text", ""), m.getBool("host", false));
            case COUNTDOWN -> {
                countdownTitle.setText(questionLabel(m));
                countdownText.setText(m.getString("text", ""));
                countdown.start(m.getInt("seconds", 3));
                showCard(COUNTDOWN);
            }
            case QUESTION -> showQuestion(m);
            case ANSWER_COUNT -> {
                answered.setText(m.getInt("answered", 0) + " / " + m.getInt("total", 0));
                answered.getAccessibleContext().setAccessibleName(m.getInt("answered", 0) + " of "
                        + m.getInt("total", 0) + " players answered");
            }
            case REVEAL -> showReveal(m);
            case LEADERBOARD -> {
                leaderboard.show(m.getObjects("rows"));
                boolean last = m.getBool("last", false);
                scoresNext.setText(last ? "Show final results" : "Next question");
                scoresTitle.setText("Scoreboard after question " + (m.getInt("index", 0) + 1));
                showCard(SCORES);
            }
            case PODIUM -> {
                timer.stop();
                podiumTitle.setText(m.getString("quizTitle", "Final results"));
                podium.show(m.getObjects("rows"), m.getInt("questionCount", 0));
                showCard(PODIUM);
            }
            case PAUSED -> {
                pausedText.setText("\u23F8  Paused: " + m.getString("reason", ""));
                pausedBanner.setVisible(true);
                timer.freeze();
            }
            case RESUMED -> pausedBanner.setVisible(false);
            default -> {
                // Not for this screen.
            }
        }
    }

    private void showQuestion(Message m) {
        countdown.stop();
        questionTitle.setText(questionLabel(m));
        questionText.setText(m.getString("text", ""));
        buildTiles(m.getList("options"));
        timer.start(m.getLong("limitMs", 20_000), m.getLong("remainingMs", 20_000));
        answered.setText("0 / " + connectedCount);
        questionNext.setText("Skip question");
        questionNext.setVisible(true);
        middleCards.show(middle, "timing");
        showCard(QUESTION);
    }

    private void showReveal(Message m) {
        timer.stop();
        questionTitle.setText(questionLabel(m) + "  ·  Answer");
        questionText.setText(m.getString("text", ""));
        if (tileList.isEmpty()) {
            buildTiles(m.getList("options"));
        }
        int correct = m.getInt("correct", -1);
        List<Object> raw = m.getList("counts");
        int[] counts = new int[raw.size()];
        for (int i = 0; i < counts.length; i++) {
            counts[i] = raw.get(i) instanceof Number n ? n.intValue() : 0;
        }
        for (AnswerTile tile : tileList) {
            tile.setMark(tile.index() == correct ? AnswerTile.Mark.CORRECT : AnswerTile.Mark.FADED);
        }
        bars.show(counts, correct);
        middleCards.show(middle, "bars");
        questionNext.setText("Show scores");
        showCard(QUESTION);
    }

    private void buildTiles(List<Object> options) {
        tiles.removeAll();
        tileList.clear();
        for (int i = 0; i < options.size(); i++) {
            AnswerTile tile = new AnswerTile(i, String.valueOf(options.get(i)));
            tile.setFocusable(false);
            tile.setShowShortcut(false);
            tile.setFadeTo(Theme.STAGE);
            tile.setRolloverEnabled(false);
            tile.setCursor(java.awt.Cursor.getDefaultCursor());
            tileList.add(tile);
            tiles.add(tile);
        }
        tiles.revalidate();
        tiles.repaint();
    }

    private int connectedCount;

    private void showPlayers(List<Map<String, Object>> players) {
        chips.removeAll();
        int online = 0;
        for (Map<String, Object> p : players) {
            boolean isOnline = !Boolean.FALSE.equals(p.get("online"));
            if (isOnline) {
                online++;
            }
            chips.add(chip(String.valueOf(p.get("name")), isOnline));
        }
        connectedCount = online;
        waiting.setText(players.isEmpty() ? "Waiting for players to join…"
                : Fmt.plural(online, "player", "players") + " in the game"
                + (online < players.size() ? " (" + (players.size() - online) + " offline)" : ""));
        playerCount.setText(Fmt.plural(online, "player", "players"));
        chips.revalidate();
        chips.repaint();
        refreshStart(online);
    }

    private static JComponent chip(String name, boolean online) {
        RoundedPanel chip = new RoundedPanel(new BorderLayout(), online ? Theme.SURFACE : new Color(0x2C2E3B),
                online ? Theme.SURFACE : new Color(0x474A5C), 999);
        chip.setBorder(Ui.pad(10, 18, 10, 18));
        JLabel label = Ui.label(online ? name : name + " (offline)", Theme.semibold(18f),
                online ? Theme.INK : Theme.ON_STAGE_MUTED);
        chip.add(label, BorderLayout.CENTER);
        return chip;
    }

    private void refreshStart(int online) {
        start.setEnabled(online > 0);
        start.setToolTipText(online > 0 ? "Start the first question (Enter)" : "Wait for at least one player");
        start.setText(online > 0 ? "Start game  \u2192" : "Waiting for players");
    }

    private void showCard(String name) {
        card = name;
        cards.show(stage, name);
        if (!COUNTDOWN.equals(name)) {
            countdown.stop();
        }
        app.frame().getRootPane().setDefaultButton(LOBBY.equals(name) ? start : null);
    }

    private void endGame() {
        boolean inLobby = LOBBY.equals(card);
        boolean over = PODIUM.equals(card);
        if (over) {
            app.show(new QuizLibraryScreen(app));
            return;
        }
        int answer = JOptionPane.showConfirmDialog(app.frame(),
                inLobby ? "Close this game? Players in the lobby will be sent back."
                        : "End the game now and show the final results?",
                "End game", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
        if (answer == JOptionPane.OK_OPTION) {
            app.send(MessageType.END);
            if (inLobby) {
                app.show(new QuizLibraryScreen(app));
            }
        }
    }

    @Override
    public void onHidden() {
        timer.stop();
        countdown.stop();
    }

    @Override
    public boolean isInGame() {
        return !PODIUM.equals(card);
    }

    @Override
    public JButton defaultButton() {
        return start;
    }

    // ================================================================ helpers

    private static String questionLabel(Message m) {
        return "Question " + (m.getInt("index", 0) + 1) + " of " + m.getInt("total", 0);
    }

    private static String spaced(String pin) {
        return String.join(" ", pin.split(""));
    }

    /** The address players type. "localhost" is useless to them, so show this computer's network address. */
    private String joinAddress() {
        String host = app.connection().host();
        int port = app.connection().port();
        try {
            InetAddress address = InetAddress.getByName(host);
            if (address.isLoopbackAddress()) {
                for (NetworkInterface nic : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                    if (!nic.isUp() || nic.isLoopback() || nic.isVirtual()) {
                        continue;
                    }
                    for (InetAddress a : Collections.list(nic.getInetAddresses())) {
                        if (a instanceof java.net.Inet4Address && a.isSiteLocalAddress()) {
                            return a.getHostAddress() + ":" + port;
                        }
                    }
                }
            }
        } catch (java.io.IOException e) {
            // Fall back to what we connected to.
        }
        return host + ":" + port;
    }

    /** Question text that shrinks to fit its box rather than being cut off. */
    static final class QuestionText extends PaintedComponent {
        private static final long serialVersionUID = 1L;
        private final Color color;
        private String text = "";

        QuestionText(Color color) {
            this.color = color;
            setOpaque(false);
        }

        void setText(String newText) {
            this.text = newText == null ? "" : newText;
            getAccessibleContext().setAccessibleName(text);
            repaint();
        }

        @Override
        protected void paintComponent(java.awt.Graphics g) {
            java.awt.Graphics2D g2 = Theme.smooth(g);
            g2.setColor(color);
            g2.setFont(TextWrap.fit(g2, Theme.bold(40f), text, 40f, 18f, getWidth(), getHeight(), 3));
            List<String> lines = TextWrap.wrap(text, g2.getFontMetrics(), getWidth(), 3);
            int h = lines.size() * g2.getFontMetrics().getHeight();
            TextWrap.drawCentered(g2, lines, 0, (getHeight() - h) / 2, getWidth());
            g2.dispose();
        }
    }
}
