package livequiz.dev;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.file.Files;

import javax.swing.SwingUtilities;

import livequiz.client.App;
import livequiz.client.net.ServerConnection;
import livequiz.client.ui.Theme;
import livequiz.common.LineChannel;

/**
 * Screenshots of the failure handling: the host's connection drops mid-question
 * (players see "paused", the host reconnects by itself), then the whole server
 * goes down (clients retry, then say so and offer "Try again").
 * The script running this kills and restarts the server when told to by files.
 * Usage: {@code FailureTour PORT OUT_DIR}.
 */
public final class FailureTour {

    private FailureTour() {
    }

    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(args[0]);
        File out = new File(args[1]);
        out.mkdirs();
        java.util.prefs.Preferences prefs = java.util.prefs.Preferences.userNodeForPackage(App.class);
        prefs.put("host", "localhost");
        prefs.putInt("port", port);
        prefs.putBoolean("serverChosen", true);
        Theme.install();

        App[] apps = new App[2];
        SwingUtilities.invokeAndWait(() -> apps[0] = new App());
        App host = apps[0];
        ScreenshotTour.pause(1000);
        ScreenshotTour.click(host, "Host a game");
        ScreenshotTour.pause(1200);
        ScreenshotTour.click(host, "Host");
        ScreenshotTour.pause(1200);
        String pin = ScreenshotTour.findLabelText(host, s -> s.startsWith("PIN ")).substring(4).trim();

        SwingUtilities.invokeAndWait(() -> apps[1] = new App());
        App player = apps[1];
        ScreenshotTour.pause(800);
        ScreenshotTour.type(player, "Game PIN, 4 digits", pin);
        ScreenshotTour.type(player, "Nickname", "Rina");
        ScreenshotTour.click(player, "Join game");
        ScreenshotTour.pause(1200);
        ScreenshotTour.click(host, "Start game  \u2192");
        ScreenshotTour.pause(4500); // countdown, then the question

        // 1. The host's network drops for a moment.
        dropConnection(host);
        ScreenshotTour.pause(500);
        ScreenshotTour.shot(player, out, "20-player-paused");
        ScreenshotTour.shot(host, out, "21-host-reconnecting");
        ScreenshotTour.pause(2500);
        ScreenshotTour.shot(host, out, "22-host-back-online");
        ScreenshotTour.shot(player, out, "23-player-resumed");

        // 2. The server goes down.
        Files.writeString(new File(out, "kill.txt").toPath(), "now");
        ScreenshotTour.pause(3000);
        ScreenshotTour.shot(player, out, "24-player-server-down-retrying");
        ScreenshotTour.pause(31_000);
        ScreenshotTour.shot(player, out, "25-player-server-lost");

        // 3. The server comes back (empty): "Try again" reconnects, the old game is gone.
        Files.writeString(new File(out, "restart.txt").toPath(), "now");
        ScreenshotTour.pause(3000);
        ScreenshotTour.click(player, "Try again");
        ScreenshotTour.pause(1500);
        ScreenshotTour.shot(player, out, "26-player-game-gone");
        System.out.println("FAILURE TOUR DONE");
        System.exit(0);
    }

    /** Closes the client's socket as if the network failed, without saying goodbye. */
    private static void dropConnection(App app) throws Exception {
        ServerConnection connection = app.connection();
        Field f = ServerConnection.class.getDeclaredField("channel");
        f.setAccessible(true);
        LineChannel channel = (LineChannel) f.get(connection);
        channel.close("Simulated network failure");
    }
}
