package app.arana.doc;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A GRAPHQL request in the form: its body read as the query and the variables, and written back as the file has it. */
class GraphQlFormTest {

    private static RequestForm form(String text, Path dir) throws IOException {
        Path file = dir.resolve("g.http");
        Files.writeString(file, text);
        HttpDocument doc = HttpDocument.load(file);
        return RequestForm.read(doc, doc.requests().getFirst());
    }

    @Test
    void theBodyIsReadAsTheQueryThenTheVariables(@TempDir Path dir) throws IOException {
        RequestForm f = form("GRAPHQL http://h/graphql\n\nquery { a }\n\n{\n  \"x\": 1\n}\n", dir);
        assertTrue(f.isGraphQl());
        assertEquals(new RequestForm.GraphQlBody("query { a }", "{\n  \"x\": 1\n}"), f.graphQl());
        assertFalse(form("POST http://h\n\n{}\n", dir).isGraphQl());
        assertTrue(form("graphql http://h\n\nquery { a }\n", dir).isGraphQl(), "in any case");
    }

    @Test
    void noVariablesOrBrokenOnesLeaveTheWholeBodyAsTheQuery(@TempDir Path dir) throws IOException {
        assertEquals(
                new RequestForm.GraphQlBody("{\n  users { id }\n}", ""),
                form("GRAPHQL http://h\n\n{\n  users { id }\n}\n", dir).graphQl());
        assertEquals(
                new RequestForm.GraphQlBody("query { a }\n\n{\"x\": }", ""),
                form("GRAPHQL http://h\n\nquery { a }\n\n{\"x\": }\n", dir).graphQl(),
                "shown where the engine sends it");
    }

    @Test
    void theQueryAndTheVariablesAreWrittenWithABlankLineBetween() {
        var f = new RequestForm();
        f.method = "GRAPHQL";
        f.url = "http://h/graphql";
        f.setGraphQl("query { a }\n\n", "\n{\"x\": 1}\n");
        assertEquals("query { a }\n\n{\"x\": 1}", f.body);
        assertEquals(java.util.List.of("GRAPHQL http://h/graphql", "", "query { a }", "", "{\"x\": 1}"), f.render());
        f.setGraphQl("query { a }", "  ");
        assertEquals("query { a }", f.body, "no variables, no blank line");
        assertEquals(new RequestForm.GraphQlBody("query { a }", ""), f.graphQl());
    }

    @Test
    void theEngineSendsWhatTheFormWrote() {
        var f = new RequestForm();
        f.method = "GRAPHQL";
        f.url = "http://h/graphql";
        f.setGraphQl("query Q($id: ID!) { user(id: $id) { name } }", "{\"id\": 7}");
        var parsed = f.parsed();
        assertEquals("GRAPHQL", parsed.method());
        assertEquals(null, parsed.error(), "sendable");
        assertEquals(
                f.graphQl(),
                new RequestForm.GraphQlBody("query Q($id: ID!) { user(id: $id) { name } }", "{\"id\": 7}"));
    }
}
