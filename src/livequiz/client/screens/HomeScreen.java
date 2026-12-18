package livequiz.client.screens;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSeparator;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.PlainDocument;

import com.formdev.flatlaf.FlatClientProperties;

import livequiz.client.App;
import livequiz.client.Screen;
import livequiz.client.net.ServerDiscovery;
import livequiz.client.ui.ChatPanel;
import livequiz.client.ui.RoundedPanel;
import livequiz.client.ui.Theme;
import livequiz.client.ui.Ui;
import livequiz.common.Message;
import livequiz.common.MessageType;
import livequiz.common.Protocol;

/**
 * The start screen. Joining is the common task, so it is the big card with one
 * primary button; hosting is a secondary path (Hick's law: one obvious choice).
 */
public final class HomeScreen extends Screen {

    private static final long serialVersionUID = 1L;
    private static final int DISCOVERY_WAIT_MS = 1_500;
    private static final int FORM_WIDTH = 440;

    private final JTextField pin = new JTextField();
    private final JTextField name = new JTextField();
    private final JLabel serverLabel = Ui.label(" ", Theme.semibold(Theme.SMALL), Theme.INK);
    private final JLabel error = Ui.errorLine();
    private final JButton join = Ui.primary("Join game", e -> join());
    private final JButton host = Ui.secondary("Host a game", e -> host());
    private final transient List<ServerDiscovery.Found> found = new ArrayList<>();
    private boolean busy;

    public HomeScreen(App app) {
        super(app, new GridBagLayout());

        JPanel column = Ui.transparent(new BorderLayout(0, 24));

        JPanel heading = Ui.transparent(new BorderLayout(0, 6));
        JComponent logo = Ui.logo(Theme.H1);
        JPanel logoRow = Ui.transparent(new java.awt.FlowLayout(java.awt.FlowLayout.CENTER, 0, 0));
        logoRow.add(logo);
        heading.add(logoRow, BorderLayout.NORTH);
        JLabel tagline = Ui.muted("Live quizzes for your class, over your own network.");
        tagline.setHorizontalAlignment(SwingConstants.CENTER);
        heading.add(tagline, BorderLayout.SOUTH);
        column.add(heading, BorderLayout.NORTH);

        RoundedPanel card = Ui.card(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        c.insets = new java.awt.Insets(0, 0, 8, 0);
        card.add(Ui.title("Join a game", Theme.H3), c);
        c.insets = new java.awt.Insets(0, 0, 16, 0);
        card.add(serverRow(), c);

        pin.setDocument(new DigitsDocument(Protocol.PIN_LENGTH));
        pin.setFont(Theme.bold(28f));
        pin.setHorizontalAlignment(SwingConstants.CENTER);
        pin.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Game PIN");
        pin.setPreferredSize(new Dimension(100, 60));
        pin.getAccessibleContext().setAccessibleName("Game PIN, " + Protocol.PIN_LENGTH + " digits");
        c.insets = new java.awt.Insets(0, 0, 10, 0);
        card.add(pin, c);

        name.setDocument(new ChatPanel.LimitedDocument(Protocol.NAME_MAX_LENGTH));
        name.setFont(Theme.regular(18f));
        name.setHorizontalAlignment(SwingConstants.CENTER);
        name.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Your nickname");
        name.setPreferredSize(new Dimension(100, 52));
        name.getAccessibleContext().setAccessibleName("Nickname");
        name.setText(app.prefs().get("name", ""));
        card.add(name, c);

        c.insets = new java.awt.Insets(4, 0, 0, 0);
        join.setPreferredSize(new Dimension(100, 52));
        card.add(join, c);
        c.insets = new java.awt.Insets(8, 0, 0, 0);
        card.add(error, c);
        column.add(card, BorderLayout.CENTER);

        JPanel hostPart = Ui.transparent(new BorderLayout(0, 12));
        JPanel orRow = Ui.transparent(new BorderLayout(12, 0));
        JLabel or = Ui.small("or");
        orRow.add(wrapCentered(new JSeparator()), BorderLayout.WEST);
        orRow.add(or, BorderLayout.CENTER);
        orRow.add(wrapCentered(new JSeparator()), BorderLayout.EAST);
        or.setHorizontalAlignment(SwingConstants.CENTER);
        hostPart.add(orRow, BorderLayout.NORTH);
        JPanel hostRow = Ui.transparent(new GridLayout(1, 1));
        hostRow.add(host);
        hostPart.add(hostRow, BorderLayout.CENTER);
        JLabel hostHint = Ui.small("Teachers: make quizzes, run a game, see past results.");
        hostHint.setHorizontalAlignment(SwingConstants.CENTER);
        hostPart.add(hostHint, BorderLayout.SOUTH);
        column.add(hostPart, BorderLayout.SOUTH);

        column.setPreferredSize(new Dimension(FORM_WIDTH, column.getPreferredSize().height));
        add(column);
        updateServerLabel(null);
    }

    private static JComponent wrapCentered(JSeparator separator) {
        JPanel p = Ui.transparent(new GridBagLayout());
        separator.setPreferredSize(new Dimension(170, 1));
        p.add(separator);
        return p;
    }

    private JPanel serverRow() {
        RoundedPanel pill = new RoundedPanel(new BorderLayout(8, 0), Theme.BACKGROUND, Theme.LINE, 12);
        pill.setBorder(Ui.pad(4, 14, 4, 4));
        JPanel text = Ui.transparent(new GridLayout(2, 1));
        text.add(Ui.small("Server"));
        text.add(serverLabel);
        pill.add(text, BorderLayout.CENTER);
        JButton change = Ui.ghost("Change", e -> pickServer());
        change.getAccessibleContext().setAccessibleName("Change server");
        pill.add(change, BorderLayout.EAST);
        return pill;
    }

    @Override
    public void onShown() {
        SwingUtilities.invokeLater(() -> (pin.getText().isEmpty() ? pin : name).requestFocusInWindow());
        if (!app.prefs().getBoolean("serverChosen", false)) {
            serverLabel.setText("Looking for servers on your network…");
            Thread t = new Thread(() -> {
                List<ServerDiscovery.Found> result = ServerDiscovery.search(DISCOVERY_WAIT_MS);
                SwingUtilities.invokeLater(() -> discovered(result));
            }, "discovery");
            t.setDaemon(true);
            t.start();
        }
    }

    private void discovered(List<ServerDiscovery.Found> result) {
        found.clear();
        found.addAll(result);
        if (!result.isEmpty() && !app.prefs().getBoolean("serverChosen", false)) {
            ServerDiscovery.Found first = result.get(0);
            app.chooseServer(first.host(), first.port());
            updateServerLabel(first.name());
        } else {
            updateServerLabel(null);
        }
    }

    private void updateServerLabel(String serverName) {
        String address = app.serverHost() + ":" + app.serverPort();
        serverLabel.setText(serverName == null || serverName.isBlank() ? address : serverName + "  ·  " + address);
    }

    private void pickServer() {
        ServerPickerDialog dialog = new ServerPickerDialog(app, found);
        ServerPickerDialog.Choice choice = dialog.ask();
        if (choice != null) {
            app.chooseServer(choice.host(), choice.port());
            app.prefs().putBoolean("serverChosen", true);
            updateServerLabel(choice.name());
        }
    }

    // ================================================================ actions

    private void join() {
        if (busy) {
            return;
        }
        String pinText = pin.getText().trim();
        String nickname = name.getText().trim();
        if (pinText.length() != Protocol.PIN_LENGTH) {
            fail("Enter the " + Protocol.PIN_LENGTH + "-digit PIN shown on the host's screen.", pin);
            return;
        }
        if (nickname.isEmpty()) {
            fail("Choose a nickname so others can see who you are.", name);
            return;
        }
        app.prefs().put("name", nickname);
        setBusy(true, "Joining…");
        app.connect(app.serverHost(), app.serverPort(), "player",
                () -> app.send(Message.of(MessageType.JOIN).with("pin", pinText).with("name", nickname)),
                reason -> {
                    setBusy(false, null);
                    fail(reason, null);
                });
    }

    private void host() {
        if (busy) {
            return;
        }
        setBusy(true, null);
        host.setText("Connecting…");
        app.connect(app.serverHost(), app.serverPort(), "host",
                () -> app.show(new QuizLibraryScreen(app)),
                reason -> {
                    setBusy(false, null);
                    fail(reason, null);
                });
    }

    @Override
    public boolean onError(String code, String text, String inReplyTo) {
        setBusy(false, null);
        JComponent focus = switch (code) {
            case Protocol.Errors.NAME_TAKEN, Protocol.Errors.BAD_NAME -> name;
            case Protocol.Errors.NO_SUCH_ROOM, Protocol.Errors.GAME_STARTED, Protocol.Errors.ROOM_FULL -> pin;
            default -> null;
        };
        fail(text, focus);
        return true;
    }

    private void fail(String message, JComponent field) {
        Ui.showError(error, message);
        pin.putClientProperty(FlatClientProperties.OUTLINE, field == pin ? FlatClientProperties.OUTLINE_ERROR : null);
        name.putClientProperty(FlatClientProperties.OUTLINE,
                field == name ? FlatClientProperties.OUTLINE_ERROR : null);
        if (field != null) {
            field.requestFocusInWindow();
            if (field instanceof JTextField tf) {
                tf.selectAll();
            }
        }
    }

    private void setBusy(boolean nowBusy, String joinText) {
        busy = nowBusy;
        join.setEnabled(!nowBusy);
        host.setEnabled(!nowBusy);
        join.setText(nowBusy && joinText != null ? joinText : "Join game");
        if (!nowBusy) {
            host.setText("Host a game");
        }
        if (nowBusy) {
            Ui.showError(error, null);
        }
    }

    @Override
    public JButton defaultButton() {
        return join;
    }

    /** A text field document that takes only digits, up to a length. */
    static final class DigitsDocument extends PlainDocument {
        private static final long serialVersionUID = 1L;
        private final int max;

        DigitsDocument(int max) {
            this.max = max;
        }

        @Override
        public void insertString(int offs, String str, AttributeSet a) throws BadLocationException {
            if (str == null) {
                return;
            }
            String digits = str.replaceAll("\\D", "");
            int room = max - getLength();
            if (room > 0 && !digits.isEmpty()) {
                super.insertString(offs, digits.length() > room ? digits.substring(0, room) : digits, a);
            }
        }
    }
}
