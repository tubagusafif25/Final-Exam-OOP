package livequiz.client.ui;

import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

import javax.swing.JComponent;
import javax.swing.Timer;

/**
 * The window's glass pane: floating emoji reactions and short toast messages
 * drawn above every screen. It never takes mouse clicks, so it cannot block the UI.
 */
public final class OverlayLayer extends PaintedComponent {

    private static final long serialVersionUID = 1L;
    private static final int FRAME_MS = 16;
    private static final int REACTION_MS = 2_600;
    private static final int MAX_REACTIONS = 40;
    private static final int TOAST_MS = 4_500;

    private record Reaction(String emoji, String from, double xFraction, long born, double sway) {
    }

    private record Toast(String text, boolean error, long born) {
    }

    private final List<Reaction> reactions = new ArrayList<>();
    private final List<Toast> toasts = new ArrayList<>();
    private final Random random = new Random();
    private final Timer ticker = new Timer(FRAME_MS, e -> tick());

    public OverlayLayer() {
        setOpaque(false);
    }

    @Override
    public boolean contains(int x, int y) {
        return false; // Let every click through to the screen underneath.
    }

    public void reaction(String emoji, String from) {
        if (reactions.size() >= MAX_REACTIONS) {
            reactions.remove(0);
        }
        reactions.add(new Reaction(emoji, from, 0.70 + random.nextDouble() * 0.25, System.currentTimeMillis(),
                random.nextDouble() * Math.PI * 2));
        wake();
    }

    public void toast(String text, boolean error) {
        toasts.removeIf(t -> t.text.equals(text));
        toasts.add(new Toast(text, error, System.currentTimeMillis()));
        if (toasts.size() > 3) {
            toasts.remove(0);
        }
        wake();
    }

    private void wake() {
        setVisible(true);
        if (!ticker.isRunning()) {
            ticker.start();
        }
        repaint();
    }

    private void tick() {
        long now = System.currentTimeMillis();
        reactions.removeIf(r -> now - r.born > REACTION_MS);
        toasts.removeIf(t -> now - t.born > TOAST_MS);
        if (reactions.isEmpty() && toasts.isEmpty()) {
            ticker.stop();
        }
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = Theme.smooth(g);
        long now = System.currentTimeMillis();
        int w = getWidth();
        int h = getHeight();
        for (Iterator<Reaction> it = reactions.iterator(); it.hasNext();) {
            Reaction r = it.next();
            double t = (now - r.born) / (double) REACTION_MS;
            double rise = Anim.reducedMotion() ? 0.3 : Anim.easeOutCubic(t);
            int x = (int) (w * r.xFraction + Math.sin(r.sway + t * 6) * 18);
            int y = (int) (h - 60 - rise * h * 0.55);
            int alpha = (int) (255 * Math.min(1, (1 - t) * 2.5));
            java.awt.Graphics2D icon = (java.awt.Graphics2D) g2.create();
            icon.translate(x, y - 44);
            icon.scale(0.44, 0.44);
            ReactionIcon.paint(icon, r.emoji, alpha);
            icon.dispose();
            g2.setFont(Theme.semibold(12f));
            FontMetrics fm = g2.getFontMetrics();
            int nameW = fm.stringWidth(r.from) + 12;
            g2.setColor(Theme.withAlpha(Theme.INK, (int) (alpha * 0.75)));
            g2.fill(new RoundRectangle2D.Double(x, y + 6, nameW, 20, 10, 10));
            g2.setColor(Theme.withAlpha(Color.WHITE, alpha));
            g2.drawString(r.from, x + 6, y + 6 + 14);
        }
        int y = h - 28;
        for (int i = toasts.size() - 1; i >= 0; i--) {
            Toast t = toasts.get(i);
            double age = (now - t.born) / (double) TOAST_MS;
            int alpha = (int) (255 * Math.min(1, Math.min(age * 8, (1 - age) * 6)));
            g2.setFont(Theme.semibold(15f));
            FontMetrics fm = g2.getFontMetrics();
            String text = (t.error ? "\u26A0  " : "") + t.text;
            int tw = Math.min(w - 40, fm.stringWidth(text) + 40);
            text = LeaderboardView.ellipsize(text, fm, tw - 40);
            int x = (w - tw) / 2;
            int th = 46;
            y -= th;
            g2.setColor(Theme.withAlpha(t.error ? Theme.ERROR : Theme.INK, alpha));
            g2.fill(new RoundRectangle2D.Double(x, y, tw, th, 14, 14));
            g2.setColor(Theme.withAlpha(Color.WHITE, alpha));
            g2.drawString(text, x + 20, y + (th - fm.getHeight()) / 2 + fm.getAscent());
            y -= 10;
        }
        g2.dispose();
    }
}
