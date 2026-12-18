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
 * The top of the scoreboard after each question. Rows slide from their old place to
 * their new one and the scores count up, so it is easy to see who moved.
 * Movement is also written as text (▲2 / ▼1), not shown by motion alone.
 */
public final class LeaderboardView extends PaintedComponent {

    private static final long serialVersionUID = 1L;
    private static final int ROW_H = 64;
    private static final int ROW_GAP = 10;
    private static final int MOVE_MS = 900;

    private record Row(int rank, int prevRank, String name, long score, long gained, int streak, boolean online) {
    }

    private final List<Row> rows = new ArrayList<>();
    private double progress = 1;
    private Timer animation;
    private String highlight;

    public LeaderboardView() {
        setOpaque(false);
        setPreferredSize(new Dimension(640, 5 * (ROW_H + ROW_GAP)));
    }

    /** The row with this name is outlined (the player's own row). */
    public void setHighlight(String name) {
        this.highlight = name;
    }

    public void show(List<Map<String, Object>> data) {
        rows.clear();
        StringBuilder text = new StringBuilder("Leaderboard: ");
        for (Map<String, Object> m : data) {
            Row r = new Row(num(m.get("rank")), num(m.get("prevRank")), String.valueOf(m.get("name")),
                    num(m.get("score")), num(m.get("gained")), num(m.get("streak")),
                    !Boolean.FALSE.equals(m.get("online")));
            rows.add(r);
            text.append(r.rank).append(". ").append(r.name).append(' ').append(r.score).append(" points; ");
        }
        getAccessibleContext().setAccessibleDescription(text.toString());
        setPreferredSize(new Dimension(640, Math.max(1, rows.size()) * (ROW_H + ROW_GAP)));
        revalidate();
        Anim.stop(animation);
        animation = Anim.run(MOVE_MS, t -> {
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
        int shown = rows.size();
        for (int i = rows.size() - 1; i >= 0; i--) {
            Row r = rows.get(i);
            int target = i;
            int from = r.prevRank > 0 && r.prevRank <= shown ? r.prevRank - 1 : shown;
            double place = from + (target - from) * Anim.easeOutCubic(progress);
            int y = (int) (place * (ROW_H + ROW_GAP));
            paintRow(g2, r, y, w);
        }
        g2.dispose();
    }

    private void paintRow(Graphics2D g2, Row r, int y, int w) {
        boolean first = r.rank == 1;
        boolean mine = r.name.equals(highlight);
        Color bg = first ? Theme.SURFACE : new Color(0x2C2E3B);
        Color fg = first ? Theme.INK : Theme.ON_STAGE;
        Color muted = first ? Theme.MUTED : Theme.ON_STAGE_MUTED;
        g2.setColor(bg);
        g2.fill(new RoundRectangle2D.Double(0, y, w, ROW_H, 14, 14));
        if (mine) {
            g2.setColor(Theme.ACCENT);
            g2.setStroke(new java.awt.BasicStroke(3f));
            g2.draw(new RoundRectangle2D.Double(1.5, y + 1.5, w - 3, ROW_H - 3, 14, 14));
        }
        int mid = y + ROW_H / 2;

        g2.setFont(Theme.bold(24f));
        FontMetrics fm = g2.getFontMetrics();
        g2.setColor(fg);
        String rank = String.valueOf(r.rank);
        g2.drawString(rank, 24 + (28 - fm.stringWidth(rank)) / 2, mid + fm.getAscent() / 2 - 3);

        String move = movement(r);
        g2.setFont(Theme.semibold(13f));
        FontMetrics small = g2.getFontMetrics();
        if (!move.isEmpty()) {
            g2.setColor(move.startsWith("▲") ? (first ? Theme.SUCCESS : new Color(0x6FE0A0))
                    : (first ? Theme.ERROR : new Color(0xFF9C8A)));
            g2.drawString(move, 64, mid + small.getAscent() / 2 - 2);
        }

        g2.setFont(Theme.semibold(22f));
        fm = g2.getFontMetrics();
        g2.setColor(fg);
        String name = r.online ? r.name : r.name + " (offline)";
        int nameX = 112;
        long shownScore = Math.round(r.score - r.gained * (1 - Anim.easeOutCubic(progress)));
        String score = String.format("%,d", shownScore);
        g2.setFont(Theme.bold(24f));
        int scoreW = g2.getFontMetrics().stringWidth(score);
        String gained = r.gained > 0 ? "+" + r.gained : "";
        String streak = r.streak >= 3 ? "streak " + r.streak : "";
        int extrasW = small.stringWidth(gained) + small.stringWidth(streak) + 40;
        int nameMax = w - nameX - scoreW - extrasW - 40;

        g2.setFont(Theme.semibold(22f));
        g2.drawString(ellipsize(name, fm, nameMax), nameX, mid + fm.getAscent() / 2 - 3);

        g2.setFont(Theme.bold(24f));
        fm = g2.getFontMetrics();
        int scoreX = w - 24 - scoreW;
        g2.drawString(score, scoreX, mid + fm.getAscent() / 2 - 3);

        g2.setFont(Theme.semibold(13f));
        int x = scoreX - 16;
        g2.setColor(muted);
        if (!gained.isEmpty()) {
            x -= small.stringWidth(gained);
            g2.drawString(gained, x, mid + small.getAscent() / 2 - 2);
            x -= 14;
        }
        if (!streak.isEmpty()) {
            x -= small.stringWidth(streak);
            g2.setColor(first ? Theme.ACCENT_TEXT : new Color(0xFFB199));
            g2.drawString(streak, x, mid + small.getAscent() / 2 - 2);
        }
    }

    private static String movement(Row r) {
        if (r.prevRank <= 0 || r.prevRank == r.rank) {
            return "";
        }
        int delta = r.prevRank - r.rank;
        return delta > 0 ? "▲" + delta : "▼" + (-delta);
    }

    public static String ellipsize(String text, FontMetrics fm, int max) {
        if (fm.stringWidth(text) <= max) {
            return text;
        }
        String s = text;
        while (!s.isEmpty() && fm.stringWidth(s + "…") > max) {
            s = s.substring(0, s.length() - 1);
        }
        return s + "…";
    }
}
