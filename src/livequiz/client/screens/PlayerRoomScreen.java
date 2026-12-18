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
import java.util.ArrayList;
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
import livequiz.client.ui.RoundedPanel;
import livequiz.client.ui.Theme;
import livequiz.client.ui.TimerRing;
import livequiz.client.ui.Ui;
import livequiz.client.ui.WidthTrackingPanel;
import livequiz.client.ui.WrapLayout;
import livequiz.common.Message;
import livequiz.common.MessageType;

/**
 * The player's screen: lobby, the answer buttons, the result after each question
 * and the final place. Answers can be picked with the mouse or the keys 1–4.
 */
public final class PlayerRoomScreen extends Screen {

    private static final long serialVersionUID = 1L;
    private static final String LOBBY = "lobby";
    private static final String COUNTDOWN = "countdown";
    private static final String QUESTION = "question";
    private static final String RESULT = "result";
    private static final String SCORES = "scores";
    private static final String PODIUM = "podium";

    private final CardLayout cards = new CardLayout();
    private final JPanel stage = new JPanel(cards);
    private String card = LOBBY;
    private String myName = "";
    private int questionIndex = -1;
    private int myChoice = -1;
    private boolean paused;

    // Top bar
    private final JLabel nameLabel = Ui.label(" ", Theme.bold(Theme.H3), Theme.INK);
    private final JLabel pinLabel = Ui.small(" ");
    private final JLabel scoreLabel = Ui.label("0 points", Theme.bold(Theme.H3), Theme.INK);
    private final RoundedPanel pausedBanner = new RoundedPanel(new BorderLayout(), Theme.WARNING_BG, Theme.WARNING_BG, 0);
    private final JLabel pausedText = Ui.label(" ", Theme.semibold(Theme.BODY), Theme.WARNING_INK);

    // Lobby
    private final JLabel welcome = Ui.title(" ", Theme.H1);
    private final JLabel quizTitle = Ui.label(" ", Theme.semibold(Theme.H3), Theme.ACCENT_TEXT);
    private final JLabel others = Ui.muted(" ");
    private final JLabel hostState = Ui.muted(" ");
    private final JPanel chips = new WidthTrackingPanel(new WrapLayout(FlowLayout.CENTER, 8, 8));
    private final ChatPanel chat;

    // Countdown
    private final JLabel countdownTitle = Ui.label(" ", Theme.semibold(Theme.H3), Theme.MUTED);
    private final HostRoomScreen.QuestionText countdownText = new HostRoomScreen.QuestionText(Theme.INK);
    private final CountdownNumber countdown = new CountdownNumber();

    // Question
    private final JLabel questionTitle = Ui.label(" ", Theme.semibold(Theme.BODY), Theme.MUTED);
    private final HostRoomScreen.QuestionText questionText = new HostRoomScreen.QuestionText(Theme.INK);
    private final TimerRing timer = new TimerRing(76).colors(Theme.LINE, Theme.INK, Theme.INK);
    private final JPanel tiles = Ui.transparent(new GridLayout(2, 2, 14, 14));
    private final List<AnswerTile> tileList = new ArrayList<>();
    private final JLabel lockedIn = Ui.label(" ", Theme.semibold(Theme.H3), Theme.INK);

    // Result
    private final RoundedPanel resultCard = new RoundedPanel(new GridBagLayout(), Theme.SUCCESS, Theme.SUCCESS, 28);
    private final JLabel resultTitle = Ui.label(" ", Theme.bold(56f), Color.WHITE);
    private final JLabel resultPoints = Ui.label(" ", Theme.bold(Theme.H2), Color.WHITE);
    private final JLabel resultDetail = Ui.label(" ", Theme.semibold(Theme.H3), Color.WHITE);
    private final JLabel resultAnswer = Ui.label(" ", Theme.semibold(Theme.BODY), Theme.INK);

    // Scores
    private final JLabel rankTitle = Ui.label(" ", Theme.bold(Theme.H1), Theme.ON_STAGE);
    private final JLabel rankDetail = Ui.label(" ", Theme.semibold(Theme.H3), Theme.ON_STAGE_MUTED);
    private final LeaderboardView leaderboard = new LeaderboardView();

    // Podium
    private final JLabel finalTitle = Ui.label(" ", Theme.bold(Theme.H1), Theme.ON_STAGE);
    private final JLabel finalDetail = Ui.label(" ", Theme.semibold(Theme.H3), Theme.ON_STAGE_MUTED);
    private final PodiumView podium = new PodiumView();

    public PlayerRoomScreen(App app) {
        super(app, new BorderLayout());
        chat = new ChatPanel(text -> app.send(Message.of(MessageType.CHAT).with("text", text)), this::react);
        add(topBar(), BorderLayout.NORTH);
        stage.setOpaque(false);
        stage.add(lobbyCard(), LOBBY);
        stage.add(countdownCard(), COUNTDOWN);
        stage.add(questionCard(), QUESTION);
        stage.add(resultCard(), RESULT);
        stage.add(scoresCard(), SCORES);
        stage.add(podiumCard(), PODIUM);
        add(stage, BorderLayout.CENTER);
        bindKeys();
    }

    private void react(String emoji) {
        app.send(Message.of(MessageType.REACT).with("emoji", emoji));
    }

    // ================================================================ layout

    private JComponent topBar() {
        JPanel holder = Ui.transparent(new BorderLayout());
        JButton leave = Ui.ghost("Leave", e -> leave());
        leave.getAccessibleContext().setAccessibleName("Leave the game");
        holder.add(Ui.topBar(Ui.row(14, nameLabel, pinLabel), Ui.rowRight(16, scoreLabel, leave)),
                BorderLayout.CENTER);
        pausedBanner.setBorder(Ui.pad(10, 24, 10, 24));
        pausedBanner.add(pausedText, BorderLayout.CENTER);
        pausedBanner.setVisible(false);
        holder.add(pausedBanner, BorderLayout.SOUTH);
        return holder;
    }

    private JComponent lobbyCard() {
        JPanel root = Ui.transparent(new BorderLayout(24, 0));
        root.setBorder(Ui.pad(32, 40, 32, 32));
        JPanel center = Ui.transparent(new BorderLayout(0, 20));
        JPanel text = Ui.transparent(new GridLayout(4, 1, 0, 6));
        for (JLabel l : new JLabel[] {welcome, quizTitle, hostState, others}) {
            l.setHorizontalAlignment(SwingConstants.CENTER);
            text.add(l);
        }
        center.add(text, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(chips);
        scroll.setBorder(null);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        center.add(scroll, BorderLayout.CENTER);
        root.add(center, BorderLayout.CENTER);
        root.add(chat, BorderLayout.EAST);
        return root;
    }

    private JComponent countdownCard() {
        JPanel root = Ui.transparent(new BorderLayout(0, 20));
        root.setBorder(Ui.pad(48, 48, 60, 48));
        countdownTitle.setHorizontalAlignment(SwingConstants.CENTER);
        root.add(countdownTitle, BorderLayout.NORTH);
        countdownText.setPreferredSize(new Dimension(700, 130));
        root.add(countdownText, BorderLayout.CENTER);
        JPanel row = Ui.transparent(new FlowLayout(FlowLayout.CENTER));
        row.add(countdown);
        root.add(row, BorderLayout.SOUTH);
        return root;
    }

    private JComponent questionCard() {
        JPanel root = Ui.transparent(new BorderLayout(0, 16));
        root.setBorder(Ui.pad(20, 28, 24, 28));
        RoundedPanel head = Ui.card(new BorderLayout(20, 4));
        head.setBorder(Ui.pad(14, 22, 14, 18));
        JPanel textPart = Ui.transparent(new BorderLayout(0, 4));
        textPart.add(questionTitle, BorderLayout.NORTH);
        questionText.setPreferredSize(new Dimension(600, 84));
        textPart.add(questionText, BorderLayout.CENTER);
        head.add(textPart, BorderLayout.CENTER);
        head.add(timer, BorderLayout.EAST);
        root.add(head, BorderLayout.NORTH);
        root.add(tiles, BorderLayout.CENTER);
        lockedIn.setHorizontalAlignment(SwingConstants.CENTER);
        lockedIn.setPreferredSize(new Dimension(100, 32));
        JPanel bottom = Ui.transparent(new BorderLayout());
        bottom.add(lockedIn, BorderLayout.CENTER);
        bottom.add(Ui.small("Tip: press 1, 2, 3 or 4"), BorderLayout.EAST);
        root.add(bottom, BorderLayout.SOUTH);
        return root;
    }

    private JComponent resultCard() {
        JPanel root = Ui.transparent(new BorderLayout(0, 18));
        root.setBorder(Ui.pad(40, 60, 32, 60));
        java.awt.GridBagConstraints c = new java.awt.GridBagConstraints();
        c.gridx = 0;
        c.insets = new java.awt.Insets(4, 0, 4, 0);
        resultCard.add(resultTitle, c);
        resultCard.add(resultPoints, c);
        resultCard.add(resultDetail, c);
        resultCard.setPreferredSize(new Dimension(600, 300));
        root.add(resultCard, BorderLayout.CENTER);
        JPanel bottom = Ui.transparent(new BorderLayout(0, 14));
        resultAnswer.setHorizontalAlignment(SwingConstants.CENTER);
        bottom.add(resultAnswer, BorderLayout.NORTH);
        bottom.add(ChatPanel.reactionBar(this::react, false), BorderLayout.SOUTH);
        root.add(bottom, BorderLayout.SOUTH);
        return root;
    }

    private JComponent scoresCard() {
        RoundedPanel root = new RoundedPanel(new BorderLayout(0, 18), Theme.STAGE, Theme.STAGE, 0);
        root.setBorder(Ui.pad(28, 60, 24, 60));
        JPanel head = Ui.transparent(new GridLayout(2, 1, 0, 4));
        rankTitle.setHorizontalAlignment(SwingConstants.CENTER);
        rankDetail.setHorizontalAlignment(SwingConstants.CENTER);
        head.add(rankTitle);
        head.add(rankDetail);
        root.add(head, BorderLayout.NORTH);
        leaderboard.setPreferredSize(new Dimension(640, 5 * 74));
        root.add(Ui.centered(leaderboard), BorderLayout.CENTER);
        root.add(ChatPanel.reactionBar(this::react, true), BorderLayout.SOUTH);
        return root;
    }

    private JComponent podiumCard() {
        RoundedPanel root = new RoundedPanel(new BorderLayout(0, 12), Theme.STAGE, Theme.STAGE, 0);
        root.setBorder(Ui.pad(24, 40, 20, 40));
        JPanel head = Ui.transparent(new GridLayout(2, 1, 0, 4));
        finalTitle.setHorizontalAlignment(SwingConstants.CENTER);
        finalDetail.setHorizontalAlignment(SwingConstants.CENTER);
        head.add(finalTitle);
        head.add(finalDetail);
        root.add(head, BorderLayout.NORTH);
        root.add(podium, BorderLayout.CENTER);
        JPanel bottom = Ui.transparent(new BorderLayout());
        bottom.add(ChatPanel.reactionBar(this::react, true), BorderLayout.CENTER);
        bottom.add(Ui.primary("Done", e -> {
            app.connection().disconnect();
            app.goHome();
        }), BorderLayout.EAST);
        root.add(bottom, BorderLayout.SOUTH);
        return root;
    }

    private void bindKeys() {
        for (int i = 0; i < 4; i++) {
            int choice = i;
            String key = "answer" + i;
            getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_1 + i, 0), key);
            getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_NUMPAD1 + i, 0), key);
            getActionMap().put(key, new AbstractAction() {
                private static final long serialVersionUID = 1L;

                @Override
                public void actionPerformed(java.awt.event.ActionEvent e) {
                    boolean typing = KeyboardFocusManager.getCurrentKeyboardFocusManager()
                            .getFocusOwner() instanceof JTextComponent;
                    if (!typing) {
                        choose(choice);
                    }
                }
            });
        }
    }

    // ================================================================ messages

    @Override
    public void onMessage(Message m) {
        switch (m.type()) {
            case JOINED -> {
                myName = m.getString("name", "");
                nameLabel.setText(myName);
                pinLabel.setText("PIN " + m.getString("pin", ""));
                quizTitle.setText(m.getString("quizTitle", ""));
                leaderboard.setHighlight(myName);
                welcome.setText(m.getBool("rejoined", false) ? "Welcome back, " + myName + "!"
                        : "You're in, " + myName + "!");
                if (m.getBool("rejoined", false)) {
                    app.toast("Rejoined the game.");
                }
            }
            case LOBBY -> showLobby(m);
            case CHAT -> chat.add(m.getString("from", ""), m.getString("text", ""), m.getBool("host", false));
            case COUNTDOWN -> {
                countdownTitle.setText(questionLabel(m) + "  ·  Get ready");
                countdownText.setText(m.getString("text", ""));
                countdown.start(m.getInt("seconds", 3));
                showCard(COUNTDOWN);
            }
            case QUESTION -> showQuestion(m);
            case ANSWER_ACK -> {
                if (m.getInt("index", -1) == questionIndex) {
                    lock(m.getInt("choice", -1));
                }
            }
            case REVEAL -> showResult(m);
            case LEADERBOARD -> showScores(m);
            case PODIUM -> showPodium(m);
            case PAUSED -> {
                paused = true;
                pausedText.setText("\u26A0  Paused: " + m.getString("reason", ""));
                pausedBanner.setVisible(true);
                timer.freeze();
                setTilesEnabled(false);
            }
            case RESUMED -> {
                paused = false;
                pausedBanner.setVisible(false);
                setTilesEnabled(myChoice < 0);
            }
            default -> {
                // Not for this screen.
            }
        }
    }

    private void showLobby(Message m) {
        List<Map<String, Object>> players = m.getObjects("players");
        chips.removeAll();
        for (Map<String, Object> p : players) {
            String name = String.valueOf(p.get("name"));
            boolean online = !Boolean.FALSE.equals(p.get("online"));
            boolean me = name.equals(myName);
            RoundedPanel chip = new RoundedPanel(new BorderLayout(), me ? Theme.ACCENT_SOFT : Theme.SURFACE,
                    me ? Theme.ACCENT : Theme.LINE, 999);
            chip.setBorder(Ui.pad(8, 14, 8, 14));
            chip.add(Ui.label(name + (me ? " (you)" : "") + (online ? "" : " (offline)"), Theme.semibold(15f),
                    online ? Theme.INK : Theme.MUTED));
            chips.add(chip);
        }
        others.setText(Fmt.plural(players.size(), "player", "players") + " so far");
        hostState.setText(m.getBool("hostOnline", true) ? "Look at the host's screen. The game starts soon."
                : "The host is reconnecting…");
        chips.revalidate();
        chips.repaint();
        if (m.has("pin")) {
            pinLabel.setText("PIN " + m.getString("pin", ""));
        }
    }

    private void showQuestion(Message m) {
        countdown.stop();
        questionIndex = m.getInt("index", 0);
        myChoice = -1;
        questionTitle.setText(questionLabel(m));
        questionText.setText(m.getString("text", ""));
        tiles.removeAll();
        tileList.clear();
        List<Object> options = m.getList("options");
        for (int i = 0; i < options.size(); i++) {
            AnswerTile tile = new AnswerTile(i, String.valueOf(options.get(i)));
            int choice = i;
            tile.addActionListener(e -> choose(choice));
            tileList.add(tile);
            tiles.add(tile);
        }
        tiles.revalidate();
        tiles.repaint();
        lockedIn.setText(" ");
        timer.start(m.getLong("limitMs", 20_000), m.getLong("remainingMs", 20_000));
        setTilesEnabled(!paused);
        showCard(QUESTION);
    }

    private void choose(int choice) {
        if (!QUESTION.equals(card) || myChoice >= 0 || paused || choice >= tileList.size()) {
            return;
        }
        app.send(Message.of(MessageType.ANSWER).with("index", questionIndex).with("choice", choice));
        lock(choice);
    }

    private void lock(int choice) {
        myChoice = choice;
        for (AnswerTile tile : tileList) {
            tile.setMark(tile.index() == choice ? AnswerTile.Mark.CHOSEN : AnswerTile.Mark.FADED);
            tile.setEnabled(false);
        }
        timer.freeze();
        lockedIn.setText("\u2713  Locked in! Waiting for the others…");
    }

    @Override
    public void onStatus(livequiz.client.net.ServerConnection.Status status, String detail) {
        // While the connection is down an answer could not be sent: say so by disabling the tiles.
        setTilesEnabled(status == livequiz.client.net.ServerConnection.Status.CONNECTED && !paused);
    }

    private void setTilesEnabled(boolean enabled) {
        for (AnswerTile tile : tileList) {
            tile.setEnabled(enabled && myChoice < 0);
        }
    }

    private void showResult(Message m) {
        timer.stop();
        int correct = m.getInt("correct", -1);
        int chose = m.getInt("yourChoice", -1);
        boolean right = m.getBool("youWereRight", false);
        long points = m.getLong("points", 0);
        int streak = m.getInt("streak", 0);
        long score = m.getLong("score", 0);
        scoreLabel.setText(Fmt.points(score));
        if (right) {
            resultCard.setFill(Theme.SUCCESS);
            resultTitle.setText("\u2713  Correct!");
            resultPoints.setText("+" + Fmt.points(points));
            resultDetail.setText(streak >= 2 ? streak + " in a row" + (streak >= 3 ? ", streak bonus!" : "") : " ");
        } else if (chose < 0) {
            resultCard.setFill(Theme.INK);
            resultTitle.setText("Time's up");
            resultPoints.setText("No answer this time");
            resultDetail.setText(" ");
        } else {
            resultCard.setFill(Theme.ERROR);
            resultTitle.setText("\u2717  Not this time");
            resultPoints.setText("+0 points");
            resultDetail.setText("Streak lost. Next one!");
        }
        List<Object> options = m.getList("options");
        resultAnswer.setText(correct >= 0 && correct < options.size()
                ? "The answer was: " + options.get(correct) : " ");
        resultCard.getAccessibleContext().setAccessibleName(resultTitle.getText() + ". " + resultPoints.getText());
        showCard(RESULT);
    }

    private void showScores(Message m) {
        int rank = m.getInt("yourRank", 0);
        int players = m.getInt("playerCount", 0);
        int prev = m.getInt("yourPrevRank", 0);
        scoreLabel.setText(Fmt.points(m.getLong("yourScore", 0)));
        rankTitle.setText(rank > 0 ? "You're " + Fmt.ordinal(rank) + " of " + players : "Scoreboard");
        String movement = prev > 0 && prev != rank
                ? (prev > rank ? "  ·  up " + (prev - rank) : "  ·  down " + (rank - prev)) : "";
        if (rank == 1) {
            rankDetail.setText("You're in the lead!" + movement);
        } else if (m.has("behindName")) {
            rankDetail.setText(Fmt.points(m.getLong("behindBy", 0)) + " behind " + m.getString("behindName", "")
                    + movement);
        } else {
            rankDetail.setText(movement.isEmpty() ? " " : movement.substring(5));
        }
        leaderboard.show(m.getObjects("rows"));
        showCard(SCORES);
    }

    private void showPodium(Message m) {
        timer.stop();
        int rank = m.getInt("yourRank", 0);
        int players = m.getInt("playerCount", 0);
        long score = m.getLong("yourScore", 0);
        scoreLabel.setText(Fmt.points(score));
        finalTitle.setText(rank == 1 ? "You won!" : "You finished " + Fmt.ordinal(rank) + " of " + players);
        finalDetail.setText(Fmt.points(score) + "  ·  " + m.getInt("yourCorrect", 0) + " of "
                + m.getInt("questionCount", 0) + " correct");
        podium.show(m.getObjects("rows"), m.getInt("questionCount", 0));
        app.connection().clearSession();
        showCard(PODIUM);
    }

    private void showCard(String name) {
        card = name;
        cards.show(stage, name);
        if (!COUNTDOWN.equals(name)) {
            countdown.stop();
        }
    }

    private void leave() {
        if (!PODIUM.equals(card)) {
            int answer = JOptionPane.showConfirmDialog(app.frame(),
                    "Leave the game? Once it has started you cannot join it again.",
                    "Leave game", JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
            if (answer != JOptionPane.OK_OPTION) {
                return;
            }
        }
        app.connection().disconnect();
        app.goHome();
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

    private static String questionLabel(Message m) {
        return "Question " + (m.getInt("index", 0) + 1) + " of " + m.getInt("total", 0);
    }
}
