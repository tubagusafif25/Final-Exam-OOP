package livequiz.client.ui;

import java.util.function.DoubleConsumer;

import javax.swing.Timer;

/**
 * Tiny animation helper on the Swing event thread. Animations are short (under a
 * second) and only show change, such as rows moving to a new rank. They switch off
 * when the JVM is started with {@code -Dlivequiz.reducedMotion=true}.
 */
public final class Anim {

    private static final int FRAME_MS = 16;

    private Anim() {
    }

    public static boolean reducedMotion() {
        return Boolean.getBoolean("livequiz.reducedMotion");
    }

    /**
     * Calls {@code frame} with an eased progress from 0 to 1 over {@code durationMs},
     * then {@code done} (may be null). Returns the timer so a caller can stop it early.
     */
    public static Timer run(int durationMs, DoubleConsumer frame, Runnable done) {
        if (reducedMotion() || durationMs <= 0) {
            frame.accept(1.0);
            if (done != null) {
                done.run();
            }
            return null;
        }
        long start = System.nanoTime();
        Timer timer = new Timer(FRAME_MS, null);
        timer.addActionListener(e -> {
            double t = (System.nanoTime() - start) / 1_000_000.0 / durationMs;
            if (t >= 1) {
                timer.stop();
                frame.accept(1.0);
                if (done != null) {
                    done.run();
                }
            } else {
                frame.accept(easeOutCubic(t));
            }
        });
        timer.setInitialDelay(0);
        timer.start();
        return timer;
    }

    public static double easeOutCubic(double t) {
        double u = 1 - Math.max(0, Math.min(1, t));
        return 1 - u * u * u;
    }

    /** Overshoots a little, then settles: used for "pop in" effects. */
    public static double easeOutBack(double t) {
        double c1 = 1.70158;
        double c3 = c1 + 1;
        double u = Math.max(0, Math.min(1, t)) - 1;
        return 1 + c3 * u * u * u + c1 * u * u;
    }

    public static void stop(Timer timer) {
        if (timer != null) {
            timer.stop();
        }
    }
}
