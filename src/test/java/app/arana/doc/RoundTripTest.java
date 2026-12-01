package app.arana.doc;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import com.editora.http.HttpFile;
import com.editora.http.HttpLayout;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Arana's form must never change what Editora's engine makes of a file. */
class RoundTripTest {

    static Stream<Path> samples() throws IOException, URISyntaxException {
        Path dir = Path.of(RoundTripTest.class.getResource("/samples").toURI());
        return Files.list(dir)
                .filter(p -> p.toString().endsWith(".http") || p.toString().endsWith(".rest"))
                .sorted();
    }

    @ParameterizedTest
    @MethodSource("samples")
    void rewritingEveryRequestThroughTheFormKeepsWhatTheEngineSends(Path sample, @TempDir Path tmp) throws IOException {
        Path file = tmp.resolve(sample.getFileName());
        Files.copy(sample, file);
        HttpDocument doc = HttpDocument.load(file);
        List<HttpFile.Parsed> before = doc.requests().stream()
                .map(l -> HttpFile.parseRequest(l.request()))
                .toList();
        assertFalse(before.isEmpty(), "sample has requests");

        for (int i = 0; i < doc.requests().size(); i++) {
            HttpLayout.Layout l = doc.requests().get(i);
            RequestForm form = RequestForm.read(doc, l);
            form.writeTo(doc, l);
            form.params(); // the params view must not throw on any URL shape
        }

        List<HttpFile.Parsed> after = doc.requests().stream()
                .map(l -> HttpFile.parseRequest(l.request()))
                .toList();
        assertEquals(before.size(), after.size(), "request count");
        for (int i = 0; i < before.size(); i++) {
            HttpFile.Parsed a = before.get(i);
            HttpFile.Parsed b = after.get(i);
            String where = sample.getFileName() + " request " + i + " (" + a.name() + ")";
            assertEquals(a.method(), b.method(), where);
            assertEquals(a.url(), b.url(), where);
            assertEquals(headers(a), headers(b), where);
            assertEquals(a.body(), b.body(), where);
            assertEquals(String.valueOf(a.bodyRef()), String.valueOf(b.bodyRef()), where);
            assertEquals(a.redirects(), b.redirects(), where);
            assertEquals(a.handlers().size(), b.handlers().size(), where);
            assertEquals(a.preScripts().size(), b.preScripts().size(), where);
            assertEquals(a.directives(), b.directives(), where);
            assertEquals(a.name(), b.name(), where);
            assertEquals(a.httpVersion(), b.httpVersion(), where);
        }
    }

    private static List<String> headers(HttpFile.Parsed p) {
        List<String> out = new ArrayList<>();
        p.headers().forEach(h -> out.add(h[0] + ": " + h[1]));
        return out;
    }

    @Test
    void anUntouchedRequestLeavesTheFileByteForByte(@TempDir Path tmp) throws IOException {
        Path file = tmp.resolve("a.http");
        String text = "### A\r\n# keep me\r\nGET https://example.com\r\nAccept: */*\r\n\r\n";
        Files.writeString(file, text);
        HttpDocument doc = HttpDocument.load(file);
        HttpLayout.Layout l = doc.requests().getFirst();
        RequestForm.read(doc, l).writeTo(doc, l);
        assertFalse(doc.isDirty());
        doc.save();
        assertEquals(text, Files.readString(file));
    }

    @Test
    void switchedOffHeadersAreCommentsEditoraSkips(@TempDir Path tmp) throws IOException {
        Path file = tmp.resolve("b.http");
        Files.writeString(file, "GET https://example.com\nAccept: */*\n");
        HttpDocument doc = HttpDocument.load(file);
        HttpLayout.Layout l = doc.requests().getFirst();
        RequestForm form = RequestForm.read(doc, l);
        form.headers.getFirst().enabled = false;
        form.headers.add(new RequestForm.Header(true, "X-Trace", "1"));
        form.writeTo(doc, l);
        assertTrue(doc.text().contains("# Accept: */*"));
        HttpFile.Parsed p = HttpFile.parseRequest(doc.requests().getFirst().request());
        assertEquals(1, p.headers().size());
        assertEquals("X-Trace", p.headers().getFirst()[0]);
        // and it reads back as a switched-off header
        RequestForm again = RequestForm.read(doc, doc.requests().getFirst());
        assertFalse(again.headers.getFirst().enabled);
    }

    @Test
    void directivesAndNamesAreWrittenAsEditoraReadsThem(@TempDir Path tmp) throws IOException {
        Path file = tmp.resolve("c.http");
        Files.writeString(file, "@host = x\n\nGET https://{{host}}/a\n");
        HttpDocument doc = HttpDocument.load(file);
        Sections.setDirective(doc, doc.requests().getFirst(), "no-redirect", "");
        Sections.setDirective(doc, doc.requests().getFirst(), "timeout", "5 s");
        Sections.rename(doc, doc.requests().getFirst(), "Get A");
        HttpFile.Request r = doc.requests().getFirst().request();
        assertEquals("Get A", r.name());
        assertTrue(r.directives().noRedirect());
        assertEquals(5000, r.directives().timeoutMillis());
        assertEquals(1, r.variables().size(), "the file-level variable is still in effect");
        Sections.setDirective(doc, doc.requests().getFirst(), "no-redirect", null);
        assertFalse(doc.requests().getFirst().request().directives().noRedirect());
    }

    @Test
    void addDuplicateMoveAndDelete(@TempDir Path tmp) throws IOException {
        Path file = tmp.resolve("d.http");
        Files.writeString(file, "### One\n# @name one\nGET https://a\n\n### Two\nPOST https://b\n\n{}\n");
        HttpDocument doc = HttpDocument.load(file);
        int copy = doc.duplicateRequest(0, "One (copy)");
        assertEquals(3, doc.requests().size());
        assertEquals("One (copy)", doc.requests().get(copy).name());
        int added = doc.appendRequest(HttpDocument.newRequestLines("Three", "GET", "https://c"));
        assertEquals(3, added);
        int moved = doc.moveRequest(3, -1);
        assertEquals(2, moved);
        assertEquals("Three", doc.requests().get(2).name());
        assertEquals("Two", doc.requests().get(3).name());
        doc.deleteRequest(1);
        assertEquals(
                List.of("one", "Three", "Two"),
                doc.requests().stream().map(HttpLayout.Layout::name).toList());
        assertEquals(
                "{}", HttpFile.parseRequest(doc.requests().get(2).request()).body());
    }
}
