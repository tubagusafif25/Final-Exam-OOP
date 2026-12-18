package livequiz.server;

/**
 * The clock and timer a {@link GameRoom} uses. Production code uses
 * {@link ExecutorScheduler}; unit tests use a manual fake so time can be moved
 * forward instantly and every test runs in milliseconds with the same result.
 */
public interface Scheduler {

    /** Current time in milliseconds. */
    long now();

    /** Runs {@code task} once after {@code delayMs}. */
    Cancellable schedule(Runnable task, long delayMs);

    /** A scheduled task that can still be stopped. */
    interface Cancellable {
        void cancel();
    }
}
