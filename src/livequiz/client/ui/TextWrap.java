package livequiz.client.ui;

import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.List;

/** Word-wrapping for custom-painted text, with an ellipsis when it does not fit. */
public final class TextWrap {

    private TextWrap() {
    }

    public static List<String> wrap(String text, FontMetrics fm, int width, int maxLines) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isEmpty() || width <= 0) {
            return lines;
        }
        String[] words = text.split("\\s+");
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            String word = words[i];
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (fm.stringWidth(candidate) <= width) {
                line.setLength(0);
                line.append(candidate);
                continue;
            }
            if (line.length() > 0) {
                lines.add(line.toString());
                line.setLength(0);
            }
            if (lines.size() == maxLines) {
                break;
            }
            line.append(word);
            while (fm.stringWidth(line.toString()) > width && line.length() > 1) {
                // A single word wider than the box: break it.
                int cut = line.length() - 1;
                while (cut > 1 && fm.stringWidth(line.substring(0, cut)) > width) {
                    cut--;
                }
                lines.add(line.substring(0, cut));
                line.delete(0, cut);
                if (lines.size() == maxLines) {
                    break;
                }
            }
        }
        if (line.length() > 0 && lines.size() < maxLines) {
            lines.add(line.toString());
        }
        boolean truncated = lines.size() > maxLines || joinedLength(lines) < text.replaceAll("\\s+", " ").trim().length();
        while (lines.size() > maxLines) {
            lines.remove(lines.size() - 1);
        }
        if (truncated && !lines.isEmpty()) {
            int last = lines.size() - 1;
            String l = lines.get(last);
            while (!l.isEmpty() && fm.stringWidth(l + "…") > width) {
                l = l.substring(0, l.length() - 1);
            }
            lines.set(last, l.stripTrailing() + "…");
        }
        return lines;
    }

    private static int joinedLength(List<String> lines) {
        return String.join(" ", lines).length();
    }

    /**
     * Finds the largest font size between {@code min} and {@code max} at which {@code text}
     * fits in {@code width} x {@code height} within {@code maxLines}, so long questions shrink
     * instead of being cut.
     */
    public static Font fit(Graphics2D g, Font base, String text, float max, float min, int width, int height,
                           int maxLines) {
        for (float size = max; size > min; size -= 2f) {
            Font f = base.deriveFont(size);
            FontMetrics fm = g.getFontMetrics(f);
            List<String> lines = wrap(text, fm, width, maxLines + 1);
            if (lines.size() <= maxLines && !endsWithEllipsis(lines)
                    && lines.size() * fm.getHeight() <= height) {
                return f;
            }
        }
        return base.deriveFont(min);
    }

    private static boolean endsWithEllipsis(List<String> lines) {
        return !lines.isEmpty() && lines.get(lines.size() - 1).endsWith("…");
    }

    /** Draws wrapped lines centred horizontally in [x, x+width], starting at {@code top}. Returns the height used. */
    public static int drawCentered(Graphics2D g, List<String> lines, int x, int top, int width) {
        FontMetrics fm = g.getFontMetrics();
        int y = top + fm.getAscent();
        for (String line : lines) {
            g.drawString(line, x + (width - fm.stringWidth(line)) / 2, y);
            y += fm.getHeight();
        }
        return lines.size() * fm.getHeight();
    }
}
