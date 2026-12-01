package app.arana.ui;

import java.util.List;

import javafx.application.ColorScheme;

import app.arana.run.AppState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The theme choice (ICON-16) and the UI zoom's stylesheet scaling (WIN-12), as pure decisions. */
class AppearanceTest {

    @Test
    void theSystemThemeFollowsTheSystemsScheme() {
        assertTrue(Appearance.isDark(AppState.THEME_SYSTEM, ColorScheme.DARK));
        assertFalse(Appearance.isDark(AppState.THEME_SYSTEM, ColorScheme.LIGHT));
        assertFalse(Appearance.isDark(AppState.THEME_SYSTEM, null));
        assertTrue(Appearance.isDark(AppState.THEME_DARK, ColorScheme.LIGHT));
        assertFalse(Appearance.isDark(AppState.THEME_LIGHT, ColorScheme.DARK));
    }

    @Test
    void aZoomMultipliesEveryPixelLengthAndLeavesRelativeOnesAlone() {
        String css = ".root { -fx-font-size: 14px; -fx-padding: 4px 8px; -fx-spacing: 1.25em; }"
                + " .a { -fx-border-width: 0.5px; -fx-pref-width: 50%; }";
        assertEquals(css, Appearance.scale(css, 100));
        String zoomed = Appearance.scale(css, 150);
        assertTrue(zoomed.contains("-fx-font-size: 21px"), zoomed);
        assertTrue(zoomed.contains("-fx-padding: 6px 12px"), zoomed);
        assertTrue(zoomed.contains("1.25em"), zoomed);
        assertTrue(zoomed.contains("0.75px"), zoomed);
        assertTrue(zoomed.contains("50%"), zoomed);
        assertTrue(Appearance.scale("#a1px { -x: 10px; }", 200).contains("#a1px"), "a name is not a length");
    }

    @Test
    void theZoomStepsWithinItsRange() {
        assertEquals(110, Appearance.in(100));
        assertEquals(90, Appearance.out(100));
        assertEquals(AppState.MAX_UI_ZOOM, Appearance.in(AppState.MAX_UI_ZOOM));
        assertEquals(AppState.MIN_UI_ZOOM, Appearance.out(AppState.MIN_UI_ZOOM));
        List<Integer> levels = Appearance.levels();
        assertEquals(AppState.MIN_UI_ZOOM, levels.getFirst());
        assertEquals(AppState.MAX_UI_ZOOM, levels.getLast());
        assertTrue(levels.contains(AppState.DEFAULT_UI_ZOOM));
    }
}
