package app.arana.ui;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javafx.scene.paint.Color;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Color and contrast rules for {@code arana.css} over the two themes Arana ships, Primer Light and Primer Dark (pure:
 * reads the CSS text and does the WCAG arithmetic; {@code Color.web} needs no toolkit). Adapted from the Pauta app
 * template's {@code StyleContrastTest}: ICON-06, ICON-07, ICON-08, ICON-09, ICON-11, ICON-12, KBD-16.
 */
class StyleContrastTest {

    private static final List<String> THEMES = List.of("primer-light", "primer-dark");
    private static final List<String> ROLES = List.of("accent", "success", "warning", "danger");
    private static final Pattern RULE = Pattern.compile("([^{}]+)\\{([^{}]*)\\}");
    /** Any fixed color (ICON-08): a hex, an rgb()/rgba()/hsb()/hsba() value or a named color. */
    private static final Pattern FIXED = Pattern.compile(
            "#[0-9a-fA-F]{3,8}\\b|\\b(rgba?|hsba?)\\s*\\(|:\\s*(white|black|red|green|blue|gray|grey)\\s*;");

    private static final Pattern LADDER = Pattern.compile(
            "ladder\\(\\s*(-color-[a-z-]+)\\s*,\\s*(#[0-9a-fA-F]{6})\\s+49%\\s*,\\s*(#[0-9a-fA-F]{6})\\s+50%\\s*\\)");

    private record Rule(String selectors, String body) {}

    private static String read(String resource) throws Exception {
        try (InputStream in = Objects.requireNonNull(StyleContrastTest.class.getResourceAsStream(resource), resource)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).replaceAll("(?s)/\\*.*?\\*/", "");
        }
    }

    private static String app() throws Exception {
        return read("/app/arana/arana.css");
    }

    private static List<Rule> rules(String css) {
        List<Rule> rules = new ArrayList<>();
        Matcher m = RULE.matcher(css);
        while (m.find()) {
            rules.add(new Rule(m.group(1).strip().replaceAll("\\s+", " "), m.group(2)));
        }
        return rules;
    }

    private static Map<String, String> tokens(String block) {
        Map<String, String> tokens = new HashMap<>();
        Matcher m = Pattern.compile("(-[a-z][a-z0-9-]+)\\s*:\\s*([^;]+);").matcher(block);
        while (m.find()) {
            tokens.put(m.group(1), m.group(2).strip());
        }
        return tokens;
    }

    /** A theme's {@code .root} palette with arana.css's {@code .root} tokens over it, as the scene sees them. */
    private static Map<String, String> palette(String theme) throws Exception {
        String css = read("/atlantafx/base/theme/" + theme + ".css");
        int start = css.indexOf(".root {");
        Map<String, String> palette = tokens(css.substring(start, css.indexOf("\n}", start)));
        String app = app();
        int root = app.indexOf(".root {");
        palette.putAll(tokens(app.substring(root, app.indexOf("}", root))));
        return palette;
    }

    /** A token's color: aliases followed, a two-stop ladder over the ground evaluated as JavaFX does. */
    private static Color color(Map<String, String> palette, String token) {
        String value = Objects.requireNonNull(palette.get(token), token);
        while (palette.containsKey(value)) {
            value = palette.get(value);
        }
        Matcher ladder = LADDER.matcher(value);
        if (ladder.matches()) {
            double brightness = color(palette, ladder.group(1)).getBrightness();
            return Color.web(brightness < 0.495 ? ladder.group(2) : ladder.group(3));
        }
        return Color.web(value);
    }

    private static double luminance(Color c) {
        return 0.2126 * channel(c.getRed()) + 0.7152 * channel(c.getGreen()) + 0.0722 * channel(c.getBlue());
    }

    private static double channel(double v) {
        return v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
    }

    static double contrast(Color a, Color b) {
        double la = luminance(a);
        double lb = luminance(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    private static void atLeast(double min, Map<String, String> p, String ink, String ground, String theme) {
        double ratio = contrast(color(p, ink), color(p, ground));
        assertTrue(
                ratio >= min,
                theme + ": " + ink + " on " + ground + " is " + String.format("%.2f", ratio) + ":1, under " + min
                        + ":1");
    }

    @Test
    void contrastIsTheWcagRatio() {
        assertEquals(21.0, contrast(Color.BLACK, Color.WHITE), 1e-9);
    }

    /** ICON-08: a fixed color stands only in a token's definition on {@code .root}, never in a component rule. */
    @Test
    void componentRulesCarryNoFixedColor() throws Exception {
        for (Rule rule : rules(app())) {
            if (rule.selectors().equals(".root")) {
                continue;
            }
            assertFalse(FIXED.matcher(rule.body()).find(), rule.selectors() + " carries a fixed color");
        }
    }

    /** ICON-08: the fixed colors on {@code .root} are a scrim, a shadow, or inside a ladder() of the ground. */
    @Test
    void rootFixedColorsAreScrimShadowOrLadders() throws Exception {
        String app = app();
        int root = app.indexOf(".root {");
        tokens(app.substring(root, app.indexOf("}", root))).forEach((name, value) -> {
            if (FIXED.matcher(name + ": " + value + ";").find()) {
                assertTrue(
                        LADDER.matcher(value).matches() || name.equals("-arana-scrim") || name.equals("-arana-shadow"),
                        name + " is a fixed color outside a ladder() of the ground");
            }
        });
    }

    /** ICON-07: each state color is a token chained to a role, and the state rules use the token. */
    @Test
    void stateColorsAreTokens() throws Exception {
        Map<String, String> p = palette("primer-dark");
        assertEquals("-color-success-fg", p.get("-state-ok"));
        assertEquals("-color-accent-fg", p.get("-state-info"));
        assertEquals("-color-warning-fg", p.get("-state-warn"));
        assertEquals("-color-danger-fg", p.get("-state-error"));
        for (Rule rule : rules(app())) {
            boolean state = rule.selectors().matches(".*(status-pill|pauta-pill|dirty-mark|env-active|\\.danger).*");
            if (state && rule.body().contains("-fx-text-fill")) {
                assertTrue(rule.body().contains("-state-"), rule.selectors() + " paints a state without its token");
            }
        }
    }

    /** ICON-09: no readable text in the ~3:1 subtle ink; muted text is 4.5:1 on the default, subtle and overlay grounds. */
    @Test
    void readableTextIsMutedOrStronger() throws Exception {
        Pattern subtle = Pattern.compile("-fx-(text-)?fill\\s*:\\s*-color-fg-subtle\\b");
        for (Rule rule : rules(app())) {
            assertFalse(
                    subtle.matcher(rule.body()).find(), rule.selectors() + " sets readable text in the subtle role");
        }
        for (String theme : THEMES) {
            Map<String, String> p = palette(theme);
            for (String ground : List.of("-color-bg-default", "-color-bg-subtle", "-color-bg-overlay")) {
                atLeast(4.5, p, "-color-fg-muted", ground, theme);
                atLeast(4.5, p, "-color-fg-default", ground, theme);
            }
        }
    }

    /** ICON-10: text in a role's tint reads at 4.5:1 on the default and subtle grounds. */
    @Test
    void roleTintsAreReadable() throws Exception {
        for (String theme : THEMES) {
            Map<String, String> p = palette(theme);
            for (String role : ROLES) {
                atLeast(4.5, p, "-color-" + role + "-fg", "-color-bg-default", theme);
                atLeast(4.5, p, "-color-" + role + "-fg", "-color-bg-subtle", theme);
            }
        }
    }

    /** ICON-11: the emphasis ink is 4.5:1 on every role's emphasis fill. */
    @Test
    void emphasisInkReadsOnEveryEmphasisFill() throws Exception {
        for (String theme : THEMES) {
            Map<String, String> p = palette(theme);
            for (String role : ROLES) {
                atLeast(4.5, p, "-color-fg-emphasis", "-color-" + role + "-emphasis", theme);
            }
        }
        assertFalse(app().matches("(?s).*-fx-text-fill\\s*:\\s*white.*"), "white ink instead of -color-fg-emphasis");
    }

    /** ICON-12: one focus ring color, the accent emphasis, 3:1 on every surface. */
    @Test
    void focusRingStandsOutOnEverySurface() throws Exception {
        for (String theme : THEMES) {
            Map<String, String> p = palette(theme);
            assertEquals("-color-accent-emphasis", p.get("-focus-ring"));
            for (String ground :
                    List.of("-color-bg-default", "-color-bg-subtle", "-color-bg-inset", "-color-bg-overlay")) {
                atLeast(3.0, p, "-focus-ring", ground, theme);
            }
        }
    }

    /** KBD-16: the :focus-visible layer is the stylesheet's last block and covers every kind of control. */
    @Test
    void focusRingIsTheLastLayerAndCoversEveryControl() throws Exception {
        List<Rule> rules = rules(app());
        int firstFocus = -1;
        for (int i = 0; i < rules.size(); i++) {
            if (rules.get(i).selectors().contains(":focus-visible")) {
                firstFocus = firstFocus < 0 ? i : firstFocus;
            } else {
                assertTrue(firstFocus < 0, rules.get(i).selectors() + " comes after the focus ring");
            }
        }
        String selectors = String.join(",", rules.stream().map(Rule::selectors).toList());
        for (String control : List.of(
                ".button",
                ".toggle-button",
                ".menu-button",
                ".hyperlink",
                ".combo-box-base",
                ".check-box",
                ".radio-button",
                ".text-input",
                "*")) {
            assertTrue(selectors.contains(control + ":focus-visible"), control + " has no focus ring");
        }
    }

    /** ICON-06, MENU-15: the keyboard color is one ladder token, 4.5:1 on the default and subtle grounds. */
    @Test
    void keyboardColorReadsOnEveryGround() throws Exception {
        for (String theme : THEMES) {
            Map<String, String> p = palette(theme);
            assertTrue(LADDER.matcher(p.get("-state-key")).matches(), "-state-key is a ladder over the ground");
            atLeast(4.5, p, "-state-key", "-color-bg-default", theme);
            atLeast(4.5, p, "-state-key", "-color-bg-subtle", theme);
        }
        String app = app();
        assertTrue(
                app.matches("(?s).*\\.menu-chord \\{[^}]*-fx-text-fill: -state-key;.*"), "menu chords use -state-key");
        assertTrue(app.matches("(?s).*\\.kbd \\{[^}]*-fx-text-fill: -state-key;.*"), "key chips use -state-key");
    }
}
