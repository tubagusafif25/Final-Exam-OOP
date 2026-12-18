package duelchat.client;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * Entry point of the DuelChat client (GUI).
 *
 * <pre>java duelchat.client.Main [host] [port]</pre>
 */
public final class Main {

    private Main() {
    }

    public static void main(String[] args) {
        String host = args.length >= 1 ? args[0] : "127.0.0.1";
        int port = args.length >= 2 ? Integer.parseInt(args[1]) : duelchat.common.Constants.DEFAULT_PORT;

        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
                // The cross-platform look and feel is fine as a fallback.
            }
            LoginFrame frame = new LoginFrame(host, port);
            frame.setVisible(true);
        });
    }
}
