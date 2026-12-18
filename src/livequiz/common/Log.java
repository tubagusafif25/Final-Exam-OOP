package livequiz.common;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/** Minimal timestamped console logging, so the server log can be read as evidence in the report. */
public final class Log {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");
    private static volatile boolean quiet;

    private Log() {
    }

    /** Silences info lines (used by load tests that would otherwise print thousands). */
    public static void setQuiet(boolean value) {
        quiet = value;
    }

    public static void info(String source, String text) {
        if (!quiet) {
            System.out.println(LocalTime.now().format(TIME) + " [" + source + "] " + text);
        }
    }

    public static void warn(String source, String text) {
        System.err.println(LocalTime.now().format(TIME) + " [" + source + "] WARN " + text);
    }
}
