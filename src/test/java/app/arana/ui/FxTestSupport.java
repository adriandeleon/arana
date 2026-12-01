package app.arana.ui;

import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javafx.application.Platform;

/**
 * Plumbing for the headless FX tests (tagged {@code fx}, QUAL-06): boots JavaFX once on the built-in Headless glass
 * platform ({@code -Dglass.platform=Headless}, set by surefire: no display, no xvfb, no Monocle; PLAT-11) and runs
 * work on the FX thread.
 */
final class FxTestSupport {

    private static boolean booted;

    private FxTestSupport() {}

    static synchronized void boot() throws Exception {
        if (booted) {
            return;
        }
        var started = new CountDownLatch(1);
        try {
            Platform.startup(started::countDown);
        } catch (IllegalStateException alreadyRunning) {
            started.countDown();
        }
        if (!started.await(30, TimeUnit.SECONDS)) {
            throw new IllegalStateException("the JavaFX toolkit did not start");
        }
        Platform.setImplicitExit(false);
        run(Fonts::load);
        booted = true;
    }

    /** Runs {@code task} on the FX thread and waits, rethrowing its failure. */
    static void run(Runnable task) throws Exception {
        call(() -> {
            task.run();
            return null;
        });
    }

    static <T> T call(Callable<T> task) throws Exception {
        if (Platform.isFxApplicationThread()) {
            return task.call();
        }
        var result = new AtomicReference<T>();
        var error = new AtomicReference<Throwable>();
        var done = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                result.set(task.call());
            } catch (Throwable t) {
                error.set(t);
            } finally {
                done.countDown();
            }
        });
        if (!done.await(30, TimeUnit.SECONDS)) {
            throw new IllegalStateException("the FX thread did not finish the task");
        }
        if (error.get() instanceof Exception e) {
            throw e;
        }
        if (error.get() instanceof Error e) {
            throw e;
        }
        return result.get();
    }
}
