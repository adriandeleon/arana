package app.arana.ui;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** MENU-18: the stylesheet gives a menu row the family's padding and the popup its radius and its shadow. */
class MenuLookTest {

    private static String rule(String selector) throws Exception {
        String css;
        try (InputStream in = Objects.requireNonNull(MenuLookTest.class.getResourceAsStream("/app/arana/arana.css"))) {
            css = new String(in.readAllBytes(), StandardCharsets.UTF_8).replaceAll("(?s)/\\*.*?\\*/", "");
        }
        Matcher m = Pattern.compile("(?m)^" + Pattern.quote(selector) + " \\{([^}]*)\\}")
                .matcher(css);
        assertTrue(m.find(), selector + " has a rule of its own");
        return m.group(1);
    }

    @Test
    void aRowIsEightByTwelve() throws Exception {
        assertTrue(rule(".context-menu .menu-item").contains("-fx-padding: 8 12 8 12;"));
    }

    @Test
    void theCardIsRoundedAndItsShadowNeverReachesAbove() throws Exception {
        String menu = rule(".context-menu");
        assertTrue(menu.contains("-fx-background-radius: 8, 7;"), menu);
        Matcher shadow = Pattern.compile("dropshadow\\(gaussian, [^,]+, ([0-9.]+), [0-9.]+, ([0-9.-]+), ([0-9.-]+)\\)")
                .matcher(menu);
        assertTrue(shadow.find(), menu);
        double radius = Double.parseDouble(shadow.group(1));
        double offsetY = Double.parseDouble(shadow.group(3));
        assertEquals(16, radius);
        assertEquals(0, Double.parseDouble(shadow.group(2)));
        assertTrue(offsetY >= radius, "the offset is at least the radius");
    }
}
