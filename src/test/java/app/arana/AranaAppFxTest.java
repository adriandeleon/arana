package app.arana;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javafx.application.Platform;
import javafx.stage.Stage;
import javafx.stage.Window;

import app.arana.instance.SingleInstance;
import app.arana.run.AppState;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The application itself: init (the zoomed sheets, the single-instance endpoint), start (the window, the folder),
 * a second launch handing it a folder, and stop.
 */
@Tag("fx")
class AranaAppFxTest {

    @Test
    void theAppStartsTakesAHandOffAndStops() throws Exception {
        boot();
        Path folder = Files.createTempDirectory("arana-app");
        Files.writeString(folder.resolve("a.http"), "### One\nGET http://127.0.0.1:9/x\n");
        AppState before = Main.state;
        boolean newInstance = Main.newInstance;
        var app = new AranaApp();
        try {
            Main.state = new AppState();
            Main.state.shareHistoryWithEditora = false;
            Main.newInstance = false;
            app.init(); // off the FX thread, as the launcher calls it
            Stage stage = call(() -> {
                var s = new Stage();
                app.start(s);
                return s;
            });
            assertTrue(call(stage::isShowing));
            // A second launch hands its folder over; the running window opens it.
            assertTrue(SingleInstance.handOff(AppState.configDir(), List.of(folder.toString())));
            long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            while (!folder.toString().equals(Main.state.lastFolder)) {
                assertTrue(System.nanoTime() < until, "the handed-off folder never opened");
                Thread.sleep(20);
            }
            assertEquals(folder.toString(), Main.state.lastFolder);
            app.stop();
            call(() -> {
                stage.close();
                return null;
            });
        } finally {
            Main.state = before;
            Main.newInstance = newInstance;
            app.stop();
            call(() -> {
                for (Window w : List.copyOf(Window.getWindows())) {
                    if (w instanceof Stage s) {
                        s.close();
                    }
                }
                return null;
            });
        }
    }

    private static void boot() throws Exception {
        var started = new CountDownLatch(1);
        try {
            Platform.startup(started::countDown);
        } catch (IllegalStateException alreadyRunning) {
            started.countDown();
        }
        started.await(30, TimeUnit.SECONDS);
        Platform.setImplicitExit(false);
    }

    private static <T> T call(Callable<T> task) throws Exception {
        var result = new AtomicReference<T>();
        var error = new AtomicReference<Exception>();
        var done = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                result.set(task.call());
            } catch (Exception e) {
                error.set(e);
            } finally {
                done.countDown();
            }
        });
        assertTrue(done.await(30, TimeUnit.SECONDS));
        if (error.get() != null) {
            throw error.get();
        }
        return result.get();
    }
}
