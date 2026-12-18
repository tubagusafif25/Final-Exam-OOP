package duelchat.server;

import duelchat.common.Message;
import duelchat.common.MessageType;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * A running Tic-Tac-Toe match between exactly two {@link ClientHandler}s.
 *
 * <p>Lifecycle: {@link #start()} → {@link #handleMove} … → {@link #finish} →
 * (optional) {@link #rematch} → {@link #start()} again, or {@link #leaveGame}
 * / a disconnect dissolves it. All mutating entry points are {@code synchronized}
 * because both player threads call into the same object concurrently.</p>
 */
public final class GameSession {

    public static final String RESULT_WIN = "WIN";
    public static final String RESULT_DRAW = "DRAW";

    private final GameServer server;
    private final ClientHandler playerX;
    private final ClientHandler playerO;
    private final TicTacToe board = new TicTacToe();
    private final Set<ClientHandler> rematchVotes =
            Collections.newSetFromMap(new IdentityHashMap<>());

    private char starter = TicTacToe.CROSS;
    private boolean finished;
    private int round = 1;

    public GameSession(GameServer server, ClientHandler playerX, ClientHandler playerO) {
        this.server = server;
        this.playerX = playerX;
        this.playerO = playerO;
    }

    // -- lifecycle ----------------------------------------------------------

    /** Announces the round to both players and publishes the initial board. */
    public synchronized void start() {
        sendGameStart(playerX);
        sendGameStart(playerO);
        broadcastBoard(turnName() + " to move");
        server.log("game round " + round + ": " + playerX.username() + " (X) vs "
                + playerO.username() + " (O)");
    }

    public synchronized void handleMove(ClientHandler player, int row, int col)
            throws CommandException {
        char symbol = requirePlayer(player);
        if (finished) {
            throw new CommandException("The game is already over");
        }
        if (board.turn() != symbol) {
            throw new CommandException("It is not your turn");
        }
        try {
            board.play(row, col, symbol);
        } catch (IllegalArgumentException e) {
            throw new CommandException(e.getMessage());
        }
        server.log(player.username() + " played " + row + "," + col
                + " -> board " + board.toWire() + ", turn " + board.turn());

        char winner = board.winner();
        if (winner != TicTacToe.EMPTY) {
            broadcastBoard("Three in a row!");
            finish(usernameOf(winner), "three in a row");
        } else if (board.isFull()) {
            broadcastBoard("Board is full");
            finish(null, "board is full");
        } else {
            broadcastBoard(turnName() + " to move");
        }
    }

    /**
     * Vote to play another round. Both players must ask for it; the starter
     * alternates so nobody always opens.
     */
    public synchronized void rematch(ClientHandler player) throws CommandException {
        requirePlayer(player);
        if (!finished) {
            throw new CommandException("The game is not over yet");
        }
        rematchVotes.add(player);
        if (rematchVotes.size() < 2) {
            opponentOf(player).send(new Message(MessageType.GAME_EVENT,
                    player.username() + " wants a rematch, waiting for you"));
            player.send(new Message(MessageType.GAME_EVENT, "Rematch requested, waiting for opponent"));
            return;
        }
        rematchVotes.clear();
        finished = false;
        starter = (starter == TicTacToe.CROSS) ? TicTacToe.NOUGHT : TicTacToe.CROSS;
        board.reset(starter);
        round++;
        start();
    }

    /** Abandons a game in progress: the opponent wins. */
    public synchronized void forfeit(ClientHandler player) throws CommandException {
        requirePlayer(player);
        if (finished) {
            throw new CommandException("The game is already over");
        }
        finish(opponentOf(player).username(), player.username() + " forfeited");
    }

    /** Leaves a finished game and returns both players to the lobby. */
    public synchronized void leaveGame(ClientHandler player) throws CommandException {
        requirePlayer(player);
        if (!finished) {
            throw new CommandException("Use FORFEIT to abandon a game in progress");
        }
        dissolve(player.username() + " returned to the lobby");
    }

    /**
     * Called by the server when a player's connection dies.
     * The survivor wins if the match was live, and is notified otherwise.
     */
    public synchronized void opponentLeft(ClientHandler player) {
        if (player != playerX && player != playerO) {
            return;
        }
        if (!finished) {
            finish(opponentOf(player).username(), player.username() + " disconnected");
        } else {
            dissolve(player.username() + " left the lobby");
        }
    }

    // -- helpers ------------------------------------------------------------

    public boolean isFinished() {
        return finished;
    }

    public boolean involves(ClientHandler player) {
        return player == playerX || player == playerO;
    }

    public ClientHandler opponentOf(ClientHandler player) {
        if (player == playerX) {
            return playerO;
        }
        if (player == playerO) {
            return playerX;
        }
        throw new IllegalArgumentException("Not a player of this game");
    }

    private void sendGameStart(ClientHandler player) {
        char symbol = (player == playerX) ? TicTacToe.CROSS : TicTacToe.NOUGHT;
        boolean yourTurn = board.turn() == symbol;
        player.send(new Message(MessageType.GAME_START,
                String.valueOf(symbol),
                opponentOf(player).username(),
                yourTurn ? "1" : "0"));
    }

    private void broadcastBoard(String status) {
        Message boardMessage = new Message(MessageType.BOARD,
                board.toWire(), String.valueOf(board.turn()), status);
        playerX.send(boardMessage);
        playerO.send(boardMessage);
    }

    /** Shared exit path for a win, a draw and every forfeit variant. */
    private void finish(String winnerUsername, String reason) {
        if (finished) {
            return;
        }
        finished = true;
        rematchVotes.clear();

        String result = (winnerUsername == null) ? RESULT_DRAW : RESULT_WIN;
        String winnerArg = (winnerUsername == null) ? "-" : winnerUsername;
        server.recordResult(playerX, playerO,
                (winnerUsername == null) ? null
                        : winnerUsername.equals(playerX.username()) ? playerX : playerO);

        Message over = new Message(MessageType.GAME_OVER, result, winnerArg, reason);
        playerX.send(over);
        playerO.send(over);
        server.log("game over: " + result + " " + winnerArg + " (" + reason + ")");
    }

    private void dissolve(String reason) {
        Message notice = new Message(MessageType.GAME_CLOSED, reason);
        playerX.send(notice);
        playerO.send(notice);
        playerX.setGame(null);
        playerO.setGame(null);
        rematchVotes.clear();
    }

    private char requirePlayer(ClientHandler player) throws CommandException {
        if (player == playerX) {
            return TicTacToe.CROSS;
        }
        if (player == playerO) {
            return TicTacToe.NOUGHT;
        }
        throw new CommandException("You are not part of this game");
    }

    private String usernameOf(char symbol) {
        return (symbol == TicTacToe.CROSS) ? playerX.username() : playerO.username();
    }

    private String turnName() {
        return usernameOf(board.turn());
    }
}
