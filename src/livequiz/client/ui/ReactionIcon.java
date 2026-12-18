package livequiz.client.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;

import javax.swing.Icon;

/**
 * The six reactions, drawn as vector icons. Emoji fonts differ between Windows,
 * macOS and Linux (and Java cannot draw colour emoji on some of them), so the
 * protocol sends the emoji character and each client draws it the same way.
 */
public final class ReactionIcon implements Icon {

    private static final Color FACE = new Color(0xFFC83D);
    private static final Color FACE_LINE = new Color(0x6B4A00);
    private static final Color TEAR = new Color(0x3D9BE9);
    private static final Color FIRE_OUT = new Color(0xF2541B);
    private static final Color FIRE_IN = new Color(0xFFC83D);
    private static final Color HEART = new Color(0xE0245E);
    private static final Color BONE = new Color(0xF2F2F2);

    private final String emoji;
    private final int size;

    public ReactionIcon(String emoji, int size) {
        this.emoji = emoji;
        this.size = size;
    }

    @Override
    public int getIconWidth() {
        return size;
    }

    @Override
    public int getIconHeight() {
        return size;
    }

    @Override
    public void paintIcon(Component c, Graphics g, int x, int y) {
        Graphics2D g2 = Theme.smooth(g);
        g2.translate(x, y);
        g2.scale(size / 100.0, size / 100.0);
        paint(g2, emoji, 255);
        g2.dispose();
    }

    /** Draws a reaction in a 100 x 100 box at the origin, with the given opacity (0–255). */
    public static void paint(Graphics2D g, String emoji, int alpha) {
        switch (emoji) {
            case "\uD83D\uDC4F" -> clap(g, alpha);
            case "\uD83D\uDE02" -> laugh(g, alpha);
            case "\uD83D\uDE2E" -> wow(g, alpha);
            case "\uD83D\uDD25" -> fire(g, alpha);
            case "\uD83D\uDC80" -> skull(g, alpha);
            default -> heart(g, alpha);
        }
    }

    private static Color a(Color c, int alpha) {
        return Theme.withAlpha(c, alpha);
    }

    private static void face(Graphics2D g, int alpha) {
        g.setColor(a(FACE, alpha));
        g.fill(new Ellipse2D.Double(8, 8, 84, 84));
        g.setColor(a(FACE_LINE, alpha));
        g.setStroke(new BasicStroke(3f));
        g.draw(new Ellipse2D.Double(8, 8, 84, 84));
    }

    private static void laugh(Graphics2D g, int alpha) {
        face(g, alpha);
        g.setColor(a(FACE_LINE, alpha));
        g.setStroke(new BasicStroke(6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Arc2D.Double(24, 34, 18, 14, 0, 180, Arc2D.OPEN));
        g.draw(new Arc2D.Double(58, 34, 18, 14, 0, 180, Arc2D.OPEN));
        Path2D mouth = new Path2D.Double();
        mouth.moveTo(26, 56);
        mouth.lineTo(74, 56);
        mouth.quadTo(70, 84, 50, 84);
        mouth.quadTo(30, 84, 26, 56);
        mouth.closePath();
        g.fill(mouth);
        g.setColor(a(TEAR, alpha));
        g.fill(new Ellipse2D.Double(4, 44, 16, 22));
        g.fill(new Ellipse2D.Double(80, 44, 16, 22));
    }

    private static void wow(Graphics2D g, int alpha) {
        face(g, alpha);
        g.setColor(a(FACE_LINE, alpha));
        g.fill(new Ellipse2D.Double(30, 32, 12, 16));
        g.fill(new Ellipse2D.Double(58, 32, 12, 16));
        g.fill(new Ellipse2D.Double(40, 58, 20, 24));
    }

    private static void fire(Graphics2D g, int alpha) {
        Path2D outer = new Path2D.Double();
        outer.moveTo(50, 4);
        outer.curveTo(58, 26, 86, 38, 84, 66);
        outer.curveTo(82, 86, 66, 96, 50, 96);
        outer.curveTo(32, 96, 16, 84, 16, 64);
        outer.curveTo(16, 46, 30, 40, 32, 24);
        outer.curveTo(42, 34, 42, 42, 42, 46);
        outer.curveTo(50, 36, 52, 20, 50, 4);
        outer.closePath();
        g.setColor(a(FIRE_OUT, alpha));
        g.fill(outer);
        Path2D inner = new Path2D.Double();
        inner.moveTo(50, 46);
        inner.curveTo(56, 58, 68, 64, 66, 78);
        inner.curveTo(64, 90, 56, 94, 50, 94);
        inner.curveTo(42, 94, 34, 88, 34, 78);
        inner.curveTo(34, 66, 46, 62, 50, 46);
        inner.closePath();
        g.setColor(a(FIRE_IN, alpha));
        g.fill(inner);
    }

    private static void skull(Graphics2D g, int alpha) {
        g.setColor(a(BONE, alpha));
        g.fill(new Ellipse2D.Double(14, 6, 72, 66));
        g.fill(new RoundRectangle2D.Double(30, 56, 40, 34, 10, 10));
        g.setColor(a(new Color(0x9AA0AE), alpha));
        g.setStroke(new BasicStroke(3f));
        g.draw(new Ellipse2D.Double(14, 6, 72, 66));
        g.setColor(a(new Color(0x2B2D38), alpha));
        g.fill(new Ellipse2D.Double(26, 30, 20, 20));
        g.fill(new Ellipse2D.Double(54, 30, 20, 20));
        Path2D nose = new Path2D.Double();
        nose.moveTo(50, 52);
        nose.lineTo(56, 62);
        nose.lineTo(44, 62);
        nose.closePath();
        g.fill(nose);
        g.setStroke(new BasicStroke(3f));
        for (int i = 0; i < 3; i++) {
            g.drawLine(40 + i * 10, 72, 40 + i * 10, 88);
        }
    }

    private static void heart(Graphics2D g, int alpha) {
        Path2D p = new Path2D.Double();
        p.moveTo(50, 90);
        p.curveTo(20, 70, 4, 52, 6, 32);
        p.curveTo(8, 14, 24, 6, 36, 8);
        p.curveTo(44, 10, 48, 16, 50, 22);
        p.curveTo(52, 16, 56, 10, 64, 8);
        p.curveTo(76, 6, 92, 14, 94, 32);
        p.curveTo(96, 52, 80, 70, 50, 90);
        p.closePath();
        g.setColor(a(HEART, alpha));
        g.fill(p);
    }

    private static void clap(Graphics2D g, int alpha) {
        // Two raised hands meeting, with motion marks.
        Graphics2D h = (Graphics2D) g.create();
        h.setColor(a(FACE, alpha));
        h.rotate(Math.toRadians(-18), 50, 60);
        h.fill(new RoundRectangle2D.Double(22, 30, 30, 56, 16, 16));
        h.setColor(a(FACE_LINE, alpha));
        h.setStroke(new BasicStroke(3f));
        h.draw(new RoundRectangle2D.Double(22, 30, 30, 56, 16, 16));
        h.dispose();
        h = (Graphics2D) g.create();
        h.setColor(a(new Color(0xFFD866), alpha));
        h.rotate(Math.toRadians(14), 50, 60);
        h.fill(new RoundRectangle2D.Double(46, 30, 30, 56, 16, 16));
        h.setColor(a(FACE_LINE, alpha));
        h.setStroke(new BasicStroke(3f));
        h.draw(new RoundRectangle2D.Double(46, 30, 30, 56, 16, 16));
        h.dispose();
        g.setColor(a(FACE_LINE, alpha));
        g.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawLine(30, 6, 36, 18);
        g.drawLine(50, 2, 50, 14);
        g.drawLine(70, 6, 64, 18);
    }
}
