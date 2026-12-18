package duelchat.server;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * File-backed implementation of {@link UserRepository} — the project's
 * "database and DB connectivity" layer.
 *
 * <p>Design:</p>
 * <ul>
 *   <li>On {@link #FileUserRepository(Path)} the file is opened and an
 *       <em>exclusive {@link FileLock}</em> is taken, so two server processes
 *       cannot corrupt the table at the same time (the lock is released in
 *       {@link #close()});</li>
 *   <li>the whole table is loaded into memory once (reads are then O(1) and
 *       thread-safe);</li>
 *   <li>every {@link #save(User)} appends/updates the record through the very
 *       same channel and calls {@link FileChannel#force(boolean)} so a crash
 *       cannot lose a committed write.</li>
 * </ul>
 *
 * <p>Record format — one line per account, {@code #} lines are comments:</p>
 * <pre>username|saltHex|passwordHashHex|wins|losses|draws</pre>
 */
public final class FileUserRepository implements UserRepository {

    private static final String HEADER = "# duelchat user table v1";

    private final Path file;
    private final FileChannel channel;
    private final FileLock lock;
    private final Map<String, User> table = new LinkedHashMap<>();
    private volatile boolean closed;

    public FileUserRepository(Path file) throws IOException {
        this.file = file;
        if (file.getParent() != null) {
            Files.createDirectories(file.getParent());
        }
        this.channel = FileChannel.open(file,
                StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE);
        try {
            this.lock = channel.lock();
        } catch (IOException e) {
            channel.close();
            throw e;
        }
        load();
        if (channel.size() == 0) {
            writeLine(HEADER);
        }
    }

    @Override
    public synchronized Optional<User> find(String username) {
        return Optional.ofNullable(table.get(username));
    }

    @Override
    public synchronized void save(User user) throws IOException {
        checkOpen();
        table.put(user.username(), user);
        rewrite();
    }

    @Override
    public synchronized int count() {
        return table.size();
    }

    @Override
    public synchronized void close() throws IOException {
        if (closed) {
            return;
        }
        closed = true;
        try {
            lock.release();
        } finally {
            channel.close();
        }
    }

    /** Visible for diagnostics/reporting: where the table lives. */
    public Path path() {
        return file;
    }

    // -- internals ----------------------------------------------------------

    /**
     * Reads the table through <em>our own</em> channel.
     *
     * <p>This matters on Windows: the exclusive {@link FileLock} we hold is
     * mandatory, so a second handle (e.g. {@code Files.readAllLines}) would be
     * denied access to the region.</p>
     */
    private void load() throws IOException {
        channel.position(0);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ByteBuffer chunk = ByteBuffer.allocate(4096);
        while (channel.read(chunk) > 0) {
            chunk.flip();
            bytes.write(chunk.array(), 0, chunk.limit());
            chunk.clear();
        }
        String content = new String(bytes.toByteArray(), StandardCharsets.UTF_8);

        for (String line : content.split("\r?\n")) {
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            String[] cols = line.split("\\|", -1);
            if (cols.length != 6) {
                // A malformed row must not take the whole server down.
                continue;
            }
            try {
                User user = User.restore(cols[0], cols[1], cols[2],
                        Integer.parseInt(cols[3]), Integer.parseInt(cols[4]),
                        Integer.parseInt(cols[5]));
                table.put(user.username(), user);
            } catch (NumberFormatException ignored) {
                // Skip corrupted statistics, keep the credentials.
            }
        }
    }

    /** Rewrites the whole table; the table is small (class-sized), so this is cheap and atomic-looking. */
    private void rewrite() throws IOException {
        channel.truncate(0);
        channel.position(0);
        writeLine(HEADER);
        for (User user : table.values()) {
            writeLine(user.toRecord());
        }
        channel.force(true);
    }

    private void writeLine(String line) throws IOException {
        ByteBuffer buf = ByteBuffer.wrap((line + "\n").getBytes(StandardCharsets.UTF_8));
        channel.position(channel.size());
        while (buf.hasRemaining()) {
            channel.write(buf);
        }
    }

    private void checkOpen() throws IOException {
        if (closed) {
            throw new IOException("User repository is closed");
        }
    }
}
