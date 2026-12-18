package livequiz.client;

import java.util.prefs.Preferences;

import javax.swing.SwingUtilities;

import livequiz.client.ui.Theme;

/** Starts the liveQuiz client window. Options: {@code --host H --port P} to preselect a server,
 * {@code --reduced-motion} to turn animations off. */
public final class ClientMain {

    private ClientMain() {
    }

    public static void main(String[] args) {
        Preferences prefs = Preferences.userNodeForPackage(App.class);
        for (int i = 0; i < args.length; i++) {
            String next = i + 1 < args.length ? args[i + 1] : "";
            switch (args[i]) {
                case "--host" -> prefs.put("host", next);
                case "--port" -> {
                    try {
                        prefs.putInt("port", Integer.parseInt(next));
                    } catch (NumberFormatException e) {
                        System.err.println("Ignoring bad --port " + next);
                    }
                }
                case "--reduced-motion" -> System.setProperty("livequiz.reducedMotion", "true");
                default -> {
                    // Values of the options above, or unknown words: ignored.
                }
            }
        }
        Theme.install();
        SwingUtilities.invokeLater(App::new);
    }
}
