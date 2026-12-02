package app.arana.i18n;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The message catalogs (INTL-01, INTL-08, INTL-09, INTL-12, INTL-13), the start-up language (INTL-14), and CONF-14. */
class CatalogTest {

    private static final List<String> LANGUAGES = List.of("en", "es", "pt", "fr", "it", "de");

    @AfterEach
    void english() {
        Catalog.init("en");
    }

    @Test
    void sixLanguagesShipAndTheSettingsListThemAll() {
        assertEquals(LANGUAGES, List.copyOf(Catalog.available().keySet())); // INTL-01, INTL-02
        for (String language : LANGUAGES) {
            assertTrue(Catalog.bundle(language).size() > 500, language);
        }
    }

    /** INTL-08: every catalog has the base's keys, no more, each with a value. */
    @Test
    void everyCatalogHasEveryKeyAndNoMore() {
        Map<String, String> base = Catalog.bundle("en");
        for (String language : LANGUAGES) {
            Map<String, String> other = Catalog.bundle(language);
            var missing = new TreeSet<>(base.keySet());
            missing.removeAll(other.keySet());
            var extra = new TreeSet<>(other.keySet());
            extra.removeAll(base.keySet());
            assertTrue(missing.isEmpty(), language + " misses " + missing);
            assertTrue(extra.isEmpty(), language + " has extra " + extra);
            other.forEach((k, v) -> assertTrue(!v.isBlank(), language + " leaves " + k + " empty"));
        }
    }

    /** A value with a placeholder in English is one in every language, with the same placeholders. */
    @Test
    void translationsKeepThePlaceholders() {
        Map<String, String> base = Catalog.bundle("en");
        Pattern index = Pattern.compile("\\{(\\d)");
        for (String language : LANGUAGES) {
            Catalog.bundle(language).forEach((k, v) -> {
                assertEquals(indices(index, base.get(k)), indices(index, v), language + " " + k);
            });
        }
    }

    /** INTL-12: every pattern parses, each formats without throwing, and no value counts with "(s)". */
    @Test
    void everyPatternParsesAndFormats() {
        for (String language : LANGUAGES) {
            Catalog.bundle(language).forEach((k, v) -> {
                if (!Catalog.isPattern(v)) {
                    return;
                }
                var format = new MessageFormat(v); // throws on a malformed pattern
                Object[] args = new Object[5];
                for (int i = 0; i < args.length; i++) {
                    boolean numeric = v.contains("{" + i + ",number") || v.contains("{" + i + ",choice");
                    args[i] = numeric ? (Object) 2 : "x";
                }
                String out = format.format(args);
                assertTrue(!Catalog.isPattern(out), language + " " + k + " leaves a placeholder: " + out);
                assertTrue(!v.contains("(s)"), language + " " + k + " counts with (s)");
            });
        }
    }

    /** INTL-09, the four mistakes: a lone apostrophe in a pattern, a doubled one in plain text, and in choice limbs. */
    @Test
    void apostrophesAreWrittenForWhatTheValueIs() {
        for (String language : LANGUAGES) {
            Catalog.bundle(language).forEach((k, v) -> {
                String where = language + " " + k + ": " + v;
                if (!Catalog.isPattern(v)) {
                    assertTrue(!v.contains("''"), "doubled apostrophe in plain text, " + where);
                    return;
                }
                var outside = new StringBuilder();
                for (String limb : limbs(v, outside)) {
                    String rest = stripQuotedBraces(limb);
                    if (Catalog.isPattern(limb)) {
                        assertTrue(rest.replace("''''", "").indexOf('\'') < 0, "limb wants '''' in " + where);
                    } else {
                        assertTrue(rest.replace("''", "").indexOf('\'') < 0, "limb wants '' in " + where);
                    }
                }
                assertTrue(
                        stripQuotedBraces(outside.toString()).replace("''", "").indexOf('\'') < 0,
                        "lone apostrophe in a pattern, " + where);
            });
        }
    }

    /** INTL-11: names of files, headers, protocols and tools read the same in every language. */
    @Test
    void technicalNamesStayUntranslated() {
        List<String> names = List.of(
                ".http",
                "http-client.env.json",
                "$shared",
                "Content-Type",
                "JSON",
                "HTTP",
                "cURL",
                "Node.js",
                "Editora",
                "Arana",
                "Pauta",
                "MUST",
                "SHOULD",
                "# @no-",
                "-d @file",
                "Ctrl");
        Map<String, String> base = Catalog.bundle("en");
        for (String language : LANGUAGES) {
            Catalog.bundle(language).forEach((k, v) -> {
                for (String name : names) {
                    if (base.get(k).contains(name)) {
                        assertTrue(v.contains(name), language + " " + k + " loses " + name + ": " + v);
                    }
                }
            });
        }
    }

    /** CONF-10: only an action that can't be taken back says so: deleting a request and clearing a history. */
    @Test
    void onlyWhatCantBeUndoneSaysSo() {
        var says = new TreeSet<String>();
        Catalog.bundle("en").forEach((k, v) -> {
            if (v.contains("This cannot be undone.")) {
                says.add(k);
            }
        });
        assertEquals(Set.of("request.deleteText", "history.clearText"), says);
    }

    /** INTL-13: a chord's modifiers are never translated. */
    @Test
    void noCatalogTranslatesAModifier() {
        Pattern modifier = Pattern.compile("\\b(Strg|Umschalt|Maj|Mayús|Maiusc)\\b");
        for (String language : LANGUAGES) {
            Catalog.bundle(language)
                    .forEach((k, v) -> assertTrue(
                            !modifier.matcher(v).find(), language + " " + k + " translates a modifier: " + v));
        }
    }

    @Test
    void aMissingKeyFallsBackToEnglishThenToTheKey() {
        Catalog.init("de");
        assertEquals("de", Catalog.current());
        assertEquals("no.such.key", Catalog.tr("no.such.key"));
        assertTrue(!Catalog.tr("button.cancel").isBlank());
        Catalog.init("xx");
        assertEquals("en", Catalog.current());
        assertEquals("Cancel", Catalog.tr("button.cancel"));
    }

    /** INTL-14's four cases: the language for the menus and the locale for dates and numbers. */
    @Test
    void theLanguageAndTheLocaleFollowTheFourCases() {
        Locale mexico = Locale.of("es", "MX");
        Locale japan = Locale.of("ja", "JP");
        // none chosen, a catalog for the system's language: that language, the system's locale whole
        assertEquals("es", Catalog.resolve("", mexico.getLanguage()));
        assertEquals(mexico, Catalog.locale("", mexico));
        // none chosen, no catalog for it: English, the system's locale still whole
        assertEquals("en", Catalog.resolve("", japan.getLanguage()));
        assertEquals(japan, Catalog.locale("", japan));
        // the system's own language chosen: its region kept
        assertEquals("es", Catalog.resolve("es", mexico.getLanguage()));
        assertEquals(mexico, Catalog.locale("es", mexico));
        // another language chosen: the bare language
        assertEquals("de", Catalog.resolve("de", mexico.getLanguage()));
        assertEquals(Locale.of("de"), Catalog.locale("de", mexico));
        // a code no catalog has is no choice at all
        assertEquals("es", Catalog.resolve("xx", "es"));
        assertEquals(mexico, Catalog.locale("xx", mexico));
    }

    @Test
    void startSetsTheDefaultLocaleAndTheCatalogFormatsWithIt() {
        Locale before = Locale.getDefault();
        try {
            Catalog.start("de");
            assertEquals("de", Catalog.current());
            assertEquals("de", Locale.getDefault().getLanguage());
            assertTrue(Catalog.tr("status.copiedMessages", 1234).contains("1.234"));
        } finally {
            Locale.setDefault(before);
            Catalog.init("en");
        }
    }

    /**
     * CONF-14: no dialog shows JavaFX's stock buttons, which are worded in the JVM's locale, not the catalog's. The
     * app's {@code TextInputDialog} swaps its stock pair for catalog-worded ones before it is shown.
     */
    @Test
    void noDialogUsesAStockButton() throws IOException {
        Pattern stock = Pattern.compile("ButtonType\\.(OK|YES|NO|CANCEL|APPLY|CLOSE)\\b|new ChoiceDialog");
        List<String> found = new ArrayList<>();
        for (Path file : sources()) {
            List<String> lines = Files.readAllLines(file);
            for (int i = 0; i < lines.size(); i++) {
                if (stock.matcher(lines.get(i)).find()) {
                    found.add(file.getFileName() + ":" + (i + 1));
                }
            }
            String text = String.join("\n", lines);
            if (text.contains("new TextInputDialog")) {
                assertTrue(
                        text.contains("getButtonTypes()") && text.contains("tr(\"button.cancel\")"), file.toString());
            }
        }
        assertTrue(found.isEmpty(), "stock buttons at " + found);
    }

    /** INTL-07: no control is given an English literal; its text comes from the catalog. */
    @Test
    void noControlIsGivenALiteral() throws IOException {
        Pattern literal = Pattern.compile(
                "(new (Label|Button|MenuItem|CheckBox|ToggleButton|Tooltip|Tab|Hyperlink|Menu)|\\.set(Text|PromptText|Title|HeaderText))\\(\"([^\"]*)\"");
        Set<String> names = Set.of("Arana", "Aa", "Pauta "); // the brand, the match-case glyph, the guidelines' name
        Set<String> tourInput = Set.of("a", "http", "time", "INFO"); // what the smoke tour types into find fields
        List<String> found = new ArrayList<>();
        for (Path file : sources()) {
            List<String> lines = Files.readAllLines(file);
            for (int i = 0; i < lines.size(); i++) {
                Matcher m = literal.matcher(lines.get(i));
                while (m.find()) {
                    String s = m.group(4);
                    if (s.chars().anyMatch(Character::isLetter) && !names.contains(s) && !tourInput.contains(s)) {
                        found.add(file.getFileName() + ":" + (i + 1) + " \"" + s + "\"");
                    }
                }
            }
        }
        assertTrue(found.isEmpty(), "literals at " + found);
    }

    private static List<Path> sources() throws IOException {
        try (Stream<Path> files = Files.walk(Path.of("src/main/java/app/arana"))) {
            return files.filter(p -> p.toString().endsWith(".java")).toList();
        }
    }

    private static Set<String> indices(Pattern index, String value) {
        Set<String> out = new TreeSet<>();
        Matcher m = index.matcher(value);
        while (m.find()) {
            out.add(m.group(1));
        }
        return out;
    }

    /** The limbs of each {@code {n,choice,…}} in {@code value}; what lies outside them goes into {@code outside}. */
    private static List<String> limbs(String value, StringBuilder outside) {
        List<String> out = new ArrayList<>();
        Matcher m = Pattern.compile("\\{\\d+,choice,").matcher(value);
        int from = 0;
        while (m.find(from)) {
            outside.append(value, from, m.start());
            int depth = 1;
            int i = m.end();
            int limbStart = i;
            for (; i < value.length() && depth > 0; i++) {
                char c = value.charAt(i);
                if (c == '{') {
                    depth++;
                } else if (c == '}') {
                    depth--;
                } else if (c == '|' && depth == 1) {
                    out.add(limbText(value.substring(limbStart, i)));
                    limbStart = i + 1;
                }
            }
            out.add(limbText(value.substring(limbStart, i - 1)));
            from = i;
        }
        outside.append(value.substring(from));
        return out;
    }

    /** A limb without its limit: {@code 1<{0} files} is {@code {0} files}. */
    private static String limbText(String limb) {
        Matcher m = Pattern.compile("^[0-9.]+[#<≤]").matcher(limb);
        return m.find() ? limb.substring(m.end()) : limb;
    }

    private static String stripQuotedBraces(String s) {
        return s.replace("'{{'", "").replace("'}}'", "").replace("'{'", "").replace("'}'", "");
    }
}
