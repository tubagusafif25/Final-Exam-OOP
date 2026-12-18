package livequiz.client.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.util.List;

import javax.swing.JButton;

/**
 * One big answer button: coloured, with its shape, its text and its keyboard
 * shortcut. It is a real {@link JButton}, so it works with the keyboard and
 * screen readers; only the painting is custom. Large on purpose (Fitts's law).
 */
public final class AnswerTile extends JButton {

    private static final long serialVersionUID = 1L;

    /** How the tile shows the state of the question. */
    public enum Mark { NONE, CHOSEN, FADED, CORRECT, WRONG }

    private final AnswerStyle style;
    private final int index;
    private Mark mark = Mark.NONE;
    private boolean showShortcut = true;
    private String countText;
    private Color fadeTo = Theme.BACKGROUND;

    public AnswerTile(int index, String text) {
        super(text);
        this.index = index;
        this.style = AnswerStyle.of(index);
        setContentAreaFilled(false);
        setBorderPainted(false);
        setFocusPainted(false);
        setOpaque(false);
        setRolloverEnabled(true);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        setFont(Theme.bold(24f));
        setPreferredSize(new Dimension(320, 120));
        setMinimumSize(new Dimension(120, Theme.TARGET * 2));
        getAccessibleContext().setAccessibleName("Answer " + (index + 1) + ", " + style.shapeName() + ": " + text);
    }

    /** The colour faded tiles blend into: the background they sit on. */
    public void setFadeTo(Color background) {
        this.fadeTo = background;
    }

    public int index() {
        return index;
    }

    public void setMark(Mark newMark) {
        this.mark = newMark;
        repaint();
    }

    public Mark mark() {
        return mark;
    }

    public void setShowShortcut(boolean show) {
        this.showShortcut = show;
        repaint();
    }

    /** Small text in the corner, e.g. how many chose this answer. */
    public void setCountText(String text) {
        this.countText = text;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = Theme.smooth(g);
        int w = getWidth();
        int h = getHeight();
        boolean faded = mark == Mark.FADED || mark == Mark.WRONG
                || (!isEnabled() && mark == Mark.NONE && showShortcut);
        Color bg = style.background();
        if (faded) {
            bg = Theme.mix(bg, fadeTo, 0.72);
        } else if (getModel().isPressed() && isEnabled()) {
            bg = Theme.mix(bg, Color.BLACK, 0.18);
        } else if (getModel().isRollover() && isEnabled() && mark == Mark.NONE) {
            bg = Theme.mix(bg, Color.BLACK, 0.08);
        }
        Color fg = faded ? Theme.mix(style.foreground(), bg, 0.35) : style.foreground();

        double lift = mark == Mark.CHOSEN || mark == Mark.CORRECT ? 0 : 4;
        RoundRectangle2D shape = new RoundRectangle2D.Double(2, 2, w - 4, h - 4 - 4, 18, 18);
        if (!faded) {
            g2.setColor(Theme.mix(bg, Color.BLACK, 0.28));
            g2.fill(new RoundRectangle2D.Double(2, 6, w - 4, h - 8, 18, 18));
        }
        g2.translate(0, 4 - lift);
        g2.setColor(bg);
        g2.fill(shape);

        if (mark == Mark.CHOSEN || mark == Mark.CORRECT) {
            g2.setStroke(new BasicStroke(4f));
            g2.setColor(mark == Mark.CORRECT ? Color.WHITE : Theme.INK);
            g2.draw(new RoundRectangle2D.Double(4, 4, w - 8, h - 12, 16, 16));
        }
        if (isFocusOwner() && mark == Mark.NONE) {
            g2.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[] {6f, 5f}, 0f));
            g2.setColor(style.foreground());
            g2.draw(new RoundRectangle2D.Double(8, 8, w - 16, h - 20, 12, 12));
        }

        int shapeSize = (int) Math.min(56, Math.max(28, (h - 8) * 0.42));
        int pad = 22;
        int shapeY = (h - 4 - shapeSize) / 2;
        style.paintShape(g2, pad, shapeY, shapeSize, fg);

        int textX = pad + shapeSize + 18;
        int rightReserve = (mark == Mark.CORRECT || mark == Mark.WRONG) ? 56 : (showShortcut ? 36 : 16);
        int textW = Math.max(40, w - textX - rightReserve);
        g2.setFont(getFont());
        g2.setFont(TextWrap.fit(g2, getFont(), getText(), getFont().getSize2D(), 15f, textW, h - 28, 3));
        FontMetrics fm = g2.getFontMetrics();
        List<String> lines = TextWrap.wrap(getText(), fm, textW, 3);
        int textH = lines.size() * fm.getHeight();
        int y = (h - 4 - textH) / 2 + fm.getAscent();
        g2.setColor(fg);
        for (String line : lines) {
            g2.drawString(line, textX, y);
            y += fm.getHeight();
        }

        if (mark == Mark.CORRECT) {
            paintCheck(g2, w - 50, (h - 4) / 2 - 16, 32, fg);
        } else if (mark == Mark.WRONG) {
            paintCross(g2, w - 48, (h - 4) / 2 - 13, 26, fg);
        } else if (showShortcut && isEnabled()) {
            g2.setFont(Theme.semibold(13f));
            g2.setColor(Theme.withAlpha(fg, 190));
            g2.drawString(String.valueOf(index + 1), w - 26, 26);
        }
        if (countText != null) {
            g2.setFont(Theme.bold(18f));
            g2.setColor(fg);
            FontMetrics cfm = g2.getFontMetrics();
            g2.drawString(countText, w - 20 - cfm.stringWidth(countText) - (mark == Mark.NONE ? 0 : 44),
                    (h - 4) / 2 + cfm.getAscent() / 2 - 2);
        }
        g2.dispose();
    }

    static void paintCheck(Graphics2D g2, int x, int y, int size, Color color) {
        g2.setColor(color);
        g2.setStroke(new BasicStroke(size / 6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        Path2D p = new Path2D.Double();
        p.moveTo(x + size * 0.12, y + size * 0.55);
        p.lineTo(x + size * 0.4, y + size * 0.82);
        p.lineTo(x + size * 0.9, y + size * 0.2);
        g2.draw(p);
    }

    static void paintCross(Graphics2D g2, int x, int y, int size, Color color) {
        g2.setColor(color);
        g2.setStroke(new BasicStroke(size / 6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.drawLine(x, y, x + size, y + size);
        g2.drawLine(x + size, y, x, y + size);
    }
}
