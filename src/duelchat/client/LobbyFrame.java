package duelchat.client;

import duelchat.common.Message;
import duelchat.common.MessageType;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.text.BadLocationException;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/**
 * The main window: roster, chat log and the {@link GamePanel}.
 *
 * <p>Every inbound frame arrives on the reader thread and is funnelled through
 * {@link #onMessage}, which hops to the EDT before touching any component.</p>
 */
public final class LobbyFrame extends JFrame implements ClientConnection.Listener {

    private static final long serialVersionUID = 1L;

    private static final Color SYSTEM = new Color(90, 90, 90);
    private static final Color ERROR = new Color(178, 34, 34);
    private static final Color CHAT = new Color(20, 20, 20);

    private final ClientConnection connection;
    private final String username;

    private final DefaultListModel<String> usersModel = new DefaultListModel<>();
    private final JList<String> usersList = new JList<>(usersModel);
    private final JTextPane chatPane = new JTextPane();
    private final JTextField input = new JTextField();
    private final JButton sendButton = new JButton("Send");
    private final JButton inviteButton = new JButton("Invite to Tic-Tac-Toe");
    private final JLabel status = new JLabel("Connected");
    private final GamePanel gamePanel;

    private final JPanel invitePanel = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, 6, 0));
    private final JLabel inviteLabel = new JLabel();
    private final JButton acceptButton = new JButton("Accept");
    private final JButton declineButton = new JButton("Decline");
    private String pendingInviter;

    private boolean closing;

    public LobbyFrame(ClientConnection connection, String username, String serverLabel) {
        super("DuelChat — " + username);
        this.connection = connection;
        this.username = username;
        this.gamePanel = new GamePanel(connection::sendQuietly);

        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        buildLayout(serverLabel);
        connection.setListener(this);

        // Explicitly re-fetch state: frames that arrived between the login
        // reply and this window taking over as listener are already gone.
        connection.sendQuietly(new Message(MessageType.USER_LIST));
        connection.sendQuietly(new Message(MessageType.HISTORY));

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                shutdown("LOGOUT");
            }
        });

        setSize(new Dimension(1160, 680));
        setLocationRelativeTo(null);
        appendSystem("Welcome, " + username + ". Be kind in the chat.", SYSTEM);
    }

    // -- layout -------------------------------------------------------------

    private void buildLayout(String serverLabel) {
        JLabel header = new JLabel("  " + username + "  @  " + serverLabel);
        header.setBorder(BorderFactory.createEmptyBorder(6, 4, 6, 4));
        status.setBorder(BorderFactory.createEmptyBorder(6, 4, 6, 8));
        status.setForeground(SYSTEM);

        JPanel north = new JPanel(new BorderLayout());
        north.add(header, BorderLayout.WEST);
        north.add(invitePanel, BorderLayout.CENTER);
        north.add(status, BorderLayout.EAST);
        add(north, BorderLayout.NORTH);

        // Incoming invitation: answered inline so the window never blocks.
        inviteLabel.setForeground(new Color(0, 70, 140));
        invitePanel.add(inviteLabel);
        invitePanel.add(acceptButton);
        invitePanel.add(declineButton);
        invitePanel.setVisible(false);
        acceptButton.addActionListener(e -> answerInvitation(true));
        declineButton.addActionListener(e -> answerInvitation(false));

        // Roster on the left.
        usersList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        usersList.setBorder(BorderFactory.createTitledBorder("Online"));
        JScrollPane rosterScroll = new JScrollPane(usersList);
        rosterScroll.setPreferredSize(new Dimension(170, 0));

        inviteButton.setEnabled(false);
        inviteButton.addActionListener(e -> inviteSelected());
        usersList.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() == 2 && inviteButton.isEnabled()) {
                    inviteSelected();
                }
            }
        });

        JPanel west = new JPanel(new BorderLayout(4, 4));
        west.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 0));
        west.add(rosterScroll, BorderLayout.CENTER);
        west.add(inviteButton, BorderLayout.SOUTH);

        // Chat in the middle.
        chatPane.setEditable(false);
        JScrollPane chatScroll = new JScrollPane(chatPane);
        chatScroll.setBorder(BorderFactory.createTitledBorder("Chat"));

        input.addActionListener(e -> sendChat());
        sendButton.addActionListener(e -> sendChat());
        JPanel inputRow = new JPanel(new BorderLayout(6, 0));
        inputRow.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        inputRow.add(input, BorderLayout.CENTER);
        inputRow.add(sendButton, BorderLayout.EAST);

        JPanel center = new JPanel(new BorderLayout());
        center.add(chatScroll, BorderLayout.CENTER);
        center.add(inputRow, BorderLayout.SOUTH);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, west, center);
        split.setResizeWeight(0.0);
        split.setDividerLocation(180);

        JPanel east = new JPanel(new BorderLayout());
        east.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        east.add(gamePanel, BorderLayout.CENTER);

        JSplitPane outer = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, split, east);
        outer.setResizeWeight(1.0);
        outer.setDividerLocation(800);
        add(outer, BorderLayout.CENTER);
    }

    // -- outbound -----------------------------------------------------------

    private void sendChat() {
        String text = input.getText();
        if (text.isBlank()) {
            input.setText("");
            return;
        }
        connection.sendQuietly(new Message(MessageType.CHAT, text));
        input.setText("");
        input.requestFocusInWindow();
    }

    private void inviteSelected() {
        String target = usersList.getSelectedValue();
        if (target == null) {
            setStatus("Select a player first", ERROR);
            return;
        }
        if (target.equals(username)) {
            setStatus("You cannot play against yourself", ERROR);
            return;
        }
        connection.sendQuietly(new Message(MessageType.INVITE, target));
    }

    /** LOGOUT (best effort) then drop the socket; used by the window close. */
    private void shutdown(String command) {
        if (closing) {
            return;
        }
        closing = true;
        if (command != null) {
            connection.sendQuietly(new Message(MessageType.valueOf(command)));
        }
        connection.close();
        dispose();
        System.exit(0);
    }

    // -- inbound ------------------------------------------------------------

    @Override
    public void onMessage(Message message) {
        SwingUtilities.invokeLater(() -> handle(message));
    }

    @Override
    public void onClosed(String reason) {
        SwingUtilities.invokeLater(() -> {
            if (closing) {
                return;
            }
            closing = true;
            JOptionPane.showMessageDialog(this, reason, "Connection lost",
                    JOptionPane.WARNING_MESSAGE);
            dispose();
            System.exit(0);
        });
    }

    private void handle(Message message) {
        switch (message.type()) {
            case OK:
                handleOk(message);
                break;
            case ERR:
                hideInvitation();
                appendSystem(message.arg(0), ERROR);
                setStatus(message.arg(0), ERROR);
                break;
            case USERS:
                updateUsers(message.arg(0));
                break;
            case JOIN:
                appendSystem(message.arg(0) + " joined the lobby", new Color(0, 110, 0));
                setStatus(message.arg(0) + " joined", SYSTEM);
                break;
            case LEAVE:
                appendSystem(message.arg(0) + " left the lobby", new Color(140, 90, 0));
                setStatus(message.arg(0) + " left", SYSTEM);
                break;
            case MESSAGE:
                appendChat(message.arg(0), message.arg(1));
                break;
            case NOTICE:
                appendSystem(message.arg(0), SYSTEM);
                break;
            case INVITATION:
                askInvitation(message.arg(0));
                break;
            case GAME_START:
                hideInvitation();
                gamePanel.onGameStart(message.arg(0), message.arg(1),
                        message.arg(2).equals("1"));
                inviteButton.setEnabled(false);
                appendSystem("Game started vs " + message.arg(1), new Color(0, 110, 0));
                break;
            case BOARD:
                gamePanel.onBoard(message.arg(0), message.arg(1).charAt(0), message.arg(2));
                break;
            case GAME_OVER:
                gamePanel.onGameOver(message.arg(0), message.arg(1), message.arg(2));
                appendSystem("Game over: " + message.arg(0) + " " + message.arg(1)
                        + " (" + message.arg(2) + ")", SYSTEM);
                break;
            case GAME_CLOSED:
                hideInvitation();
                gamePanel.onGameClosed();
                inviteButton.setEnabled(true);
                appendSystem(message.arg(0), SYSTEM);
                break;
            case GAME_EVENT:
                gamePanel.onGameEvent(message.arg(0));
                appendSystem(message.arg(0), SYSTEM);
                break;
            case SERVER_STOP:
                closing = true;
                JOptionPane.showMessageDialog(this, message.arg(0), "Server stopped",
                        JOptionPane.WARNING_MESSAGE);
                dispose();
                System.exit(0);
                break;
            case PONG:
            default:
                break;
        }
    }

    private void handleOk(Message message) {
        String code = message.arg(0);
        switch (code) {
            case "INVITE_SENT":
                setStatus("Invitation sent to " + message.arg(1), SYSTEM);
                break;
            case "INVITE_ACCEPTED":
                setStatus("Playing against " + message.arg(1), SYSTEM);
                break;
            case "INVITE_DECLINED":
                setStatus(message.arg(1) + " will not play now", SYSTEM);
                break;
            case "LOGGED_OUT":
                break;
            default:
                break;
        }
    }

    private void askInvitation(String inviter) {
        pendingInviter = inviter;
        inviteLabel.setText(inviter + " invites you to a game");
        invitePanel.setVisible(true);
        invitePanel.revalidate();
        setStatus("Incoming invitation from " + inviter, new Color(0, 70, 140));
    }

    private void answerInvitation(boolean accept) {
        if (pendingInviter == null) {
            return;
        }
        connection.sendQuietly(new Message(
                accept ? MessageType.ACCEPT : MessageType.DECLINE, pendingInviter));
        hideInvitation();
    }

    private void hideInvitation() {
        pendingInviter = null;
        invitePanel.setVisible(false);
    }

    private void updateUsers(String csv) {
        String selected = usersList.getSelectedValue();
        usersModel.clear();
        if (!csv.isEmpty()) {
            for (String name : csv.split(",")) {
                usersModel.addElement(name);
            }
        }
        if (selected != null) {
            usersList.setSelectedValue(selected, true);
        }
        inviteButton.setEnabled(!usersModel.isEmpty());
    }

    // -- text helpers -------------------------------------------------------

    private void appendChat(String from, String text) {
        StyledDocument doc = chatPane.getStyledDocument();
        SimpleAttributeSet name = new SimpleAttributeSet();
        StyleConstants.setForeground(name, new Color(0, 70, 140));
        StyleConstants.setBold(name, true);
        SimpleAttributeSet body = new SimpleAttributeSet();
        StyleConstants.setForeground(body, CHAT);
        try {
            doc.insertString(doc.getLength(), "[" + from + "] ", name);
            doc.insertString(doc.getLength(), text + "\n", body);
        } catch (BadLocationException ignored) {
            // The document cannot shrink; nothing sensible to do.
        }
        chatPane.setCaretPosition(doc.getLength());
    }

    private void appendSystem(String text, Color color) {
        StyledDocument doc = chatPane.getStyledDocument();
        SimpleAttributeSet attrs = new SimpleAttributeSet();
        StyleConstants.setForeground(attrs, color);
        StyleConstants.setItalic(attrs, true);
        try {
            doc.insertString(doc.getLength(), "\u2022 " + text + "\n", attrs);
        } catch (BadLocationException ignored) {
            // The document cannot shrink; nothing sensible to do.
        }
        chatPane.setCaretPosition(doc.getLength());
    }

    private void setStatus(String text, Color color) {
        status.setText(text);
        status.setForeground(color);
    }
}
