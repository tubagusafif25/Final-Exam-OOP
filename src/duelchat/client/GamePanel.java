package duelchat.client;

import duelchat.common.Message;
import duelchat.common.MessageType;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.function.Consumer;

/**
 * The Tic-Tac-Toe board and its controls.
 *
 * <p>The panel never talks to the network directly: it is handed a
 * {@code Consumer<Message>} that pushes frames to the server, which keeps the
 * widget reusable (and testable) in isolation.</p>
 */
public final class GamePanel extends JPanel {

    private static final long serialVersionUID = 1L;

    private static final Color IDLE = new Color(245, 245, 245);
    private static final Color WIN = new Color(220, 245, 220);
    private static final Color LOSE = new Color(250, 225, 225);

    private final Consumer<Message> sender;
    private final JButton[][] cells = new JButton[3][3];
    private final JLabel titleLabel = new JLabel("No active game", JLabel.CENTER);
    private final JLabel statusLabel = new JLabel("Invite someone to start", JLabel.CENTER);
    private final JButton rematchButton = new JButton("Rematch");
    private final JButton forfeitButton = new JButton("Forfeit");
    private final JButton leaveButton = new JButton("Back to lobby");

    private char mySymbol = ' ';
    private String opponent = "";
    private boolean active;

    public GamePanel(Consumer<Message> sender) {
        super(new BorderLayout(6, 6));
        this.sender = sender;

        setBorder(BorderFactory.createTitledBorder("Tic-Tac-Toe"));
        setPreferredSize(new Dimension(300, 420));

        JPanel board = new JPanel(new GridLayout(3, 3, 4, 4));
        board.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        Font font = titleLabel.getFont().deriveFont(Font.BOLD, 28f);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                JButton cell = new JButton();
                cell.setFont(font);
                cell.setFocusPainted(false);
                cell.setBackground(IDLE);
                final int r = row;
                final int c = col;
                cell.addActionListener(e -> sender.accept(
                        new Message(MessageType.MOVE, Integer.toString(r), Integer.toString(c))));
                cells[row][col] = cell;
                board.add(cell);
            }
        }
        add(board, BorderLayout.CENTER);

        JPanel header = new JPanel(new BorderLayout());
        header.add(titleLabel, BorderLayout.NORTH);
        header.add(statusLabel, BorderLayout.SOUTH);
        add(header, BorderLayout.NORTH);

        JPanel controls = new JPanel(new GridLayout(1, 0, 6, 0));
        controls.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        rematchButton.addActionListener(e -> sender.accept(new Message(MessageType.REMATCH)));
        forfeitButton.addActionListener(e -> sender.accept(new Message(MessageType.FORFEIT)));
        leaveButton.addActionListener(e -> sender.accept(new Message(MessageType.LEAVE_GAME)));
        leaveButton.setToolTipText("Leave the match and go back to the chat lobby");
        leaveButton.setText("Lobby");
        controls.add(rematchButton);
        controls.add(forfeitButton);
        controls.add(leaveButton);
        add(controls, BorderLayout.SOUTH);

        setIdleState();
    }

    // -- server callbacks (already on the EDT) ------------------------------

    /** {@code GAME_START|symbol|opponent|yourTurn} */
    public void onGameStart(String symbol, String opponentName, boolean yourTurn) {
        this.mySymbol = symbol.charAt(0);
        this.opponent = opponentName;
        this.active = true;

        titleLabel.setText("You are " + symbol + " vs " + opponentName);
        statusLabel.setText(yourTurn ? "Your turn" : opponentName + "'s turn");
        statusLabel.setForeground(Color.DARK_GRAY);

        rematchButton.setEnabled(false);
        forfeitButton.setEnabled(true);
        leaveButton.setEnabled(false);
        setBoardEnabled(yourTurn);
        repaint();
    }

    /** {@code BOARD|cells|turn|status} */
    public void onBoard(String wireCells, char turn, String status) {
        for (int i = 0; i < 9 && i < wireCells.length(); i++) {
            JButton cell = cells[i / 3][i % 3];
            char value = wireCells.charAt(i);
            cell.setText(value == '.' ? "" : String.valueOf(value));
            cell.setBackground(value == mySymbol && value != '.' ? WIN : IDLE);
        }
        statusLabel.setText(status);
        statusLabel.setForeground(Color.DARK_GRAY);
        setBoardEnabled(active && turn == mySymbol);
    }

    /** {@code GAME_OVER|result|winner|reason} */
    public void onGameOver(String result, String winner, String reason) {
        active = false;
        setBoardEnabled(false);
        forfeitButton.setEnabled(false);
        rematchButton.setEnabled(true);
        leaveButton.setEnabled(true);

        if (result.equals("DRAW")) {
            statusLabel.setText("Draw \u2014 " + reason);
            statusLabel.setForeground(new Color(150, 100, 0));
        } else if (winner.equals(opponent)) {
            statusLabel.setText("You lost \u2014 " + reason);
            statusLabel.setForeground(LOSE.darker());
        } else {
            statusLabel.setText("You won \u2014 " + reason);
            statusLabel.setForeground(new Color(0, 110, 0));
        }
    }

    /** {@code GAME_EVENT|text} — rematch progress, opponent left, ... */
    public void onGameEvent(String text) {
        statusLabel.setText(text);
        statusLabel.setForeground(Color.DARK_GRAY);
    }

    /** The match was dissolved (opponent logged out, both returned to lobby). */
    public void onGameClosed() {
        setIdleState();
    }

    // -- helpers ------------------------------------------------------------

    private void setIdleState() {
        active = false;
        mySymbol = ' ';
        titleLabel.setText("No active game");
        statusLabel.setText("Invite someone to start");
        statusLabel.setForeground(Color.DARK_GRAY);
        for (JButton[] row : cells) {
            for (JButton cell : row) {
                cell.setText("");
                cell.setBackground(IDLE);
            }
        }
        setBoardEnabled(false);
        rematchButton.setEnabled(false);
        forfeitButton.setEnabled(false);
        leaveButton.setEnabled(false);
    }

    private void setBoardEnabled(boolean enabled) {
        for (JButton[] row : cells) {
            for (JButton cell : row) {
                boolean free = cell.getText().isEmpty();
                cell.setEnabled(enabled && free);
            }
        }
    }

    /** Convenience for callers that may already be on the EDT. */
    public static void runOnEdt(Runnable task) {
        if (SwingUtilities.isEventDispatchThread()) {
            task.run();
        } else {
            SwingUtilities.invokeLater(task);
        }
    }
}
