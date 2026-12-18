package livequiz.client.ui;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.RoundRectangle2D;

import javax.swing.JComponent;
import javax.swing.Timer;

/**
 * How many players chose each answer, as one bar per answer. The correct bar keeps
 * its colour and gets a check mark; the others fade. The bars grow in when shown.
 */
public final class RevealBars extends PaintedComponent {

    private static final long serialVersionUID = 1L;
    private static final int GROW_MS = 700;

    private int[] counts = new int[0];
    private int correct = -1;
    private double progress = 1;
    private Timer animation;
    private Color labelColor = Color.WHITE;

    public RevealBars() {
        setPreferredSize(new Dimension(520, 220));
        setOpaque(false);
    }

    public RevealBars labelColor(Color color) {
        this.labelColor = color;
        return this;
    }

    public void show(int[] newCounts, int correctIndex) {
        this.counts = newCounts.clone();
        this.correct = correctIndex;
        StringBuilder sb = new StringBuilder("Answer counts: ");
        for (int i = 0; i < counts.length; i++) {
            sb.append(AnswerStyle.of(i).shapeName()).append(' ').append(counts[i]);
            sb.append(i == correctIndex ? " (correct)" : "").append(i < counts.length - 1 ? ", " : "");
        }
        getAccessibleContext().setAccessibleDescription(sb.toString());
        Anim.stop(animation);
        animation = Anim.run(GROW_MS, t -> {
            progress = t;
            repaint();
        }, null);
    }

    @Override
    protected void paintComponent(Graphics g) {
        if (counts.length == 0) {
            return;
        }
        Graphics2D g2 = Theme.smooth(g);
        int n = counts.length;
        int max = 1;
        for (int c : counts) {
            max = Math.max(max, c);
        }
        int gap = 20;
        int barW = Math.min(120, (getWidth() - gap * (n - 1)) / n);
        int totalW = barW * n + gap * (n - 1);
        int left = (getWidth() - totalW) / 2;
        int iconSize = 26;
        int countH = 30;
        int baseY = getHeight() - iconSize - 18;
        int maxBar = baseY - countH - 8;

        for (int i = 0; i < n; i++) {
            AnswerStyle style = AnswerStyle.of(i);
            boolean right = i == correct;
            Color bg = right ? style.background() : Theme.mix(style.background(), Theme.STAGE, 0.55);
            int x = left + i * (barW + gap);
            int h = (int) Math.max(8, maxBar * (counts[i] / (double) max) * progress);
            g2.setColor(bg);
            g2.fill(new RoundRectangle2D.Double(x, baseY - h, barW, h, 10, 10));

            String count = String.valueOf(counts[i]);
            g2.setFont(Theme.bold(24f));
            FontMetrics fm = g2.getFontMetrics();
            g2.setColor(labelColor);
            g2.drawString(count, x + (barW - fm.stringWidth(count)) / 2, baseY - h - 8);

            int iconX = x + (barW - iconSize) / 2 - (right ? 16 : 0);
            style.paintShape(g2, iconX, baseY + 10, iconSize, right ? style.background() : bg);
            if (right) {
                AnswerTile.paintCheck(g2, iconX + iconSize + 6, baseY + 10, iconSize, labelColor);
            }
        }
        g2.dispose();
    }
}
