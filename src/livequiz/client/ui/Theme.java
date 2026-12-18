package livequiz.client.ui;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

import javax.swing.UIManager;

import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.fonts.inter.FlatInterFont;

/**
 * The design system: every colour, font and size the client uses lives here (DRY),
 * so screens stay consistent (UI principle 2 and Nielsen H4).
 *
 * <p>Colour follows the 60-30-10 rule from the UI/UX slides: about 60% neutral
 * background, 30% the ink and surface colours, 10% the coral accent, kept for the
 * one main action on each screen. The four answer colours always come with a shape,
 * so colour is never the only signal (accessibility).
 *
 * <p>Every text/background pair used here is checked against WCAG AA by
 * {@code ThemeContrastTest}.
 */
public final class Theme {

    private Theme() {
    }

    // ------------------------------------------------------------------ colours

    /** 60%: the page background. */
    public static final Color BACKGROUND = new Color(0xF4F5F9);
    /** Cards and panels on the background. */
    public static final Color SURFACE = Color.WHITE;
    /** Thin borders and dividers. */
    public static final Color LINE = new Color(0xE2E4EC);
    /** 30%: main text. */
    public static final Color INK = new Color(0x15161C);
    /** Secondary text. Still passes 4.5:1 on both BACKGROUND and SURFACE. */
    public static final Color MUTED = new Color(0x585C68);
    /** 10%: the accent for the main action on a screen. */
    public static final Color ACCENT = new Color(0xD63A1E);
    public static final Color ACCENT_HOVER = new Color(0xB52E15);
    public static final Color ON_ACCENT = Color.WHITE;
    /** The accent when it is used for text on the background: darker, so small text passes 4.5:1. */
    public static final Color ACCENT_TEXT = new Color(0xB52E15);
    /** A soft tint of the accent for highlights (your own row on the leaderboard). */
    public static final Color ACCENT_SOFT = new Color(0xFFE7E1);

    /** The dark stage behind questions on the host's projector view. */
    public static final Color STAGE = new Color(0x1B1C26);
    public static final Color ON_STAGE = Color.WHITE;
    public static final Color ON_STAGE_MUTED = new Color(0xB9BCC9);

    /** Meaning colours, always paired with an icon or text (never colour alone). */
    public static final Color SUCCESS = new Color(0x137A43);
    public static final Color ERROR = new Color(0xC42727);
    public static final Color WARNING_BG = new Color(0xFFF1C9);
    public static final Color WARNING_INK = new Color(0x5C4300);

    // ------------------------------------------------------------------ type

    /** One family only (Inter); hierarchy comes from size and weight. */
    public static final String FAMILY = FlatInterFont.FAMILY;
    public static final String FAMILY_SEMIBOLD = FlatInterFont.FAMILY_SEMIBOLD;

    public static Font regular(float size) {
        return new Font(FAMILY, Font.PLAIN, 1).deriveFont(size);
    }

    public static Font semibold(float size) {
        return new Font(FAMILY_SEMIBOLD, Font.PLAIN, 1).deriveFont(size);
    }

    public static Font bold(float size) {
        return new Font(FAMILY, Font.BOLD, 1).deriveFont(size);
    }

    public static final float BODY = 16f;
    public static final float SMALL = 14f;
    public static final float H3 = 20f;
    public static final float H2 = 28f;
    public static final float H1 = 40f;
    public static final float DISPLAY = 72f;

    // ------------------------------------------------------------------ sizes

    /** Minimum height for anything clickable (Fitts's law, 44 px). */
    public static final int TARGET = 44;
    public static final int GAP = 16;
    public static final int RADIUS = 14;

    // ------------------------------------------------------------------ set-up

    /** Installs FlatLaf with the bundled Inter font, so the app looks the same on every computer. */
    public static void install() {
        FlatInterFont.install();
        FlatLaf.setPreferredFontFamily(FAMILY);
        FlatLaf.setPreferredSemiboldFontFamily(FAMILY_SEMIBOLD);
        UIManager.put("defaultFont", regular(BODY));
        UIManager.put("Component.arc", 12);
        UIManager.put("Button.arc", 12);
        UIManager.put("TextComponent.arc", 10);
        UIManager.put("Component.focusWidth", 2);
        UIManager.put("Component.innerFocusWidth", 0);
        UIManager.put("Component.focusColor", new Color(0x1A5FD0));
        UIManager.put("Component.accentColor", ACCENT);
        UIManager.put("Panel.background", BACKGROUND);
        UIManager.put("Button.minimumWidth", 64);
        UIManager.put("ScrollBar.thumbArc", 999);
        UIManager.put("ScrollBar.width", 10);
        UIManager.put("ScrollPane.smoothScrolling", true);
        UIManager.put("TextField.margin", new java.awt.Insets(8, 10, 8, 10));
        UIManager.put("PasswordField.margin", new java.awt.Insets(8, 10, 8, 10));
        UIManager.put("TextArea.margin", new java.awt.Insets(8, 10, 8, 10));
        UIManager.put("Table.rowHeight", 36);
        UIManager.put("List.cellHeight", 40);
        UIManager.put("TitlePane.unifiedBackground", true);
        UIManager.put("ToolTip.font", regular(SMALL));
        FlatLightLaf.setup();
    }

    /** Turns on anti-aliasing for custom painting. */
    public static Graphics2D smooth(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        return g2;
    }

    /** Blends two colours: {@code t = 0} gives {@code a}, {@code t = 1} gives {@code b}. */
    public static Color mix(Color a, Color b, double t) {
        double k = Math.max(0, Math.min(1, t));
        return new Color(
                (int) Math.round(a.getRed() + (b.getRed() - a.getRed()) * k),
                (int) Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * k),
                (int) Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * k));
    }

    public static Color withAlpha(Color c, int alpha) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, Math.min(255, alpha)));
    }

    // ------------------------------------------------------------------ accessibility

    /** WCAG 2.2 contrast ratio between two colours, from 1 (none) to 21 (black on white). */
    public static double contrast(Color a, Color b) {
        double la = luminance(a);
        double lb = luminance(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    private static double luminance(Color c) {
        return 0.2126 * channel(c.getRed()) + 0.7152 * channel(c.getGreen()) + 0.0722 * channel(c.getBlue());
    }

    private static double channel(int value) {
        double v = value / 255.0;
        return v <= 0.04045 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
    }
}
