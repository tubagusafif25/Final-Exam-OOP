package livequiz.client.ui;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javax.swing.JComponent;
import javax.swing.Timer;

/**
 * The final podium: third place rises first, then second, then the winner, so the
 * room gets a moment of suspense. Places 4 to 10 are listed underneath.
 */
public final class PodiumView extends PaintedComponent {

    private static final long serialVersionUID = 1L;
    private static final int RISE_MS = 2_400;
    private static final Color GOLD = new Color(0xF2B705);
    private static final Color SILVER = new Color(0xC9CDD8);
    private static final Color BRONZE = new Color(0xD08A4E);

    private record Place(int rank, String name, long score, int correct) {
    }

    private final List<Place> places = new ArrayList<>();
    private double progress = 1;
    private Timer animation;
    private int questionCount;

    public PodiumView() {
        setOpaque(false);
        setPreferredSize(new Dimension(760, 460));
    }

    public void show(List<Map<String, Object>> rows, int questions) {
        places.clear();
        this.questionCount = questions;
        StringBuilder text = new StringBuilder("Final results: ");
        for (Map<String, Object> m : rows) {
            Place p = new Place(num(m.get("rank")), String.valueOf(m.get("name")), num(m.get("score")),
                    num(m.get("correct")));
            places.add(p);
            text.append(p.rank).append(". ").append(p.name).append(' ').append(p.score).append("; ");
        }
        getAccessibleContext().setAccessibleDescription(text.toString());
        Anim.stop(animation);
        animation = Anim.run(RISE_MS, t -> {
            progress = t;
            repaint();
        }, null);
    }

    private static int num(Object o) {
        return o instanceof Number n ? n.intValue() : 0;
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = Theme.smooth(g);
        int w = getWidth();
        int rest = Math.max(0, places.size() - 3);
        int listH = rest == 0 ? 0 : Math.min(rest, 7) * 30 + 40;
        int floor = getHeight() - listH - 8;
        int colW = Math.min(200, (w - 40) / 3);
        int center = w / 2;
        // Draw order 3rd, 2nd, 1st; position order 2nd, 1st, 3rd.
        int[] order = {2, 1, 0};
        double[] heights = {0.62, 0.45, 0.33};
        int[] xs = {center - colW / 2, center - colW / 2 - colW - 12, center + colW / 2 + 12};
        Color[] colors = {GOLD, SILVER, BRONZE};
        int maxH = floor - 150;
        for (int step = 0; step < 3; step++) {
            int i = order[step];
            if (i >= places.size()) {
                continue;
            }
            double local = clamp((progress - step * 0.28) / 0.44);
            if (local <= 0) {
                continue;
            }
            double e = Anim.easeOutBack(local);
            int h = (int) (maxH * heights[i] * e);
            int x = xs[i];
            Place p = places.get(i);
            g2.setColor(colors[i]);
            g2.fill(new RoundRectangle2D.Double(x, floor - h, colW, h + 14, 16, 16));
            g2.setColor(Theme.INK);
            g2.setFont(Theme.bold(44f));
            FontMetrics fm = g2.getFontMetrics();
            String rank = String.valueOf(p.rank);
            if (h > fm.getAscent() + 16) {
                g2.drawString(rank, x + (colW - fm.stringWidth(rank)) / 2, floor - h + fm.getAscent() + 10);
            }
            int alpha = (int) (255 * clamp((local - 0.4) / 0.6));
            g2.setColor(Theme.withAlpha(Theme.ON_STAGE, alpha));
            g2.setFont(Theme.bold(i == 0 ? 28f : 22f));
            fm = g2.getFontMetrics();
            String name = LeaderboardView.ellipsize(p.name, fm, colW + 20);
            int nameY = floor - h - 48;
            g2.drawString(name, x + (colW - fm.stringWidth(name)) / 2, nameY);
            g2.setFont(Theme.semibold(16f));
            fm = g2.getFontMetrics();
            g2.setColor(Theme.withAlpha(Theme.ON_STAGE_MUTED, alpha));
            String detail = String.format("%,d pts · %d/%d correct", p.score, p.correct, questionCount);
            g2.drawString(detail, x + (colW - fm.stringWidth(detail)) / 2, nameY + 26);
        }
        if (rest > 0) {
            double alpha = clamp((progress - 0.85) / 0.15);
            g2.setFont(Theme.semibold(17f));
            FontMetrics fm = g2.getFontMetrics();
            int y = floor + 54;
            int listW = Math.min(520, w - 40);
            int x = (w - listW) / 2;
            for (int i = 3; i < Math.min(places.size(), 10); i++) {
                Place p = places.get(i);
                g2.setColor(Theme.withAlpha(Theme.ON_STAGE_MUTED, (int) (255 * alpha)));
                g2.drawString(p.rank + ".  " + p.name, x, y);
                String s = String.format("%,d", p.score);
                g2.drawString(s, x + listW - fm.stringWidth(s), y);
                y += 30;
            }
        }
        g2.dispose();
    }

    private static double clamp(double v) {
        return Math.max(0, Math.min(1, v));
    }
}
