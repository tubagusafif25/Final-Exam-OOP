package livequiz.client.ui;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;

/**
 * The look of the four answers. Each one has a colour <b>and</b> a shape, so a
 * colour-blind player can still tell them apart (UI/UX slides: never colour alone).
 * The text colour on each background passes WCAG AA (checked by a unit test).
 */
public enum AnswerStyle {
    RED_TRIANGLE("triangle", new Color(0xC62828), Color.WHITE),
    BLUE_DIAMOND("diamond", new Color(0x1B5FCC), Color.WHITE),
    YELLOW_CIRCLE("circle", new Color(0xF2B705), Theme.INK),
    GREEN_SQUARE("square", new Color(0x117A43), Color.WHITE);

    private final String shapeName;
    private final Color background;
    private final Color foreground;

    AnswerStyle(String shapeName, Color background, Color foreground) {
        this.shapeName = shapeName;
        this.background = background;
        this.foreground = foreground;
    }

    public static AnswerStyle of(int index) {
        AnswerStyle[] all = values();
        return all[Math.floorMod(index, all.length)];
    }

    public String shapeName() {
        return shapeName;
    }

    public Color background() {
        return background;
    }

    public Color foreground() {
        return foreground;
    }

    /** Draws this answer's shape filled with {@code color}, centred in a box of {@code size} at (x, y). */
    public void paintShape(Graphics2D g, double x, double y, double size, Color color) {
        g.setColor(color);
        double pad = size * 0.08;
        double s = size - 2 * pad;
        double left = x + pad;
        double top = y + pad;
        switch (this) {
            case RED_TRIANGLE -> {
                Path2D p = new Path2D.Double();
                p.moveTo(left + s / 2, top + s * 0.06);
                p.lineTo(left + s, top + s * 0.94);
                p.lineTo(left, top + s * 0.94);
                p.closePath();
                g.fill(p);
            }
            case BLUE_DIAMOND -> {
                Path2D p = new Path2D.Double();
                p.moveTo(left + s / 2, top);
                p.lineTo(left + s, top + s / 2);
                p.lineTo(left + s / 2, top + s);
                p.lineTo(left, top + s / 2);
                p.closePath();
                g.fill(p);
            }
            case YELLOW_CIRCLE -> g.fill(new Ellipse2D.Double(left, top, s, s));
            case GREEN_SQUARE -> {
                double inset = s * 0.08;
                g.fill(new RoundRectangle2D.Double(left + inset, top + inset, s - 2 * inset, s - 2 * inset,
                        s * 0.12, s * 0.12));
            }
        }
    }
}
