package livequiz.client.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** WCAG 2.2 AA checks for the colour pairs the GUI uses (UI/UX slides: accessible colour). */
class ThemeContrastTest {

    private static final double AA_TEXT = 4.5;
    private static final double AA_LARGE = 3.0;

    private static void assertContrast(Color fg, Color bg, double min, String what) {
        double ratio = Theme.contrast(fg, bg);
        assertTrue(ratio >= min, String.format("%s: %.2f:1 is below %.1f:1", what, ratio, min));
    }

    @Test
    @DisplayName("TC-A01 the contrast formula gives 21:1 for black on white and 1:1 for equal colours")
    void formula() {
        assertEquals(21.0, Theme.contrast(Color.BLACK, Color.WHITE), 0.01);
        assertEquals(1.0, Theme.contrast(Theme.ACCENT, Theme.ACCENT), 0.0001);
    }

    @ParameterizedTest
    @DisplayName("TC-A02 answer tile text passes AA on its tile colour")
    @EnumSource(AnswerStyle.class)
    void answerTiles(AnswerStyle style) {
        assertContrast(style.foreground(), style.background(), AA_TEXT, style.name());
    }

    @Test
    @DisplayName("TC-A03 body, muted, link and status text pass AA on their backgrounds")
    void textPairs() {
        assertContrast(Theme.INK, Theme.BACKGROUND, AA_TEXT, "ink on background");
        assertContrast(Theme.INK, Theme.SURFACE, AA_TEXT, "ink on surface");
        assertContrast(Theme.MUTED, Theme.SURFACE, AA_TEXT, "muted on surface");
        assertContrast(Theme.MUTED, Theme.BACKGROUND, AA_TEXT, "muted on background");
        assertContrast(Theme.ON_ACCENT, Theme.ACCENT, AA_TEXT, "button text on accent");
        assertContrast(Theme.ON_ACCENT, Theme.ACCENT_HOVER, AA_TEXT, "button text on hover");
        assertContrast(Theme.ACCENT_TEXT, Theme.SURFACE, AA_TEXT, "accent text on surface");
        assertContrast(Theme.ACCENT_TEXT, Theme.ACCENT_SOFT, AA_TEXT, "accent text on soft accent");
        assertContrast(Theme.ON_STAGE, Theme.STAGE, AA_TEXT, "text on the dark stage");
        assertContrast(Theme.ON_STAGE_MUTED, Theme.STAGE, AA_TEXT, "muted text on the stage");
        assertContrast(Color.WHITE, Theme.SUCCESS, AA_TEXT, "white on success");
        assertContrast(Color.WHITE, Theme.ERROR, AA_TEXT, "white on error");
        assertContrast(Theme.ERROR, Theme.SURFACE, AA_TEXT, "error text");
        assertContrast(Theme.WARNING_INK, Theme.WARNING_BG, AA_TEXT, "warning banner");
    }

    @Test
    @DisplayName("TC-A04 the accent is visible as a non-text element on light and dark backgrounds")
    void nonText() {
        assertContrast(Theme.ACCENT, Theme.BACKGROUND, AA_LARGE, "accent on background");
        assertContrast(Theme.ACCENT, Theme.STAGE, AA_LARGE, "accent on stage");
    }

    @Test
    @DisplayName("TC-A05 touch targets are at least 44 px")
    void targetSize() {
        assertTrue(Theme.TARGET >= 44);
    }
}
