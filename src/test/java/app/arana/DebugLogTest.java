package app.arana;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Logger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** DIAG-02, DIAG-04: logging and uncaught exceptions reach memory and the session file; the last one is kept. */
class DebugLogTest {

    @AfterEach
    void detach() {
        DebugLog.detachFile();
        DebugLog.onUncaught(null);
    }

    @Test
    void recordsReachTheSessionFileAndThePreviousOneIsKept(@TempDir Path dir) throws Exception {
        DebugLog.install();
        DebugLog.attachFile(dir);
        Logger.getLogger("app.arana.Test").warning("first session line");
        DebugLog.flushFile();
        assertTrue(Files.readString(dir.resolve(DebugLog.FILE)).contains("first session line"));
        assertTrue(DebugLog.text().contains("first session line"));

        DebugLog.attachFile(dir); // the next launch
        assertTrue(Files.readString(dir.resolve(DebugLog.PREVIOUS_FILE)).contains("first session line"));
    }

    @Test
    void anUncaughtExceptionIsLoggedAndHeard(@TempDir Path dir) {
        DebugLog.install();
        var heard = new AtomicReference<Throwable>();
        DebugLog.onUncaught(heard::set);
        var boom = new IllegalStateException("boom");
        DebugLog.uncaught(Thread.currentThread(), boom);
        assertTrue(DebugLog.text().contains("UNCAUGHT") && DebugLog.text().contains("boom"));
        assertTrue(heard.get() == boom);
    }
}
