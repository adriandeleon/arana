package app.arana.ui;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import org.fxmisc.richtext.model.StyleSpans;
import org.fxmisc.richtext.model.StyleSpansBuilder;

/**
 * Syntax colours for response bodies: JSON (keys, strings, numbers, true/false/null, punctuation) and a light
 * touch for XML/HTML (tags, attributes, strings, comments). A single pass over the text, no regex backtracking,
 * so a 2 MB body colours in a few milliseconds. Styles are {@code .hl-*} classes in arana.css.
 */
public final class Highlight {

    private Highlight() {}

    public enum Kind {
        JSON,
        XML,
        PLAIN
    }

    /** What to colour {@code text} as, from its content type, else from how it starts. */
    public static Kind kindOf(String contentType, String text) {
        String ct = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT);
        if (ct.contains("json")) {
            return Kind.JSON;
        }
        if (ct.contains("xml") || ct.contains("html")) {
            return Kind.XML;
        }
        String t = text.stripLeading();
        if (t.startsWith("{") || t.startsWith("[")) {
            return Kind.JSON;
        }
        if (t.startsWith("<")) {
            return Kind.XML;
        }
        return Kind.PLAIN;
    }

    public static StyleSpans<Collection<String>> spans(Kind kind, String text) {
        return switch (kind) {
            case JSON -> json(text);
            case XML -> xml(text);
            case PLAIN -> plain(text);
        };
    }

    static StyleSpans<Collection<String>> plain(String text) {
        var b = new StyleSpansBuilder<Collection<String>>();
        b.add(Collections.emptyList(), text.length());
        return b.create();
    }

    static StyleSpans<Collection<String>> json(String s) {
        var b = new Spans(s.length());
        int n = s.length();
        int i = 0;
        while (i < n) {
            char c = s.charAt(i);
            if (c == '"') {
                int end = stringEnd(s, i);
                // A string followed (after blanks) by ':' is a key.
                int j = end;
                while (j < n
                        && (s.charAt(j) == ' ' || s.charAt(j) == '\t' || s.charAt(j) == '\r' || s.charAt(j) == '\n')) {
                    j++;
                }
                b.add(i, end, j < n && s.charAt(j) == ':' ? "hl-key" : "hl-string");
                i = end;
            } else if (c == '-' || (c >= '0' && c <= '9')) {
                int end = i + 1;
                while (end < n && "0123456789.eE+-".indexOf(s.charAt(end)) >= 0) {
                    end++;
                }
                b.add(i, end, "hl-number");
                i = end;
            } else if (Character.isLetter(c)) {
                int end = i + 1;
                while (end < n && Character.isLetter(s.charAt(end))) {
                    end++;
                }
                String word = s.substring(i, end);
                b.add(
                        i,
                        end,
                        word.equals("true") || word.equals("false")
                                ? "hl-boolean"
                                : word.equals("null") ? "hl-null" : "hl-error");
                i = end;
            } else if ("{}[]:,".indexOf(c) >= 0) {
                b.add(i, i + 1, "hl-punct");
                i++;
            } else {
                i++;
            }
        }
        return b.create();
    }

    static StyleSpans<Collection<String>> xml(String s) {
        var b = new Spans(s.length());
        int n = s.length();
        int i = 0;
        while (i < n) {
            if (s.startsWith("<!--", i)) {
                int end = s.indexOf("-->", i + 4);
                end = end < 0 ? n : end + 3;
                b.add(i, end, "hl-comment");
                i = end;
            } else if (s.charAt(i) == '<') {
                int end = s.indexOf('>', i);
                end = end < 0 ? n : end + 1;
                int nameEnd = i + 1;
                while (nameEnd < end
                        && !Character.isWhitespace(s.charAt(nameEnd))
                        && s.charAt(nameEnd) != '>'
                        && !(s.charAt(nameEnd) == '/' && nameEnd > i + 1)) {
                    nameEnd++;
                }
                b.add(i, nameEnd, "hl-tag");
                int k = nameEnd;
                while (k < end) {
                    char c = s.charAt(k);
                    if (c == '"' || c == '\'') {
                        int close = s.indexOf(c, k + 1);
                        close = close < 0 || close >= end ? end - 1 : close + 1;
                        b.add(k, close, "hl-string");
                        k = close;
                    } else if (Character.isLetter(c)) {
                        int w = k;
                        while (w < end
                                && (Character.isLetterOrDigit(s.charAt(w)) || ":-_.".indexOf(s.charAt(w)) >= 0)) {
                            w++;
                        }
                        b.add(k, w, "hl-attr");
                        k = w;
                    } else {
                        k++;
                    }
                }
                if (end > i && s.charAt(end - 1) == '>') {
                    b.add(end - 1, end, "hl-tag");
                }
                i = end;
            } else {
                i++;
            }
        }
        return b.create();
    }

    private static int stringEnd(String s, int open) {
        int i = open + 1;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c == '\\') {
                i += 2;
            } else if (c == '"' || c == '\n') {
                return i + 1;
            } else {
                i++;
            }
        }
        return s.length();
    }

    /** Adds styled ranges in order, filling the gaps with no style. */
    private static final class Spans {
        private final StyleSpansBuilder<Collection<String>> b = new StyleSpansBuilder<>();
        private final int length;
        private int at;

        Spans(int length) {
            this.length = length;
        }

        void add(int from, int to, String style) {
            if (to <= at || from >= to) {
                return;
            }
            from = Math.max(from, at);
            if (from > at) {
                b.add(Collections.emptyList(), from - at);
            }
            b.add(List.of(style), to - from);
            at = to;
        }

        StyleSpans<Collection<String>> create() {
            if (at < length || at == 0) {
                b.add(Collections.emptyList(), Math.max(0, length - at));
            }
            return b.create();
        }
    }
}
