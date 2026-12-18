package livequiz.dev;

import java.awt.Component;
import java.awt.Container;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

import javax.imageio.ImageIO;
import javax.swing.AbstractButton;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.text.JTextComponent;

import livequiz.client.App;
import livequiz.client.ui.Theme;

/**
 * Drives two real client windows (a host and a player) through a whole game by
 * clicking their buttons, and saves a screenshot of every screen. Used to check
 * the GUI and to make the report's figures. Needs a server on the given port and
 * optionally bots: {@code ScreenshotTour PORT OUT_DIR}.
 */
public final class ScreenshotTour {

    private ScreenshotTour() {
    }

    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(args[0]);
        File out = new File(args[1]);
        out.mkdirs();
        java.util.prefs.Preferences prefs = java.util.prefs.Preferences.userNodeForPackage(App.class);
        prefs.put("host", "localhost");
        prefs.putInt("port", port);
        prefs.putBoolean("serverChosen", true);
        prefs.put("name", "Afif");
        Theme.install();

        App host = onEdt(App::new);
        pause(1200);
        shot(host, out, "01-home");

        click(host, "Host a game");
        pause(1500);
        shot(host, out, "02-library");

        click(host, "Edit");
        pause(1200);
        shot(host, out, "03-editor");
        click(host, "\u2190  Quizzes");
        pause(1000);

        click(host, "Game history");
        pause(1200);
        shot(host, out, "04-history");
        click(host, "\u2190  Quizzes");
        pause(1000);

        click(host, "Host");
        pause(1500);
        String pin = findLabelText(host, s -> s.startsWith("PIN ")).substring(4).trim();
        System.out.println("PIN=" + pin);
        new File(out, "pin.txt").getParentFile().mkdirs();
        java.nio.file.Files.writeString(new File(out, "pin.txt").toPath(), pin);

        App player = onEdt(App::new);
        pause(800);
        type(player, "Game PIN, 4 digits", pin);
        type(player, "Nickname", "Afif");
        shot(player, out, "05-player-home-filled");
        click(player, "Join game");
        pause(1500);
        SwingUtilities.invokeAndWait(() -> {
        });
        type(player, "Chat message", "Hi everyone! Ready?");
        click(player, "Send");
        pause(400);
        pause(7000); // bots join meanwhile
        for (String name : new String[] {"React: Applause", "React: Fire", "React: Love", "React: Wow"}) {
            click(player, null, b -> name.equals(b.getAccessibleContext().getAccessibleName()));
            pause(150);
        }
        pause(700);
        shot(host, out, "06-host-lobby");
        shot(player, out, "07-player-lobby");

        click(host, "Start game  \u2192");
        pause(1500);
        shot(host, out, "08-host-countdown");
        shot(player, out, "09-player-countdown");
        pause(2600);
        shot(host, out, "10-host-question");
        shot(player, out, "11-player-question");
        click(player, null, b -> b instanceof livequiz.client.ui.AnswerTile t && t.index() == 1);
        pause(300);
        shot(player, out, "12-player-locked-in");
        waitFor(host, "Show scores", 25_000);
        pause(800);
        shot(host, out, "13-host-reveal");
        shot(player, out, "14-player-result");
        pause(4500);
        shot(host, out, "15-host-scoreboard");
        shot(player, out, "16-player-scoreboard");

        // Play the rest quickly: answer 1 each time, press Next on scoreboards.
        for (int q = 1; q < 20; q++) {
            if (hasButton(host, "Show final results")) {
                click(host, "Show final results");
                break;
            }
            click(host, "Next question");
            pause(3600);
            click(player, null, b -> b instanceof livequiz.client.ui.AnswerTile t && t.index() == 0);
            waitFor(host, "Show scores", 25_000);
            pause(500);
            click(host, "Show scores");
            pause(1500);
        }
        pause(3500);
        shot(host, out, "17-host-podium");
        shot(player, out, "18-player-podium");

        click(host, "Game history");
        pause(1500);
        shot(host, out, "19-history-after");
        System.out.println("TOUR DONE");
        System.exit(0);
    }

    // ================================================================ helpers

    private static <T> T onEdt(java.util.function.Supplier<T> s) throws InterruptedException,
            InvocationTargetException {
        AtomicReference<T> ref = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> ref.set(s.get()));
        return ref.get();
    }

    static void pause(long ms) throws InterruptedException {
        Thread.sleep(ms);
    }

    static void shot(App app, File dir, String name) throws Exception {
        AtomicReference<BufferedImage> ref = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            JFrame f = app.frame();
            var root = f.getRootPane();
            BufferedImage img = new BufferedImage(root.getWidth() * 2, root.getHeight() * 2,
                    BufferedImage.TYPE_INT_RGB);
            var g = img.createGraphics();
            g.scale(2, 2);
            root.paint(g);
            g.dispose();
            ref.set(img);
        });
        ImageIO.write(ref.get(), "png", new File(dir, name + ".png"));
        System.out.println("shot " + name);
    }

    static void click(App app, String text) throws Exception {
        click(app, text, null);
    }

    static void click(App app, String text, Predicate<AbstractButton> match) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AbstractButton b = find(app.frame(), text, match);
            if (b == null) {
                throw new IllegalStateException("No button " + text);
            }
            b.doClick();
        });
    }

    static boolean hasButton(App app, String text) throws Exception {
        AtomicReference<Boolean> found = new AtomicReference<>(false);
        SwingUtilities.invokeAndWait(() -> found.set(find(app.frame(), text, null) != null));
        return found.get();
    }

    static void waitFor(App app, String text, long maxMs) throws Exception {
        long end = System.currentTimeMillis() + maxMs;
        while (System.currentTimeMillis() < end) {
            if (hasButton(app, text)) {
                return;
            }
            pause(200);
        }
        throw new IllegalStateException("Timed out waiting for " + text);
    }

    private static AbstractButton find(Container root, String text, Predicate<AbstractButton> match) {
        List<Component> all = new ArrayList<>();
        collect(root, all);
        for (Component c : all) {
            if (c instanceof AbstractButton b && b.isShowing() && b.isEnabled()
                    && (match != null ? match.test(b) : text.equals(b.getText()))) {
                return b;
            }
        }
        return null;
    }

    private static void collect(Component c, List<Component> all) {
        all.add(c);
        if (c instanceof Container k) {
            for (Component child : k.getComponents()) {
                collect(child, all);
            }
        }
    }

    static void type(App app, String accessibleName, String value) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            List<Component> all = new ArrayList<>();
            collect(app.frame(), all);
            for (Component c : all) {
                if (c instanceof JTextComponent t && t.isShowing()
                        && accessibleName.equals(t.getAccessibleContext().getAccessibleName())) {
                    t.setText(value);
                    return;
                }
            }
            throw new IllegalStateException("No field " + accessibleName);
        });
    }

    static String findLabelText(App app, Predicate<String> match) throws Exception {
        AtomicReference<String> ref = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            List<Component> all = new ArrayList<>();
            collect(app.frame(), all);
            for (Component c : all) {
                if (c instanceof javax.swing.JLabel l && l.getText() != null && match.test(l.getText())) {
                    ref.set(l.getText());
                    return;
                }
            }
        });
        return ref.get();
    }
}
