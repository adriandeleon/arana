package app.arana;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** PERF-19: the phase marks, as the Debug Log and the measuring script read them. */
class StartupMarksTest {

    @Test
    void marksReadAsALineAndAsAFile() {
        var marks = List.of(new StartupMarks.Mark("main", 120), new StartupMarks.Mark("first-paint", 610));
        assertEquals("main 120 ms · first-paint 610 ms", StartupMarks.line(marks));
        assertEquals("main 120\nfirst-paint 610\n", StartupMarks.file(marks));
        StartupMarks.mark("test");
        assertTrue(StartupMarks.marks().stream().anyMatch(m -> m.phase().equals("test") && m.millis() >= 0));
    }
}
