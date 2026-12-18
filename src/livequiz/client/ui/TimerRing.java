package livequiz.client.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;

import javax.swing.JComponent;
import javax.swing.Timer;

/**
 * A countdown ring with the seconds left in the middle. The ring turns to the
 * accent colour in the last {@value #HURRY_MS} ms, and the number stays, so the
 * warning is not carried by colour alone.
 */
public final class TimerRing extends PaintedComponent {

    private static final long serialVersionUID = 1L;
    private static final int HURRY_MS = 5_000;
    private static final int TICK_MS = 50;

    private final Timer ticker = new Timer(TICK_MS, e -> repaint());
    private Color track = new Color(255, 255, 255, 40);
    private Color fill = Color.WHITE;
    private Color text = Color.WHITE;
    private long limitMs = 1;
    private long deadline;
    private boolean frozen;
    private long frozenRemaining;

    public TimerRing(int size) {
        setPreferredSize(new Dimension(size, size));
        setMinimumSize(new Dimension(size, size));
        setOpaque(false);
    }

    public TimerRing colors(Color trackColor, Color fillColor, Color textColor) {
        this.track = trackColor;
        this.fill = fillColor;
        this.text = textColor;
        return this;
    }

    /** Starts counting down {@code remainingMs} of a {@code totalMs} question. */
    public void start(long totalMs, long remainingMs) {
        this.limitMs = Math.max(1, totalMs);
        this.deadline = System.currentTimeMillis() + Math.max(0, remainingMs);
        this.frozen = false;
        ticker.start();
        repaint();
    }

    /** Stops the ring where it is (answer locked in, question over, or game paused). */
    public void freeze() {
        frozenRemaining = remaining();
        frozen = true;
        ticker.stop();
        repaint();
    }

    public void stop() {
        ticker.stop();
    }

    public long remaining() {
        return frozen ? frozenRemaining : Math.max(0, deadline - System.currentTimeMillis());
    }

    @Override
    public void removeNotify() {
        ticker.stop();
        super.removeNotify();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = Theme.smooth(g);
        int size = Math.min(getWidth(), getHeight());
        float stroke = Math.max(6f, size / 11f);
        double inset = stroke / 2 + 2;
        double x = (getWidth() - size) / 2.0 + inset;
        double y = (getHeight() - size) / 2.0 + inset;
        double d = size - 2 * inset;
        long left = remaining();
        double fraction = Math.min(1.0, left / (double) limitMs);
        boolean hurry = left <= HURRY_MS && left > 0;

        g2.setStroke(new BasicStroke(stroke, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.setColor(track);
        g2.draw(new Ellipse2D.Double(x, y, d, d));
        if (fraction > 0) {
            g2.setColor(hurry ? Theme.ACCENT : fill);
            g2.draw(new Arc2D.Double(x, y, d, d, 90, 360 * fraction, Arc2D.OPEN));
        }
        String seconds = String.valueOf((left + 999) / 1000);
        g2.setFont(Theme.bold((float) (size * 0.36)));
        FontMetrics fm = g2.getFontMetrics();
        g2.setColor(text);
        g2.drawString(seconds, (getWidth() - fm.stringWidth(seconds)) / 2,
                (getHeight() - fm.getHeight()) / 2 + fm.getAscent());
        g2.dispose();
    }
}
