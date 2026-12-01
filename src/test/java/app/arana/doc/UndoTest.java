package app.arana.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class UndoTest {

    @Test
    void aRemovalCanBeTakenBackWhileNothingChangedSince() {
        HttpDocument doc = HttpDocument.create(Path.of("/tmp/x.http"), "GET https://a\nAccept: */*\nX-A: 1\n");
        String before = doc.text();
        RequestForm form = RequestForm.read(doc, doc.requests().getFirst());
        form.headers.removeFirst();
        form.writeTo(doc, doc.requests().getFirst());
        doc.recordUndo("Remove header Accept", before);
        assertEquals(Optional.of("Remove header Accept"), doc.undoLabel());
        assertEquals(Optional.of("Remove header Accept"), doc.undo());
        assertEquals(before, doc.text());
        assertTrue(doc.undoLabel().isEmpty());
    }

    @Test
    void anEditAfterTheRemovalLeavesNothingToUndo() {
        HttpDocument doc = HttpDocument.create(Path.of("/tmp/y.http"), "GET https://a\nAccept: */*\n");
        String before = doc.text();
        doc.replaceLines(1, 2, java.util.List.of());
        doc.recordUndo("Remove header Accept", before);
        doc.replaceLines(0, 1, java.util.List.of("GET https://b"));
        assertTrue(doc.undoLabel().isEmpty(), "undo would throw the later edit away");
        assertTrue(doc.undo().isEmpty());
        assertEquals("GET https://b\n", doc.text());
    }

    @Test
    void theUndoStackKeepsTheNewestSteps() {
        HttpDocument doc = HttpDocument.create(Path.of("/tmp/z.http"), "GET https://a\n");
        for (int i = 0; i < HttpDocument.MAX_UNDO + 5; i++) {
            String before = doc.text();
            doc.replaceLines(0, 1, java.util.List.of("GET https://a/" + i));
            doc.recordUndo("step " + i, before);
        }
        int undone = 0;
        while (doc.undo().isPresent()) {
            undone++;
        }
        assertEquals(HttpDocument.MAX_UNDO, undone);
        assertEquals("GET https://a/4\n", doc.text(), "the oldest steps were dropped");
    }
}
