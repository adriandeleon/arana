package app.arana.ui;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** CONF-12: every confirmation's words come from plain code, and a test answers one without a screen. */
class QuestionsTest {

    @Test
    void everyQuestionHasItsWordsWithoutADialog() {
        List<Questions.Question> all = List.of(
                Questions.replaceOnDisk("a.http"),
                Questions.reload(List.of("a.http", "b.http")),
                Questions.clearHistory("a.http"),
                Questions.deleteRequest("List users", "a.http"),
                Questions.quitAnyway("a.http", "disk full"),
                Questions.stopTrusting("/work"));
        for (var q : all) {
            assertFalse(q.title().isBlank() || q.text().isBlank() || q.action().isBlank(), q.toString());
        }
        assertTrue(Questions.reload(List.of("a.http", "b.http")).text().contains("a.http, b.http"));
        assertTrue(Questions.deleteRequest("List users", "a.http").text().contains("List users"));
    }

    @Test
    void theHookAnswersWithoutShowingAnything() {
        var asked = new ArrayList<Questions.Question>();
        Dialogs.answer = q -> {
            asked.add(q);
            return q.action().equals(Questions.deleteRequest("x", "y").action());
        };
        try {
            assertTrue(Dialogs.confirm(null, Questions.deleteRequest("List users", "a.http")));
            assertFalse(Dialogs.confirm(null, Questions.stopTrusting("/work")));
            assertEquals(2, asked.size());
            assertEquals(Questions.stopTrusting("/work"), asked.getLast());
        } finally {
            Dialogs.answer = null;
        }
    }
}
