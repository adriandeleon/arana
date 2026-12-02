package app.arana.ui;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javafx.application.ColorScheme;
import javafx.beans.binding.DoubleBinding;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ReadOnlyDoubleProperty;
import javafx.beans.property.ReadOnlyDoubleWrapper;
import javafx.scene.Scene;
import javafx.scene.control.DialogPane;
import javafx.stage.Window;

import app.arana.run.AppState;
import org.jspecify.annotations.Nullable;

import static app.arana.i18n.Catalog.tr;

/**
 * The theme and the UI zoom, after the Pauta app template's {@code Themes} and {@code UiZoom}.
 *
 * <p>The theme is Caret & Ink, Editora's light or dark pair (ICON-04, ICON-05), or follows the system's color scheme and changes with it (ICON-16): {@link
 * #isDark} decides, the main window listens.
 *
 * <p>The UI zoom (WIN-12) scales the whole interface from one setting. The stylesheets are written at 100% in pixels;
 * at any other zoom every window gets a copy of the theme and of {@code arana.css} with each pixel length multiplied
 * ({@link #scale}), the root font size among them, so every font follows and the menus' 14 and 11 px follow too
 * (MENU-16). The few sizes the code fixes are bound to {@link #factor} instead. Scaling is string work over the theme's
 * 160 KB, so {@link #prepare} runs it off the FX thread and the switch only swaps URLs.
 */
final class Appearance {

    /** Arana's own stylesheet. */
    static final String APP_CSS = "/app/arana/arana.css";

    private static final Logger LOG = Logger.getLogger(Appearance.class.getName());
    private static final Pattern PX = Pattern.compile("(?<![\\w.-])(-?\\d*\\.?\\d+)px\\b");
    private static final ReadOnlyDoubleWrapper FACTOR = new ReadOnlyDoubleWrapper(1);
    /** Each scaled sheet, by its URL and percent, as a {@code data:} URL. */
    private static final Map<String, String> SCALED = new ConcurrentHashMap<>();

    private Appearance() {}

    // ------------------------------------------------------------------------------------------------ theme

    /** Windows' own high-contrast preference (ACC-09). */
    static final String WINDOWS_HIGH_CONTRAST = "Windows.SPI.HighContrast";

    /** The high-contrast sheet: Caret & Ink Dark's roles set to black, white and saturated states (ACC-09). */
    static final String HIGH_CONTRAST_CSS = "/app/arana/high-contrast.css";

    /** Whether Windows' high-contrast mode is on now. FX thread. */
    static boolean systemHighContrast() {
        return Boolean.TRUE.equals(javafx.application.Platform.getPreferences().get(WINDOWS_HIGH_CONTRAST));
    }

    /** The theme in effect: high contrast while the system asks for it, else {@code chosen}. Pure. */
    static String effective(String chosen, boolean systemHighContrast) {
        return systemHighContrast ? AppState.THEME_HIGH_CONTRAST : chosen;
    }

    /**
     * Puts the high-contrast sheet last on {@code own}, the main window's scene, which may not be showing yet, and on
     * every open window's scene and dialog pane, or takes it off. Its {@code .root} roles then win over the theme's and
     * over arana.css's own.
     */
    static void highContrast(boolean on, Scene own) {
        String sheet = Objects.requireNonNull(Appearance.class.getResource(HIGH_CONTRAST_CSS))
                .toExternalForm();
        place(own.getStylesheets(), sheet, on);
        for (Window window : Window.getWindows()) {
            Scene scene = window.getScene();
            if (scene == null) {
                continue;
            }
            place(scene.getStylesheets(), sheet, on);
            if (scene.getRoot() instanceof DialogPane pane) {
                place(pane.getStylesheets(), sheet, on);
            }
        }
    }

    private static void place(List<String> sheets, String sheet, boolean on) {
        sheets.remove(sheet);
        if (on) {
            sheets.add(sheet);
        }
    }

    /** Whether {@code theme} is dark when the system's color scheme is {@code system}. Pure. */
    static boolean isDark(String theme, @Nullable ColorScheme system) {
        return switch (theme) {
            case AppState.THEME_DARK, AppState.THEME_HIGH_CONTRAST -> true;
            case AppState.THEME_LIGHT -> false;
            default -> system == ColorScheme.DARK;
        };
    }

    /** How the theme is named to the user. */
    static String label(String theme) {
        return switch (theme) {
            case AppState.THEME_DARK -> tr("theme.dark");
            case AppState.THEME_LIGHT -> tr("theme.light");
            case AppState.THEME_HIGH_CONTRAST -> tr("theme.highContrast");
            default -> tr("theme.system");
        };
    }

    /** The Caret & Ink pair (ICON-05): Editora's two AtlantaFX themes, copied unchanged. */
    static final String LIGHT_THEME = "/app/arana/editora-light.css";

    static final String DARK_THEME = "/app/arana/editora-dark.css";

    /** Caret & Ink, light or dark, at {@code percent}: the bundled sheet at 100%, a scaled copy otherwise. */
    static String userAgent(boolean dark, int percent) {
        String resource = dark ? DARK_THEME : LIGHT_THEME;
        String base =
                Objects.requireNonNull(Appearance.class.getResource(resource)).toExternalForm();
        if (AppState.clampUiZoom(percent) == AppState.DEFAULT_UI_ZOOM) {
            return precompiled(resource, base);
        }
        return zoomed(base, percent, () -> Appearance.class.getResourceAsStream(resource));
    }

    /** {@code arana.css} at {@code percent}. */
    static String appSheet(int percent) {
        String base =
                Objects.requireNonNull(Appearance.class.getResource(APP_CSS)).toExternalForm();
        if (AppState.clampUiZoom(percent) == AppState.DEFAULT_UI_ZOOM) {
            return precompiled(APP_CSS, base);
        }
        return zoomed(base, percent, () -> Appearance.class.getResourceAsStream(APP_CSS));
    }

    /**
     * PERF-17: the release build precompiles each stylesheet to a {@code .bss} beside it ({@link StyleCompiler}),
     * which loads without being parsed; at 100% the window takes that one when it is there. A zoomed sheet is the
     * {@code .css} text scaled, and a development build has no {@code .bss}: both take the {@code .css}.
     */
    static String precompiled(String cssResource, String cssUrl) {
        var bss = Appearance.class.getResource(cssResource.substring(0, cssResource.length() - 4) + ".bss");
        return bss == null ? cssUrl : bss.toExternalForm();
    }

    // ------------------------------------------------------------------------------------------------- zoom

    /** The zoom as a factor, 1 at 100%. FX thread. */
    static ReadOnlyDoubleProperty factor() {
        return FACTOR.getReadOnlyProperty();
    }

    static void setFactor(int percent) {
        FACTOR.set(AppState.clampUiZoom(percent) / 100.0);
    }

    /** {@code px} at the current zoom, following it. */
    static DoubleBinding times(double px) {
        return FACTOR.multiply(px);
    }

    /** Binds {@code property} to {@code px} at the current zoom: a fixed size of the code, zoomed. */
    static void bind(DoubleProperty property, double px) {
        property.bind(times(px));
    }

    /** One step larger, up to the largest. Pure. */
    static int in(int percent) {
        return AppState.clampUiZoom(percent + AppState.UI_ZOOM_STEP);
    }

    /** One step smaller, down to the smallest. Pure. */
    static int out(int percent) {
        return AppState.clampUiZoom(percent - AppState.UI_ZOOM_STEP);
    }

    /** The zoom levels the Settings window and the palette offer. */
    static List<Integer> levels() {
        var out = new java.util.ArrayList<Integer>();
        for (int p = AppState.MIN_UI_ZOOM; p <= AppState.MAX_UI_ZOOM; p += AppState.UI_ZOOM_STEP) {
            out.add(p);
        }
        return out;
    }

    /** Builds the scaled sheets for {@code percent}, both themes and Arana's own. Blocking: off the FX thread. */
    static void prepare(int percent) {
        userAgent(true, percent);
        userAgent(false, percent);
        appSheet(percent);
    }

    /**
     * A stylesheet at {@code percent}: every pixel length multiplied, rounded to a hundredth. An em or a percentage
     * is relative already and is left alone. Pure.
     */
    static String scale(String css, int percent) {
        if (percent == AppState.DEFAULT_UI_ZOOM) {
            return css;
        }
        double factor = percent / 100.0;
        Matcher m = PX.matcher(css);
        var out = new StringBuilder(css.length() + 256);
        while (m.find()) {
            double scaled = Math.round(Double.parseDouble(m.group(1)) * factor * 100) / 100.0;
            String number = scaled == Math.rint(scaled)
                    ? Long.toString((long) scaled)
                    : String.format(Locale.ROOT, "%s", scaled);
            m.appendReplacement(out, Matcher.quoteReplacement(number + "px"));
        }
        m.appendTail(out);
        return out.toString();
    }

    /**
     * Swaps the stylesheet {@code from} for {@code to} in every open window: the scenes, and the dialog panes, which
     * carry the sheets of the window that opened them.
     */
    static void swap(String from, String to) {
        if (from.equals(to)) {
            return;
        }
        for (Window window : Window.getWindows()) {
            Scene scene = window.getScene();
            if (scene == null) {
                continue;
            }
            replace(scene.getStylesheets(), from, to);
            if (scene.getRoot() instanceof DialogPane pane) {
                replace(pane.getStylesheets(), from, to);
            }
        }
    }

    private static void replace(List<String> sheets, String from, String to) {
        int at = sheets.indexOf(from);
        if (at >= 0) {
            sheets.set(at, to);
        }
    }

    private interface Source {
        @Nullable
        InputStream open() throws IOException;
    }

    private static String zoomed(String base, int percent, Source source) {
        int p = AppState.clampUiZoom(percent);
        if (p == AppState.DEFAULT_UI_ZOOM) {
            return base;
        }
        return SCALED.computeIfAbsent(base + "@" + p, k -> {
            try (InputStream in = source.open()) {
                if (in == null) {
                    LOG.warning("Can't read " + base + " to zoom it; it stays at 100%");
                    return base;
                }
                String css = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                return "data:text/css;base64,"
                        + Base64.getEncoder().encodeToString(scale(css, p).getBytes(StandardCharsets.UTF_8));
            } catch (IOException e) {
                LOG.log(Level.WARNING, "Can't read " + base + " to zoom it; it stays at 100%", e);
                return base;
            }
        });
    }
}
