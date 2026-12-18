package duelchat.server;

/**
 * Pure Tic-Tac-Toe rules — no sockets, no threads, no I/O.
 *
 * <p>Keeping the rules in their own class is what makes them unit-testable in
 * isolation (see {@code duelchat.stubs.ScriptedClient} / the report's test
 * cases): {@link GameSession} is tested against a real {@code TicTacToe}, and
 * {@code TicTacToe} is tested directly with synthetic boards.</p>
 */
public final class TicTacToe {

    public static final char EMPTY = '.';
    public static final char CROSS = 'X';
    public static final char NOUGHT = 'O';

    private static final int SIZE = 3;
    private static final int[][] WIN_LINES = {
            {0, 1, 2}, {3, 4, 5}, {6, 7, 8},   // rows
            {0, 3, 6}, {1, 4, 7}, {2, 5, 8},   // columns
            {0, 4, 8}, {2, 4, 6}               // diagonals
    };

    private final char[] cells = new char[SIZE * SIZE];
    private char turn = CROSS;

    public TicTacToe() {
        reset();
    }

    /** Clears the board and lets {@code starter} open the round. */
    public void reset(char starter) {
        java.util.Arrays.fill(cells, EMPTY);
        turn = starter;
    }

    public void reset() {
        reset(CROSS);
    }

    public char turn() {
        return turn;
    }

    /**
     * Plays {@code symbol} at {@code row}/{@code col} and passes the turn.
     *
     * @throws IllegalArgumentException on out-of-range cells, occupied cells
     *                                  or playing out of turn
     */
    public void play(int row, int col, char symbol) {
        checkRange(row, col);
        if (symbol != turn) {
            throw new IllegalArgumentException("It is " + turn + "'s turn");
        }
        int index = row * SIZE + col;
        if (cells[index] != EMPTY) {
            throw new IllegalArgumentException("Cell is occupied");
        }
        cells[index] = symbol;
        turn = (turn == CROSS) ? NOUGHT : CROSS;
    }

    public char cell(int row, int col) {
        checkRange(row, col);
        return cells[row * SIZE + col];
    }

    /** @return the winner ({@code X} or {@code O}), or {@link #EMPTY} if none yet. */
    public char winner() {
        for (int[] line : WIN_LINES) {
            char a = cells[line[0]];
            if (a != EMPTY && a == cells[line[1]] && a == cells[line[2]]) {
                return a;
            }
        }
        return EMPTY;
    }

    public boolean isFull() {
        for (char c : cells) {
            if (c == EMPTY) {
                return false;
            }
        }
        return true;
    }

    public boolean isDecided() {
        return winner() != EMPTY || isFull();
    }

    /** Wire form: 9 characters, e.g. {@code "XXO.O...."}; newest move is not marked. */
    public String toWire() {
        return new String(cells);
    }

    private void checkRange(int row, int col) {
        if (row < 0 || row >= SIZE || col < 0 || col >= SIZE) {
            throw new IllegalArgumentException("Move out of range: " + row + "," + col);
        }
    }
}
