package app.arana.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import javafx.application.Platform;
import javafx.stage.Stage;
import javafx.stage.Window;

import app.arana.run.AppState;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * QUAL-11: every registered command runs in a real headless window, with a folder open and a request shown, and none
 * throws. A command that asks (a confirmation, a name, a file) is answered with Cancel, so the sweep runs each one's
 * way in and back out; Quit is left out, since it closes the window the sweep runs in.
 */
@Tag("fx")
class CommandSweepFxTest {

    /** What the sweep doesn't run: Quit ends the window, as {@code WorkflowFxTest} checks on its own. */
    private static final Set<String> LEFT_OUT = Set.of("app.quit");

    private static Stage stage;
    private static MainWindow window;

    @BeforeAll
    static void open() throws Exception {
        FxTestSupport.boot();
        Path dir = Files.createTempDirectory("arana-sweep");
        Files.writeString(
                dir.resolve("a.http"),
                "### One\nGET http://127.0.0.1:9/one\nAccept: application/json\n\n### Two\nPOST http://127.0.0.1:9/two\n\n{\"a\": 1}\n");
        Choosers.answer = title -> null; // every file and folder chooser: cancelled
        FxTestSupport.run(() -> {
            var state = new AppState();
            state.shareHistoryWithEditora = false;
            stage = new Stage();
            window = new MainWindow(stage, state);
            window.setOnExit(stage::close);
            window.show();
            window.openFolder(dir);
        });
        FxTestSupport.waitFor(() -> window.workspaceHas(dir.resolve("a.http")), "the folder");
        FxTestSupport.run(() -> window.openRequest(dir.resolve("a.http"), 0));
    }

    @AfterAll
    static void close() throws Exception {
        Choosers.answer = null;
        FxTestSupport.run(() -> {
            for (Window w : List.copyOf(Window.getWindows())) {
                if (w instanceof Stage s) {
                    s.close();
                }
            }
        });
    }

    @Test
    void everyCommandRunsAndNoneThrows() throws Exception {
        List<String> ids = FxTestSupport.call(() -> window.commands().all().stream()
                .map(Commands.Command::id)
                .filter(id -> !LEFT_OUT.contains(id))
                .toList());
        List<String> failed = new ArrayList<>();
        int ran = 0;
        for (String id : ids) {
            var done = new CountDownLatch(1);
            Platform.runLater(() -> {
                try {
                    var c = window.commands().byId(id).orElseThrow();
                    if (c.isEnabled()) {
                        c.action().run();
                    }
                } catch (RuntimeException e) {
                    failed.add(id + ": " + e);
                } finally {
                    done.countDown();
                }
            });
            long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
            while (!done.await(25, TimeUnit.MILLISECONDS)) {
                assertTrue(System.nanoTime() < until, id + " never came back");
                if (FxTestSupport.call(FxTestSupport::dialogPane) != null) {
                    FxTestSupport.cancel(); // a question, a name or a choice: answered with Cancel
                }
            }
            ran++;
            FxTestSupport.run(() -> {
                window.paletteHideForTest();
                for (Window w : List.copyOf(Window.getWindows())) {
                    if (w != stage && w instanceof Stage s) {
                        s.close(); // Settings, About, the logs: closed before the next command
                    }
                }
            });
        }
        assertTrue(failed.isEmpty(), "commands that threw: " + failed);
        assertTrue(ran > 100, "the sweep ran " + ran + " commands");
    }
}
