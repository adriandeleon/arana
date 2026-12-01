package app.arana.doc;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.editora.http.HttpLayout;
import org.jspecify.annotations.Nullable;

/**
 * Edits to the lines above a request (its prelude) and its title, written the way Editora reads them:
 * {@code # @directive} comments directly above the request line, {@code ### Title} separators and
 * {@code # @name} lines.
 */
public final class Sections {

    /** A directive comment: {@code # @no-redirect}, {@code // @timeout 5 s}, {@code # @name login}. */
    private static final Pattern DIRECTIVE = Pattern.compile("^\\s*(?:#|//)\\s*@([\\w-]+)\\b\\s*(.*)$");

    public static final List<String> FLAGS = List.of("no-redirect", "no-cookie-jar", "no-log", "no-auto-encoding");

    private Sections() {}

    static boolean isNameLine(String line) {
        Matcher m = DIRECTIVE.matcher(line);
        return m.matches() && m.group(1).equalsIgnoreCase("name");
    }

    /** A comment or directive line that travels with the request below it. */
    static boolean belongsToRequest(String line) {
        String t = line.strip();
        return (t.startsWith("#") && !t.startsWith("###")) || t.startsWith("//");
    }

    /** The title shown for a request: its {@code @name}, else its {@code ###} title, else method and URL. */
    public static String title(HttpLayout.Layout l) {
        String name = l.name();
        if (name != null && !name.isBlank()) {
            return name;
        }
        String url = l.request().url();
        return url == null || url.isBlank() ? "Untitled request" : url;
    }

    /** The value of directive {@code name} above request {@code l} ("" for a bare flag), if present. */
    public static Optional<String> directive(HttpDocument doc, HttpLayout.Layout l, String name) {
        List<String> lines = doc.lines();
        for (int i = l.preludeStart(); i < l.requestLine(); i++) {
            Matcher m = DIRECTIVE.matcher(lines.get(i));
            if (m.matches() && m.group(1).equalsIgnoreCase(name)) {
                return Optional.of(m.group(2).strip());
            }
        }
        return Optional.empty();
    }

    /**
     * Sets directive {@code name} above request {@code l}: {@code value == null} removes it, {@code ""} writes a
     * bare flag, anything else {@code # @name value}. An existing line keeps its comment style.
     */
    public static void setDirective(HttpDocument doc, HttpLayout.Layout l, String name, @Nullable String value) {
        List<String> lines = doc.lines();
        for (int i = l.preludeStart(); i < l.requestLine(); i++) {
            Matcher m = DIRECTIVE.matcher(lines.get(i));
            if (m.matches() && m.group(1).equalsIgnoreCase(name)) {
                if (value == null) {
                    doc.replaceLines(i, i + 1, List.of());
                } else {
                    String prefix = lines.get(i).strip().startsWith("//") ? "// @" : "# @";
                    doc.replaceLines(i, i + 1, List.of(directiveLine(prefix, m.group(1), value)));
                }
                return;
            }
        }
        if (value != null) {
            doc.replaceLines(l.requestLine(), l.requestLine(), List.of(directiveLine("# @", name, value)));
        }
    }

    private static String directiveLine(String prefix, String name, String value) {
        return value.isBlank() ? prefix + name : prefix + name + " " + value.strip();
    }

    /**
     * Renames request {@code l}: its {@code @name} when it has one (that is what other requests refer to), else
     * its {@code ###} title, adding a separator when the request has none.
     */
    public static void rename(HttpDocument doc, HttpLayout.Layout l, String newName) {
        String name = newName.strip();
        List<String> lines = doc.lines();
        for (int i = l.preludeStart(); i < l.requestLine(); i++) {
            if (isNameLine(lines.get(i))) {
                String prefix = lines.get(i).strip().startsWith("//") ? "// @name " : "# @name ";
                doc.replaceLines(i, i + 1, List.of(prefix + name));
                return;
            }
        }
        if (l.separator() >= 0) {
            doc.replaceLines(l.separator(), l.separator() + 1, List.of("### " + name));
        } else {
            doc.replaceLines(l.preludeStart(), l.preludeStart(), List.of("### " + name));
        }
    }

    /** The lines above the request line, as written. */
    public static String prelude(HttpDocument doc, HttpLayout.Layout l) {
        return String.join("\n", doc.lines().subList(l.preludeStart(), l.requestLine()));
    }

    public static void setPrelude(HttpDocument doc, HttpLayout.Layout l, String text) {
        doc.replaceLines(l.preludeStart(), l.requestLine(), splitLines(text));
    }

    /** Handlers, {@code >>} redirects and {@code <>} references after the body, as written. */
    public static String trailer(HttpDocument doc, HttpLayout.Layout l) {
        if (l.trailerStart() > l.endLine()) {
            return "";
        }
        return String.join("\n", doc.lines().subList(l.trailerStart(), l.endLine() + 1));
    }

    public static void setTrailer(HttpDocument doc, HttpLayout.Layout l, String text) {
        List<String> replacement = text.isBlank() ? List.of() : splitLines(text.stripTrailing());
        if (l.trailerStart() > l.endLine()) {
            if (replacement.isEmpty()) {
                return;
            }
            List<String> withGap = new ArrayList<>();
            withGap.add("");
            withGap.addAll(replacement);
            doc.replaceLines(l.endLine() + 1, l.endLine() + 1, withGap);
        } else {
            doc.replaceLines(l.trailerStart(), l.endLine() + 1, replacement);
        }
    }

    /** The whole section (separator through its last line), as written. */
    public static String source(HttpDocument doc, HttpLayout.Layout l) {
        int from = l.separator() >= 0 ? l.separator() : l.preludeStart();
        return String.join("\n", doc.lines().subList(from, l.sectionEnd()));
    }

    public static void setSource(HttpDocument doc, HttpLayout.Layout l, String text) {
        int from = l.separator() >= 0 ? l.separator() : l.preludeStart();
        doc.replaceLines(from, l.sectionEnd(), splitLines(text));
    }

    static List<String> splitLines(String text) {
        if (text.isEmpty()) {
            return List.of();
        }
        return List.of(text.replace("\r\n", "\n").split("\n", -1));
    }

    /** {@code 5 s}, {@code 300 ms}… → the directive text Editora reads; blank clears it. */
    public static String normalizeDuration(String typed) {
        String t = typed.strip().toLowerCase(Locale.ROOT);
        return t.matches("\\d+") ? t : t.replaceAll("\\s+", " ");
    }
}
