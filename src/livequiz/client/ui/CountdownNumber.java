package livequiz.client.ui;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;

import javax.swing.JComponent;
import javax.swing.Timer;

/** The "3, 2, 1" before each question: a big number that pops in every second. */
public final class CountdownNumber extends PaintedComponent {

    private static final long serialVersionUID = 1L;
    private static final int POP_MS = 350;

    private final Timer seconds = new Timer(1_000, e -> tick());
    private Timer pop;
    private int value;
    private double scale = 1;
    private Color circle = Theme.ACCENT;

    public CountdownNumber() {
        setPreferredSize(new Dimension(220, 220));
        setOpaque(false);
    }

    public CountdownNumber circle(Color color) {
        this.circle = color;
        return this;
    }

    public void start(int from) {
        value = Math.max(1, from);
        seconds.restart();
        animate();
    }

    public void stop() {
        seconds.stop();
        Anim.stop(pop);
    }

    private void tick() {
        if (value <= 1) {
            seconds.stop();
            return;
        }
        value--;
        animate();
    }

    private void animate() {
        getAccessibleContext().setAccessibleName("Starting in " + value);
        Anim.stop(pop);
        pop = Anim.run(POP_MS, t -> {
            scale = 0.6 + 0.4 * Anim.easeOutBack(t);
            repaint();
        }, null);
    }

    @Override
    public void removeNotify() {
        stop();
        super.removeNotify();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = Theme.smooth(g);
        double size = Math.min(getWidth(), getHeight()) * scale;
        double x = (getWidth() - size) / 2;
        double y = (getHeight() - size) / 2;
        g2.setColor(circle);
        g2.fill(new Ellipse2D.Double(x, y, size, size));
        g2.setColor(Color.WHITE);
        g2.setFont(Theme.bold((float) (size * 0.55)));
        FontMetrics fm = g2.getFontMetrics();
        String text = String.valueOf(value);
        g2.drawString(text, (getWidth() - fm.stringWidth(text)) / 2,
                (getHeight() - fm.getHeight()) / 2 + fm.getAscent());
        g2.dispose();
    }
}
