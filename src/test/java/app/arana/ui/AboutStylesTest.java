package app.arana.ui;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** ABOUT-10 and TBAR-14, as the stylesheet writes them. */
class AboutStylesTest {

    private static String css() throws IOException {
        try (InputStream in = AboutStylesTest.class.getResourceAsStream("/app/arana/arana.css")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String rule(String css, String selector) {
        Matcher m = Pattern.compile(Pattern.quote(selector) + "\\s*\\{([^}]*)}").matcher(css);
        assertTrue(m.find(), selector + " has a rule");
        return m.group(1);
    }

    /** ABOUT-10: an available update is bold amber, amber nowhere else in About; current is green, failed red. */
    @Test
    void anAvailableUpdateStandsOut() throws IOException {
        assertEquals("about-update-available", AboutDialog.updateStyle(UpdateCoordinator.State.AVAILABLE));
        assertEquals("about-update-current", AboutDialog.updateStyle(UpdateCoordinator.State.UP_TO_DATE));
        assertEquals("about-update-failed", AboutDialog.updateStyle(UpdateCoordinator.State.FAILED));
        assertEquals("about-update-muted", AboutDialog.updateStyle(UpdateCoordinator.State.NEVER));
        assertEquals("about-update-muted", AboutDialog.updateStyle(UpdateCoordinator.State.CHECKING));
        String css = css();
        String available = rule(css, ".about-update-available");
        assertTrue(available.contains("-state-warn") && available.contains("bold"), available);
        assertTrue(rule(css, ".about-update-current").contains("-state-ok"));
        assertTrue(rule(css, ".about-update-failed").contains("-state-error"));
        Matcher about =
                Pattern.compile("\\.about[\\w-]*\\s*\\{[^}]*-state-warn[^}]*}").matcher(css);
        int amber = 0;
        while (about.find()) {
            amber++;
        }
        assertEquals(1, amber, "only the update-available line is amber in About");
    }

    /** TBAR-14: every tooltip shows after the same 400 ms, from the stylesheet. */
    @Test
    void everyTooltipHasOneDelay() throws IOException {
        assertTrue(rule(css(), ".tooltip").contains("-fx-show-delay: 400ms"));
    }
}
