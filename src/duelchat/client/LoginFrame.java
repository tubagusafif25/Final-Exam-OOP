package duelchat.client;

import duelchat.common.Message;
import duelchat.common.MessageType;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.io.IOException;

/**
 * Login / registration window. Establishes the connection, authenticates, and
 * hands the live {@link ClientConnection} over to the {@link LobbyFrame}.
 */
public final class LoginFrame extends JFrame implements ClientConnection.Listener {

    private static final long serialVersionUID = 1L;

    private static final Color OK_COLOR = new Color(0, 128, 0);
    private static final Color ERR_COLOR = new Color(178, 34, 34);

    private final JTextField hostField;
    private final JSpinner portField;
    private final JTextField usernameField = new JTextField(14);
    private final JPasswordField passwordField = new JPasswordField(14);
    private final JLabel status = new JLabel("Enter your credentials");
    private final JButton loginButton = new JButton("Log in");
    private final JButton registerButton = new JButton("Register");

    private ClientConnection connection;
    private boolean openingLobby;

    public LoginFrame(String host, int port) {
        super("DuelChat — Log in");
        this.hostField = new JTextField(host, 12);
        this.portField = new JSpinner(new SpinnerNumberModel(port, 1, 65535, 1));

        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLayout(new BorderLayout(8, 8));

        JLabel title = new JLabel("DuelChat — Chat & Tic-Tac-Toe Arena");
        title.setBorder(BorderFactory.createEmptyBorder(10, 10, 0, 10));
        add(title, BorderLayout.NORTH);

        JPanel form = new JPanel(new GridLayout(0, 2, 8, 8));
        form.setBorder(BorderFactory.createEmptyBorder(10, 14, 6, 14));
        form.add(new JLabel("Server host:"));
        form.add(hostField);
        form.add(new JLabel("Port:"));
        form.add(portField);
        form.add(new JLabel("Username:"));
        form.add(usernameField);
        form.add(new JLabel("Password:"));
        form.add(passwordField);
        add(form, BorderLayout.CENTER);

        JPanel south = new JPanel(new BorderLayout(8, 8));
        JPanel buttons = new JPanel();
        buttons.add(loginButton);
        buttons.add(registerButton);
        south.setBorder(BorderFactory.createEmptyBorder(4, 14, 12, 14));
        south.add(buttons, BorderLayout.NORTH);

        status.setOpaque(true);
        status.setBorder(BorderFactory.createEmptyBorder(0, 2, 0, 2));
        south.add(status, BorderLayout.SOUTH);
        add(south, BorderLayout.SOUTH);

        loginButton.addActionListener(e -> connect(false));
        registerButton.addActionListener(e -> connect(true));
        getRootPane().setDefaultButton(loginButton);

        setSize(new Dimension(380, 260));
        setLocationRelativeTo(null);
    }

    // -- actions ------------------------------------------------------------

    private void connect(boolean register) {
        setStatus("Connecting\u2026", Color.DARK_GRAY);
        setBusy(true);

        String host = hostField.getText().trim();
        int port = ((Number) portField.getValue()).intValue();

        try {
            connection = new ClientConnection(host, port);
        } catch (IOException e) {
            setStatus("Cannot reach " + host + ":" + port + " \u2014 " + e.getMessage(), ERR_COLOR);
            setBusy(false);
            return;
        }
        connection.setListener(this);

        String username = usernameField.getText().trim();
        String password = new String(passwordField.getPassword());
        Message credentials = register
                ? new Message(MessageType.REGISTER, username, password)
                : new Message(MessageType.LOGIN, username, password);
        connection.sendQuietly(credentials);
    }

    /** Reader-thread callback → EDT. */
    @Override
    public void onMessage(Message message) {
        SwingUtilities.invokeLater(() -> handle(message));
    }

    @Override
    public void onClosed(String reason) {
        SwingUtilities.invokeLater(() -> {
            if (openingLobby) {
                return; // normal hand-over to the lobby window
            }
            setStatus(reason, ERR_COLOR);
            setBusy(false);
            connection = null;
        });
    }

    private void handle(Message message) {
        switch (message.type()) {
            case OK: {
                String code = message.arg(0);
                if (!code.equals("REGISTERED") && !code.equals("LOGGED_IN")) {
                    return;
                }
                openLobby(message.arg(1));
                break;
            }
            case ERR:
                setStatus(message.arg(0), ERR_COLOR);
                setBusy(false);
                if (connection != null) {
                    connection.close();
                    connection = null;
                }
                break;
            default:
                // USERS/JOIN/MESSAGE before the lobby exists: ignore.
                break;
        }
    }

    private void openLobby(String username) {
        if (openingLobby || connection == null) {
            return;
        }
        openingLobby = true;
        LobbyFrame lobby = new LobbyFrame(connection, username,
                hostField.getText().trim() + ":" + ((Number) portField.getValue()).intValue());
        lobby.setVisible(true);
        dispose();
    }

    private void setStatus(String text, Color color) {
        status.setText(" " + text);
        status.setForeground(color);
    }

    private void setBusy(boolean busy) {
        loginButton.setEnabled(!busy);
        registerButton.setEnabled(!busy);
        if (busy) {
            setStatus("Connecting\u2026", Color.DARK_GRAY);
        }
    }

    /** Unused here, but the interface is shared with {@link LobbyFrame}. */
    static void showError(java.awt.Component parent, String text) {
        JOptionPane.showMessageDialog(parent, text, "DuelChat", JOptionPane.ERROR_MESSAGE);
    }
}
