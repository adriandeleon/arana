package app.arana.doc;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import app.arana.ui.Highlight;
import org.fxmisc.richtext.model.StyleSpan;
import org.fxmisc.richtext.model.StyleSpans;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HighlightTest {

    private static List<String> styled(String text, StyleSpans<Collection<String>> spans) {
        List<String> out = new ArrayList<>();
        int at = 0;
        for (StyleSpan<Collection<String>> s : spans) {
            if (!s.getStyle().isEmpty()) {
                out.add(s.getStyle().iterator().next() + ":" + text.substring(at, at + s.getLength()));
            }
            at += s.getLength();
        }
        assertEquals(text.length(), at, "spans cover the text exactly");
        return out;
    }

    @Test
    void jsonKeysStringsNumbersAndLiterals() {
        String t =
                "{\n  \"id\": 42,\n  \"name\": \"Ada \\\"L\\\"\",\n  \"ok\": true,\n  \"x\": null,\n  \"n\": -1.5e3\n}";
        assertEquals(
                List.of(
                        "hl-punct:{",
                        "hl-key:\"id\"",
                        "hl-punct::",
                        "hl-number:42",
                        "hl-punct:,",
                        "hl-key:\"name\"",
                        "hl-punct::",
                        "hl-string:\"Ada \\\"L\\\"\"",
                        "hl-punct:,",
                        "hl-key:\"ok\"",
                        "hl-punct::",
                        "hl-boolean:true",
                        "hl-punct:,",
                        "hl-key:\"x\"",
                        "hl-punct::",
                        "hl-null:null",
                        "hl-punct:,",
                        "hl-key:\"n\"",
                        "hl-punct::",
                        "hl-number:-1.5e3",
                        "hl-punct:}"),
                styled(t, Highlight.spans(Highlight.Kind.JSON, t)));
    }

    @Test
    void emptyAndUnterminatedTextStillCoverItsLength() {
        styled("", Highlight.spans(Highlight.Kind.JSON, ""));
        styled("{\"a", Highlight.spans(Highlight.Kind.JSON, "{\"a"));
        styled("<a href='x'>t</a><!-- c", Highlight.spans(Highlight.Kind.XML, "<a href='x'>t</a><!-- c"));
    }

    @Test
    void kindFromContentTypeThenShape() {
        assertEquals(Highlight.Kind.JSON, Highlight.kindOf("application/problem+json", "x"));
        assertEquals(Highlight.Kind.XML, Highlight.kindOf("text/html; charset=utf-8", "x"));
        assertEquals(Highlight.Kind.JSON, Highlight.kindOf("text/plain", "  [1,2]"));
        assertEquals(Highlight.Kind.PLAIN, Highlight.kindOf("text/plain", "hello"));
    }
}
