package livequiz.client;

import java.awt.LayoutManager;

import javax.swing.JButton;
import javax.swing.JPanel;

import livequiz.client.net.ServerConnection;
import livequiz.client.ui.Theme;
import livequiz.common.Message;

/**
 * One full-window screen. {@link App} shows one screen at a time and passes it the
 * server messages and connection changes (MVC: the screen is view + controller,
 * the server state is the model).
 */
public abstract class Screen extends JPanel {

    private static final long serialVersionUID = 1L;

    protected final transient App app;

    protected Screen(App app, LayoutManager layout) {
        super(layout);
        this.app = app;
        setBackground(Theme.BACKGROUND);
    }

    /** A message from the server while this screen is showing. */
    public void onMessage(Message message) {
    }

    /**
     * An ERROR from the server. Return true if the screen showed it itself (for
     * example under a form); otherwise the app shows it as a toast.
     */
    public boolean onError(String code, String text, String inReplyTo) {
        return false;
    }

    public void onStatus(ServerConnection.Status status, String detail) {
    }

    /** Called after the screen is put in the window. */
    public void onShown() {
    }

    /** Called before the screen is taken out of the window: stop timers here. */
    public void onHidden() {
    }

    /** The button Enter presses, or null. */
    public JButton defaultButton() {
        return null;
    }

    /** True if the screen is a game the user is in, so closing the window should ask first. */
    public boolean isInGame() {
        return false;
    }
}
