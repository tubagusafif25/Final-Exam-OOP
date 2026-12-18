package livequiz.client.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;
import java.awt.event.ActionListener;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.border.Border;

import com.formdev.flatlaf.FlatClientProperties;

/**
 * Factory methods for the building blocks every screen uses, so a "primary button"
 * or a "card" looks the same everywhere (consistency, DRY).
 */
public final class Ui {

    private Ui() {
    }

    // ------------------------------------------------------------------ buttons

    /** The one main action on a screen: solid accent (visual hierarchy, Hick's law). */
    public static JButton primary(String text, ActionListener action) {
        JButton b = button(text, action);
        b.putClientProperty(FlatClientProperties.STYLE, "background: #D63A1E; foreground: #FFFFFF;"
                + " hoverBackground: #B52E15; pressedBackground: #962510; borderWidth: 0; focusWidth: 2;"
                + " focusedBackground: #D63A1E; disabledBackground: #E7B3A8; disabledText: #FFFFFF;"
                + " font: bold +1; arc: 12;"
                + " default.background: #D63A1E; default.foreground: #FFFFFF; default.hoverBackground: #B52E15;"
                + " default.pressedBackground: #962510; default.focusedBackground: #D63A1E;"
                + " default.borderWidth: 0; default.focusColor: #15161C");
        return b;
    }

    /** Secondary actions: white with a thin border, so they read as less important. */
    public static JButton secondary(String text, ActionListener action) {
        JButton b = button(text, action);
        b.putClientProperty(FlatClientProperties.STYLE, "background: #FFFFFF; foreground: #15161C;"
                + " hoverBackground: #F0F1F5; pressedBackground: #E2E4EC; borderColor: #C9CCD6;"
                + " focusWidth: 2; font: semibold; arc: 12");
        return b;
    }

    /** Low-emphasis actions such as Back or Cancel. */
    public static JButton ghost(String text, ActionListener action) {
        JButton b = button(text, action);
        b.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_BORDERLESS);
        b.putClientProperty(FlatClientProperties.STYLE, "foreground: #15161C; font: semibold; arc: 12;"
                + " hoverBackground: #E9EAF0");
        return b;
    }

    /** Destructive actions are red text, never the solid main button (error prevention, H5). */
    public static JButton danger(String text, ActionListener action) {
        JButton b = button(text, action);
        b.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_BORDERLESS);
        b.putClientProperty(FlatClientProperties.STYLE, "foreground: #C42727; font: semibold; arc: 12;"
                + " hoverBackground: #FBE9E9");
        return b;
    }

    /** A ghost button for the dark stage. */
    public static JButton onStage(String text, ActionListener action) {
        JButton b = button(text, action);
        b.putClientProperty(FlatClientProperties.STYLE, "background: #2C2E3B; foreground: #FFFFFF;"
                + " hoverBackground: #3A3D4D; pressedBackground: #474A5C; borderWidth: 0; font: semibold; arc: 12");
        return b;
    }

    private static JButton button(String text, ActionListener action) {
        JButton b = new JButton(text);
        if (action != null) {
            b.addActionListener(action);
        }
        b.setFocusPainted(true);
        Dimension pref = b.getPreferredSize();
        b.setPreferredSize(new Dimension(Math.max(pref.width + 28, 96), Theme.TARGET));
        b.setMinimumSize(new Dimension(64, Theme.TARGET));
        return b;
    }

    /** Makes a button at least {@code width} wide while keeping the 44 px height. */
    public static <T extends JComponent> T width(T c, int width) {
        c.setPreferredSize(new Dimension(width, Math.max(Theme.TARGET, c.getPreferredSize().height)));
        return c;
    }

    // ------------------------------------------------------------------ text

    public static JLabel title(String text, float size) {
        JLabel l = new JLabel(text);
        l.setFont(Theme.bold(size));
        l.setForeground(Theme.INK);
        return l;
    }

    public static JLabel label(String text, Font font, Color color) {
        JLabel l = new JLabel(text);
        l.setFont(font);
        l.setForeground(color);
        return l;
    }

    public static JLabel muted(String text) {
        return label(text, Theme.regular(Theme.BODY), Theme.MUTED);
    }

    public static JLabel small(String text) {
        return label(text, Theme.regular(Theme.SMALL), Theme.MUTED);
    }

    /** A read-only block of text that wraps to its width. */
    public static JTextArea paragraph(String text, Font font, Color color) {
        JTextArea area = new JTextArea(text);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setEditable(false);
        area.setFocusable(false);
        area.setOpaque(false);
        area.setBorder(null);
        area.setFont(font);
        area.setForeground(color);
        return area;
    }

    /** A message line under a form: red with a warning mark, so it is not colour alone (H9). */
    public static JLabel errorLine() {
        JLabel l = new JLabel(" ");
        l.setFont(Theme.semibold(Theme.SMALL));
        l.setForeground(Theme.ERROR);
        return l;
    }

    public static void showError(JLabel line, String message) {
        line.setText(message == null || message.isBlank() ? " " : "\u26A0  " + message);
    }

    // ------------------------------------------------------------------ layout

    /** A white card with rounded corners and a hairline border: groups related things (common region). */
    public static RoundedPanel card(LayoutManager layout) {
        RoundedPanel card = new RoundedPanel(layout, Theme.SURFACE, Theme.LINE, Theme.RADIUS);
        card.setBorder(BorderFactory.createEmptyBorder(24, 24, 24, 24));
        return card;
    }

    /** Puts parts side by side, vertically centred, with {@code gap} between them and none outside. */
    public static JPanel row(int gap, Component... parts) {
        return line(gap, false, parts);
    }

    /** Like {@link #row} but pushed to the right edge. */
    public static JPanel rowRight(int gap, Component... parts) {
        return line(gap, true, parts);
    }

    private static JPanel line(int gap, boolean right, Component... parts) {
        JPanel p = new JPanel();
        p.setLayout(new BoxLayout(p, BoxLayout.X_AXIS));
        p.setOpaque(false);
        if (right) {
            p.add(Box.createHorizontalGlue());
        }
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                p.add(Box.createRigidArea(new Dimension(gap, 0)));
            }
            if (parts[i] instanceof JComponent jc) {
                jc.setAlignmentY(Component.CENTER_ALIGNMENT);
            }
            p.add(parts[i]);
        }
        return p;
    }

    /** Stacks components top to bottom, left-aligned. */
    public static JPanel column(Component... parts) {
        JPanel p = new JPanel();
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setOpaque(false);
        for (Component c : parts) {
            if (c instanceof JComponent jc) {
                jc.setAlignmentX(Component.LEFT_ALIGNMENT);
            }
            p.add(c);
        }
        return p;
    }

    public static Component gap(int size) {
        return Box.createRigidArea(new Dimension(size, size));
    }

    public static Border pad(int top, int left, int bottom, int right) {
        return BorderFactory.createEmptyBorder(top, left, bottom, right);
    }

    public static JPanel transparent(LayoutManager layout) {
        JPanel p = new JPanel(layout);
        p.setOpaque(false);
        return p;
    }

    /** Puts {@code content} in the middle of the available space. */
    public static JPanel centered(JComponent content) {
        JPanel p = new JPanel(new java.awt.GridBagLayout());
        p.setOpaque(false);
        p.add(content);
        return p;
    }

    /** A top bar: content on the left and right, a hairline underneath. */
    public static JPanel topBar(Component left, Component right) {
        JPanel bar = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = (Graphics2D) g;
                g2.setColor(Theme.LINE);
                g2.fillRect(0, getHeight() - 1, getWidth(), 1);
            }
        };
        bar.setBackground(Theme.SURFACE);
        bar.setBorder(pad(10, 20, 10, 20));
        if (left != null) {
            bar.add(left, BorderLayout.WEST);
        }
        if (right != null) {
            bar.add(right, BorderLayout.EAST);
        }
        return bar;
    }

    /** The liveQuiz wordmark: the four answer shapes and the name. */
    public static JComponent logo(float size) {
        return new Logo(size);
    }

    private static final class Logo extends PaintedComponent {
        private static final long serialVersionUID = 1L;
        private final float size;

        Logo(float size) {
            this.size = size;
            setFont(Theme.bold(size));
            int w = (int) (size * 1.3) + getFontMetrics(getFont()).stringWidth("liveQuiz") + 8;
            setPreferredSize(new Dimension(w, (int) (size * 1.4)));
            getAccessibleContext().setAccessibleName("liveQuiz");
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = Theme.smooth(g);
            double cell = size * 0.55;
            double top = (getHeight() - cell * 2) / 2.0;
            for (int i = 0; i < 4; i++) {
                AnswerStyle s = AnswerStyle.of(i);
                s.paintShape(g2, (i % 2) * cell, top + (i / 2) * cell, cell, s.background());
            }
            g2.setFont(getFont());
            g2.setColor(Theme.INK);
            var fm = g2.getFontMetrics();
            int x = (int) (cell * 2 + size * 0.25);
            int y = (getHeight() - fm.getHeight()) / 2 + fm.getAscent();
            g2.drawString("live", x, y);
            g2.setColor(Theme.ACCENT_TEXT);
            g2.drawString("Quiz", x + fm.stringWidth("live"), y);
            g2.dispose();
        }
    }
}
