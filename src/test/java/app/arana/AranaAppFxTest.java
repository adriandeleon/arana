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
            Main.state.language = "en"; // init starts the catalog: the tests read English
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

    /** REL-29: the packaged-app check writes its marker once the window is up, then exits. */
    @Test
    void theSmokeTestHookWritesItsMarkerThenExits() throws Exception {
        boot();
        Path marker = Files.createTempDirectory("arana-smoke").resolve("smoke.txt");
        var exited = new CountDownLatch(1);
        call(() -> {
            AranaApp.smokeTest(null, exited::countDown);
            AranaApp.smokeTest(" ", exited::countDown);
            AranaApp.smokeTest(marker.toString(), exited::countDown);
            return null;
        });
        assertTrue(exited.await(10, TimeUnit.SECONDS), "the smoke test never exited");
        assertEquals("window-shown\n", Files.readString(marker));
    }

    /** REL-10: the AOT training run lets the window settle, then exits. */
    @Test
    void theAotTrainingHookExitsOnceTheWindowSettled() throws Exception {
        boot();
        var exited = new CountDownLatch(1);
        call(() -> {
            AranaApp.aotTrain(null, exited::countDown);
            AranaApp.aotTrain("", exited::countDown);
            AranaApp.aotTrain("1", exited::countDown);
            return null;
        });
        assertTrue(exited.await(10, TimeUnit.SECONDS), "the training run never exited");
    }

    /**
     * CLI-07 on macOS: the files Finder opens reach the window, blank ones dropped, and every other Glass event still
     * reaches JavaFX's own handler. Glass's handler is driven directly, so this runs on every OS.
     */
    @Test
    void finderOpenFilesReachTheWindowAndOtherEventsPassThrough() throws Exception {
        boot();
        var calls = new java.util.ArrayList<String>();
        var delegate = new com.sun.glass.ui.Application.EventHandler() {
            @Override
            public void handleOpenFilesAction(com.sun.glass.ui.Application app, long time, String[] files) {
                calls.add("openFiles");
            }

            @Override
            public void handleQuitAction(com.sun.glass.ui.Application app, long time) {
                calls.add("quit");
            }

            @Override
            public void handleDidBecomeActiveAction(com.sun.glass.ui.Application app, long time) {
                calls.add("active");
            }
        };
        var opened = new AtomicReference<List<String>>();
        var done = new CountDownLatch(1);
        for (var handler : List.of(
                new MacOpenFiles.Handler(delegate, files -> {
                    opened.set(files);
                    done.countDown();
                }),
                new MacOpenFiles.Handler(null, files -> {}))) {
            handler.handleWillFinishLaunchingAction(null, 0);
            handler.handleDidFinishLaunchingAction(null, 0);
            handler.handleWillBecomeActiveAction(null, 0);
            handler.handleDidBecomeActiveAction(null, 0);
            handler.handleWillResignActiveAction(null, 0);
            handler.handleDidResignActiveAction(null, 0);
            handler.handleDidReceiveMemoryWarning(null, 0);
            handler.handleWillHideAction(null, 0);
            handler.handleDidHideAction(null, 0);
            handler.handleWillUnhideAction(null, 0);
            handler.handleDidUnhideAction(null, 0);
            handler.handleQuitAction(null, 0);
            handler.handlePreferencesChanged(java.util.Map.of());
            handler.handleOpenFilesAction(null, 0, null);
            handler.handleOpenFilesAction(null, 0, new String[] {});
            handler.handleOpenFilesAction(null, 0, new String[] {null, " ", "/tmp/a.http"});
        }
        assertTrue(done.await(10, TimeUnit.SECONDS));
        assertEquals(List.of("/tmp/a.http"), opened.get());
        assertEquals(List.of("active", "quit", "openFiles", "openFiles", "openFiles"), calls);
        MacOpenFiles.install(files -> {}); // wraps whatever handler this platform has, or logs and does nothing
    }

    /** CLI-06, CLI-04: the folder of the files named, the first of them open first, and the others said. */
    @Test
    void aLaunchOpensTheFolderOfTheFilesNamed() throws Exception {
        Path folder = Files.createTempDirectory("arana-plan");
        Path a = Files.writeString(folder.resolve("a.http"), "GET http://x/a\n");
        Path b = Files.writeString(folder.resolve("b.http"), "GET http://x/b\n");
        Path other =
                Files.writeString(Files.createTempDirectory("arana-elsewhere").resolve("c.http"), "GET x\n");
        AranaApp.Plan plan = AranaApp.plan(List.of(a.toString(), b.toString(), other.toString()), null);
        assertEquals(folder.toAbsolutePath().normalize(), plan.folder());
        assertEquals(a.toAbsolutePath().normalize(), plan.file());
        assertEquals(List.of(other.toAbsolutePath().normalize()), plan.elsewhere());
        var state = new AppState();
        state.lastFolder = folder.toString();
        assertEquals(folder, AranaApp.plan(List.of(), state).folder(), "with nothing named, the last folder");
        assertEquals(null, AranaApp.plan(List.of(), null).folder(), "--no-session: none");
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
