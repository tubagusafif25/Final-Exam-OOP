package duelchat.server;

import java.io.IOException;
import java.util.Optional;

/**
 * The persistence boundary of the server.
 *
 * <p>Nothing above this line knows whether accounts live in a file, a SQL
 * database or a mock: the GUI-facing behaviour of the server is written against
 * this interface only, which is what makes {@code MemoryUserRepository} (used
 * by the tests) a drop-in replacement for {@link FileUserRepository}.</p>
 */
public interface UserRepository {

    /**
     * @return the account with this username, or empty if it does not exist.
     */
    Optional<User> find(String username);

    /**
     * Inserts or updates the record for {@code user}.
     *
     * @throws IOException if the backing storage cannot be written
     */
    void save(User user) throws IOException;

    /** @return how many accounts are stored. */
    int count();

    /** Releases locks/handles held by the storage. */
    void close() throws IOException;
}
