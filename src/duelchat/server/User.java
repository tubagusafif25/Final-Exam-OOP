package duelchat.server;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;

/**
 * A registered account: credentials plus game statistics.
 *
 * <p>Passwords are never stored. {@link User#create} generates a random 16-byte
 * salt, derives a SHA-256 hash of {@code salt + password} and keeps only the
 * hex forms, so the persistence layer can be inspected without leaking
 * anything.</p>
 */
public final class User {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final String username;
    private final String saltHex;
    private final String passwordHashHex;
    private int wins;
    private int losses;
    private int draws;

    private User(String username, String saltHex, String passwordHashHex,
                 int wins, int losses, int draws) {
        this.username = username;
        this.saltHex = saltHex;
        this.passwordHashHex = passwordHashHex;
        this.wins = wins;
        this.losses = losses;
        this.draws = draws;
    }

    /** Creates a brand-new account with freshly generated salt. */
    public static User create(String username, String password) {
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        String saltHex = toHex(salt);
        return new User(username, saltHex, hash(password, saltHex), 0, 0, 0);
    }

    /** Rebuilds an account from a stored record (used by the repository). */
    public static User restore(String username, String saltHex, String passwordHashHex,
                               int wins, int losses, int draws) {
        return new User(username, saltHex, passwordHashHex, wins, losses, draws);
    }

    public boolean matchesPassword(String password) {
        return passwordHashHex.equals(hash(password, saltHex));
    }

    public String username() {
        return username;
    }

    public String saltHex() {
        return saltHex;
    }

    public String passwordHashHex() {
        return passwordHashHex;
    }

    public int wins() {
        return wins;
    }

    public int losses() {
        return losses;
    }

    public int draws() {
        return draws;
    }

    public void recordWin() {
        wins++;
    }

    public void recordLoss() {
        losses++;
    }

    public void recordDraw() {
        draws++;
    }

    /** {@code username|salt|hash|wins|losses|draws} — one line of the user table. */
    public String toRecord() {
        return String.join("|", username, saltHex, passwordHashHex,
                Integer.toString(wins), Integer.toString(losses), Integer.toString(draws));
    }

    @Override
    public String toString() {
        return username + " (" + wins + "W-" + losses + "L-" + draws + "D)";
    }

    private static String hash(String password, String saltHex) {
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            byte[] digest = sha.digest(
                    (saltHex + password).getBytes(StandardCharsets.UTF_8));
            return toHex(digest);
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 is mandated by the platform; this cannot happen.
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
