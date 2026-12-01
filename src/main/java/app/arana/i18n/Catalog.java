package app.arana.i18n;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * Arana's message catalog: {@code tr("some.key")} is how text reaches a control (INTL-07). After the Pauta app
 * template's {@code i18n/Messages}.
 *
 * <p>English ({@code messages.properties}) is the base and the fallback; each other language is an overlay,
 * {@code messages_<lang>.properties} (INTL-01). Read with a UTF-8 reader from this module's own resources. A missing
 * key renders as the key itself, never an exception; {@code CatalogTest} holds every catalog to the same keys
 * (INTL-08). The language and the locale that formats dates and numbers are chosen once, at start-up (INTL-14).
 */
public final class Catalog {

    /** The bundled languages, code to endonym, English first (INTL-01: six is the floor). */
    private static final Map<String, String> LANGUAGES = new LinkedHashMap<>();

    static {
        LANGUAGES.put("en", "English");
        LANGUAGES.put("es", "Español");
        LANGUAGES.put("pt", "Português");
        LANGUAGES.put("fr", "Français");
        LANGUAGES.put("it", "Italiano");
        LANGUAGES.put("de", "Deutsch");
    }

    /** An argument placeholder ({@code {0}}, {@code {1,number,#}}): what makes a value a pattern. */
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\s*\\d");

    private static final Map<String, String> BASE = load("en");
    private static Map<String, String> active = BASE;
    private static String current = "en";

    /** The locale the JVM started with: the system's, region and all (INTL-14). */
    private static final Locale SYSTEM = Locale.getDefault();

    private Catalog() {}

    /**
     * Starts the catalog in the language the settings choose ({@code pref}, "" for the system's), or the system's, or
     * English, and makes the locale that formats dates and numbers the JVM's default (INTL-14): {@link #locale} says
     * which.
     */
    public static synchronized void start(String pref) {
        Locale locale = locale(pref, SYSTEM);
        if (!locale.equals(Locale.getDefault())) {
            Locale.setDefault(locale);
        }
        init(resolve(pref, SYSTEM.getLanguage()));
    }

    /**
     * The locale for dates and numbers (INTL-14). With no bundled language chosen, the system's locale whole,
     * whatever language the menus are in; with the system's own language chosen, the system's locale, its region
     * kept; with another language chosen, that bare language.
     */
    public static Locale locale(String pref, Locale system) {
        if (!LANGUAGES.containsKey(pref)) {
            return system;
        }
        if (pref.equals(system.getLanguage())) {
            return system;
        }
        return Locale.of(pref);
    }

    /**
     * The language the menus are in: the explicit choice if bundled, else the system's if bundled, else English. A
     * blank {@code pref} follows the system.
     */
    public static String resolve(String pref, String systemLanguage) {
        if (LANGUAGES.containsKey(pref)) {
            return pref;
        }
        if (LANGUAGES.containsKey(systemLanguage)) {
            return systemLanguage;
        }
        return "en";
    }

    /** Loads English plus the chosen language's overlay; an unknown code means English. */
    public static synchronized void init(String language) {
        current = LANGUAGES.containsKey(language) ? language : "en";
        active = "en".equals(current) ? BASE : load(current);
    }

    /** The language in use. */
    public static String current() {
        return current;
    }

    /** The bundled languages, code to endonym, in the order Settings lists them. */
    public static Map<String, String> available() {
        return new LinkedHashMap<>(LANGUAGES);
    }

    /** The text of {@code key} in the language in use, then English, then the key itself; {@code args} fill it. */
    public static String tr(String key, @Nullable Object... args) {
        String value = active.get(key);
        if (value == null) {
            value = BASE.get(key);
        }
        if (value == null) {
            return key;
        }
        return render(value, args);
    }

    /** {@link #tr} without arguments: what the command registry reads titles with. */
    public static String text(String key) {
        return tr(key);
    }

    /** Whether the English base catalog has {@code key}. */
    public static boolean has(String key) {
        return BASE.containsKey(key);
    }

    /**
     * Whether a value is a {@link MessageFormat} pattern. Decided by the value, never by the call: a value with a
     * placeholder doubles its apostrophes ({@code ''}), one without writes them single (INTL-09).
     */
    public static boolean isPattern(String value) {
        return PLACEHOLDER.matcher(value).find();
    }

    static String render(String value, @Nullable Object @Nullable [] args) {
        if (!isPattern(value)) {
            return value;
        }
        try {
            // The JVM's default locale, which start() set: never one built from the bare language (INTL-14).
            return new MessageFormat(value).format(args == null ? new Object[0] : args);
        } catch (IllegalArgumentException e) {
            return value; // a malformed pattern must not take the UI down
        }
    }

    /** Every key and raw value of one catalog, for the parity test. */
    public static Map<String, String> bundle(String language) {
        return load(language);
    }

    private static Map<String, String> load(String language) {
        String name = "en".equals(language) ? "messages.properties" : "messages_" + language + ".properties";
        var properties = new Properties();
        try (InputStream in = Catalog.class.getResourceAsStream(name)) {
            if (in != null) {
                properties.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            }
        } catch (IOException e) {
            // an unreadable catalog leaves the map empty: tr() falls back to English, then to the key
        }
        Map<String, String> map = new HashMap<>();
        for (String key : properties.stringPropertyNames()) {
            map.put(key, properties.getProperty(key));
        }
        return map;
    }
}
