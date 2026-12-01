package app.arana.doc;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.editora.http.HttpFile;
import com.editora.http.HttpLayout;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * PERF-01, PERF-08: laying out only the sections an edit touched gives exactly the layout of the whole file, on
 * thousands of random edits of Editora's sample files, with variables declared above and in between.
 */
class RelayoutTest {

    /** Lines an edit puts in: separators, variables, requests, directives, scripts and blanks. */
    private static final List<String> POOL = List.of(
            "",
            "### Added",
            "###",
            "@host = https://example.test",
            "@token = {{$random.uuid}}",
            "# @name added",
            "# @no-log",
            "GET {{host}}/items",
            "POST https://example.test/x",
            "Content-Type: application/json",
            "{\"a\": 1}",
            "< {% request.variables.set('k', 'v'); %}",
            "> {% client.global.set('id', response.body.id); %}",
            "# a comment",
            "// another");

    @Test
    void aLocalLayoutMatchesTheWholeFileOnRandomEdits() throws IOException {
        var random = new Random(20261201);
        int local = 0;
        int edits = 0;
        for (Path sample : samples()) {
            List<String> lines = new ArrayList<>(Arrays.asList(Files.readString(sample, StandardCharsets.UTF_8)
                    .replace("\r\n", "\n")
                    .split("\n", -1)));
            List<HttpLayout.Layout> layouts = HttpLayout.of(String.join("\n", lines));
            for (int i = 0; i < 400; i++) {
                int from = random.nextInt(lines.size() + 1);
                int to = Math.min(lines.size(), from + random.nextInt(4));
                List<String> replacement = new ArrayList<>();
                for (int n = random.nextInt(4); n > 0; n--) {
                    replacement.add(
                            random.nextBoolean() && !lines.isEmpty()
                                    ? lines.get(random.nextInt(lines.size()))
                                    : POOL.get(random.nextInt(POOL.size())));
                }
                String oldShape = layouts.stream()
                        .map(l -> l.separator() + ".." + l.sectionEnd() + " vars"
                                + l.request().variables().size())
                        .toList()
                        .toString();
                Relayout.Plan plan = Relayout.plan(layouts, from, to, lines.size());
                List<String> oldRegion =
                        plan == null ? List.of() : List.copyOf(lines.subList(plan.start(), plan.end()));
                lines.subList(from, to).clear();
                lines.addAll(from, replacement);
                int delta = replacement.size() - (to - from);
                List<HttpLayout.Layout> whole = HttpLayout.of(String.join("\n", lines));
                List<HttpLayout.Layout> spliced =
                        plan == null ? null : Relayout.splice(layouts, plan, oldRegion, lines, delta);
                edits++;
                if (spliced != null) {
                    local++;
                    String[] want = describe(whole).split("\n");
                    String[] got = describe(spliced).split("\n");
                    for (int k = 0; k < Math.max(want.length, got.length); k++) {
                        String w = k < want.length ? want[k] : "(none)";
                        String g = k < got.length ? got[k] : "(none)";
                        assertEquals(
                                w,
                                g,
                                sample.getFileName() + " edit " + i + ": [" + from + ", " + to + ") → " + replacement
                                        + ", request " + k + " of " + want.length + "/" + got.length + "; before: "
                                        + oldShape + "; text: "
                                        + String.join("⏎", lines.subList(0, Math.min(12, lines.size()))));
                    }
                }
                layouts = whole;
            }
        }
        assertTrue(local > edits / 10, "edits are laid out locally: " + local + " of " + edits);
    }

    /** The edits the form makes, inside one request's lines, are all laid out locally, and right. */
    @Test
    void theFormsEditsAreAllLaidOutLocally() throws IOException {
        var random = new Random(7);
        List<String> pool = POOL.stream().filter(l -> !l.startsWith("###")).toList();
        int local = 0;
        int edits = 0;
        for (Path sample : samples()) {
            List<String> lines = new ArrayList<>(Arrays.asList(Files.readString(sample, StandardCharsets.UTF_8)
                    .replace("\r\n", "\n")
                    .split("\n", -1)));
            List<HttpLayout.Layout> layouts = HttpLayout.of(String.join("\n", lines));
            for (int i = 0; i < 200 && !layouts.isEmpty(); i++) {
                HttpLayout.Layout l = layouts.get(random.nextInt(layouts.size()));
                int first = l.requestLine() + 1;
                int from = first + random.nextInt(Math.max(1, l.sectionEnd() - first));
                int to = Math.min(l.sectionEnd(), from + random.nextInt(3));
                List<String> replacement = new ArrayList<>();
                for (int n = random.nextInt(3); n > 0; n--) {
                    replacement.add(pool.get(random.nextInt(pool.size())));
                }
                Relayout.Plan plan = Relayout.plan(layouts, from, to, lines.size());
                List<String> oldRegion =
                        plan == null ? List.of() : List.copyOf(lines.subList(plan.start(), plan.end()));
                lines.subList(from, to).clear();
                lines.addAll(from, replacement);
                int delta = replacement.size() - (to - from);
                List<HttpLayout.Layout> whole = HttpLayout.of(String.join("\n", lines));
                List<HttpLayout.Layout> spliced =
                        plan == null ? null : Relayout.splice(layouts, plan, oldRegion, lines, delta);
                edits++;
                if (spliced != null) {
                    local++;
                    assertEquals(describe(whole), describe(spliced), sample.getFileName() + " form edit " + i);
                }
                layouts = whole;
            }
        }
        assertEquals(edits, local, "every form edit is laid out locally");
    }

    @Test
    void theDocumentKeepsItsLayoutRightThroughEditsAndUndo() {
        var doc = HttpDocument.create(Path.of("/tmp/a.http"), """
                @host = https://a.test

                ### One
                GET {{host}}/one

                ### Two
                @local = 2
                POST {{host}}/two

                ### Three
                GET {{host}}/three
                """);
        doc.replaceLines(6, 7, List.of("@local = 3", "@more = 4"));
        assertEquals(describe(HttpLayout.of(doc.text())), describe(doc.requests()));
        String before = doc.text();
        doc.deleteRequest(1);
        doc.recordUndo("Delete Two", before);
        assertEquals(describe(HttpLayout.of(doc.text())), describe(doc.requests()));
        assertEquals(2, doc.requests().size());
        assertTrue(doc.undo().isPresent());
        assertEquals(before, doc.text());
        assertEquals(describe(HttpLayout.of(doc.text())), describe(doc.requests()));
        int copy = doc.duplicateRequest(0, "One copy");
        assertEquals(1, copy);
        assertEquals(describe(HttpLayout.of(doc.text())), describe(doc.requests()));
        int added = doc.appendRequest(HttpDocument.newRequestLines("New", "GET", "{{host}}/new"));
        assertEquals(describe(HttpLayout.of(doc.text())), describe(doc.requests()));
        assertNotNull(doc.request(added));
        doc.moveRequest(2, -1);
        assertEquals(describe(HttpLayout.of(doc.text())), describe(doc.requests()));
    }

    /** A layout list as text: every field, variables and scripts included (arrays compare by content here). */
    static String describe(List<HttpLayout.Layout> layouts) {
        return layouts.stream().map(RelayoutTest::describe).collect(Collectors.joining("\n"));
    }

    private static String describe(HttpLayout.Layout l) {
        HttpFile.Request r = l.request();
        return List.of(
                        l.separator(),
                        l.preludeStart(),
                        l.requestLine(),
                        l.urlEnd(),
                        l.headersEnd(),
                        l.bodyStart(),
                        l.bodyEnd(),
                        l.trailerStart(),
                        l.endLine(),
                        l.sectionEnd())
                + " " + r.startLine() + "-" + r.endLine() + " " + r.sectionStart() + "-" + r.sectionEnd() + " "
                + r.method() + " " + r.url() + " " + r.name() + " " + r.directives() + " "
                + r.block().hashCode() + " "
                + r.variables().stream().map(Arrays::toString).toList() + " " + r.warnings() + " " + r.preScripts();
    }

    private static List<Path> samples() throws IOException {
        try (Stream<Path> files = Files.list(Path.of("src/test/resources/samples"))) {
            return files.sorted().toList();
        }
    }
}
