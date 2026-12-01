package app.arana.i18n;

import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;

/**
 * Arana's message catalog ({@code app/arana/i18n/messages.properties}): the commands' titles and descriptions and why a
 * command can't run (KBD-03). English only so far; the translations come with INTL-01.
 */
public final class Catalog {

    private static final ResourceBundle BUNDLE =
            ResourceBundle.getBundle("app.arana.i18n.messages", Locale.ROOT, Catalog.class.getModule());

    private Catalog() {}

    /** The text of {@code key}; a key the catalog doesn't have is a bug, and says so. */
    public static String text(String key) {
        try {
            return BUNDLE.getString(key);
        } catch (MissingResourceException e) {
            throw new IllegalStateException("No " + key + " in the message catalog", e);
        }
    }

    public static boolean has(String key) {
        return BUNDLE.containsKey(key);
    }
}
