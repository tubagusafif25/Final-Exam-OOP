package livequiz.server;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Test stub for {@link Scheduler}: a clock that only moves when the test says so.
 * {@link #advance} runs every task that falls due, in time order, on the test thread,
 * so a test of a 20-second question runs in microseconds and always gives the same result.
 */
public final class FakeScheduler implements Scheduler {

    private static final class Task implements Cancellable {
        final long dueAt;
        final long order;
        final Runnable action;
        boolean cancelled;

        Task(long dueAt, long order, Runnable action) {
            this.dueAt = dueAt;
            this.order = order;
            this.action = action;
        }

        @Override
        public void cancel() {
            cancelled = true;
        }
    }

    private final List<Task> tasks = new ArrayList<>();
    private long now = 1_000_000;
    private long counter;

    @Override
    public synchronized long now() {
        return now;
    }

    @Override
    public synchronized Cancellable schedule(Runnable task, long delayMs) {
        Task t = new Task(now + Math.max(0, delayMs), counter++, task);
        tasks.add(t);
        return t;
    }

    /** Moves the clock forward by {@code ms}, running each task that becomes due. */
    public void advance(long ms) {
        long target;
        synchronized (this) {
            target = now + ms;
        }
        while (true) {
            Task next;
            synchronized (this) {
                next = tasks.stream()
                        .filter(t -> !t.cancelled && t.dueAt <= target)
                        .min(Comparator.<Task>comparingLong(t -> t.dueAt).thenComparingLong(t -> t.order))
                        .orElse(null);
                if (next == null) {
                    now = target;
                    return;
                }
                tasks.remove(next);
                now = next.dueAt;
            }
            next.action.run();
        }
    }

    /** Tasks still waiting to run. */
    public synchronized long pending() {
        return tasks.stream().filter(t -> !t.cancelled).count();
    }
}
