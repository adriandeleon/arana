package app.arana.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import javafx.scene.Scene;

import app.arana.doc.HttpDocument;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Body tab of a GRAPHQL request: the query over the variables, written back into the file as one body. */
@Tag("fx")
class GraphQlBodyFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.boot();
    }

    private static RequestPane paneOn(HttpDocument doc) throws Exception {
        return FxTestSupport.call(() -> {
            var pane = new RequestPane();
            new Scene(pane, 800, 600);
            pane.show(doc, 0);
            pane.select(RequestPane.Section.BODY);
            return pane;
        });
    }

    @Test
    void aGraphqlRequestShowsItsQueryOverItsVariables(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("g.http");
        Files.writeString(file, "### Q\nGRAPHQL http://h/graphql\n\nquery { a }\n\n{\"x\": 1}\n");
        HttpDocument doc = FxTestSupport.call(() -> HttpDocument.load(file));
        RequestPane pane = paneOn(doc);

        assertTrue(FxTestSupport.call(pane::showsGraphQlBodyForTest));
        assertEquals(List.of("query { a }", "{\"x\": 1}"), FxTestSupport.call(pane::graphQlTextsForTest));

        FxTestSupport.run(() -> {
            pane.setGraphQlForTest("query { b }", "{\"y\": 2}");
            pane.flushEdits();
        });
        assertEquals(
                "### Q\nGRAPHQL http://h/graphql\n\nquery { b }\n\n{\"y\": 2}\n", FxTestSupport.call(() -> doc.text()));

        // To POST and back: the body is shown plain, then split again, and nothing in it is lost.
        FxTestSupport.run(() -> pane.setMethod("POST"));
        assertFalse(FxTestSupport.call(pane::showsGraphQlBodyForTest));
        FxTestSupport.run(() -> pane.setMethod("GRAPHQL"));
        assertTrue(FxTestSupport.call(pane::showsGraphQlBodyForTest));
        assertEquals(List.of("query { b }", "{\"y\": 2}"), FxTestSupport.call(pane::graphQlTextsForTest));
    }

    @Test
    void formatJsonLaysOutTheVariables(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("g.http");
        Files.writeString(file, "GRAPHQL http://h/graphql\n\nquery { a }\n\n{\"x\": 1}\n");
        HttpDocument doc = FxTestSupport.call(() -> HttpDocument.load(file));
        RequestPane pane = paneOn(doc);
        FxTestSupport.run(pane::formatJson);
        FxTestSupport.waitFor(() -> !pane.graphQlTextsForTest().get(1).equals("{\"x\": 1}"), "the variables laid out");
        assertEquals(
                "query { a }", FxTestSupport.call(pane::graphQlTextsForTest).getFirst(), "the query untouched");
    }
}
