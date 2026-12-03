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

    /** Starts {@code task} on the FX thread and returns at once: for a command that opens a modal dialog. */
    static void later(Runnable task) {
        Platform.runLater(task);
    }

    /** Waits until {@code condition} holds on the FX thread, or fails after ten seconds. */
    static void waitFor(Callable<Boolean> condition, String what) throws Exception {
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!call(condition)) {
            if (System.nanoTime() > until) {
                throw new AssertionError("timed out waiting for " + what);
            }
            Thread.sleep(15);
        }
    }

    /**
     * Waits until the work queued on {@code Io} so far has run and handed its answers to the FX thread: the {@code Io}
     * thread runs in order and the FX thread takes its answers in order, so a marker queued now lands after them.
     */
    static void settleIo() throws Exception {
        var landed = new CountDownLatch(1);
        app.arana.run.Io.then(() -> Boolean.TRUE, done -> landed.countDown(), e -> landed.countDown());
        if (!landed.await(10, TimeUnit.SECONDS)) {
            throw new AssertionError("timed out waiting for the Io thread");
        }
    }

    /**
     * Answers the modal dialog that is open (one a command opened through {@link #later}) by pressing its button
     * named {@code button}, after {@code before} has done its part (typing, ticking) on the dialog's pane.
     */
    static void answer(String button, java.util.function.Consumer<javafx.scene.control.DialogPane> before)
            throws Exception {
        waitFor(() -> dialogPane() != null, "a dialog");
        run(() -> {
            var pane = java.util.Objects.requireNonNull(dialogPane());
            before.accept(pane);
            pane.getButtonTypes().stream()
                    .filter(t -> t.getText().equals(button))
                    .findFirst()
                    .map(t -> (javafx.scene.control.Button) pane.lookupButton(t))
                    .orElseThrow(() -> new AssertionError("no button " + button + " in "
                            + pane.getButtonTypes().stream()
                                    .map(t -> t.getText())
                                    .toList()))
                    .fire();
        });
        waitFor(() -> dialogPane() == null, "the dialog to close");
    }

    static void answer(String button) throws Exception {
        answer(button, pane -> {});
    }

    /** The pane of the modal dialog showing, or null. */
    static javafx.scene.control.@org.jspecify.annotations.Nullable DialogPane dialogPane() {
        for (javafx.stage.Window w : javafx.stage.Window.getWindows()) {
            if (w.isShowing()
                    && w.getScene() != null
                    && w.getScene().getRoot() instanceof javafx.scene.control.DialogPane p) {
                return p;
            }
        }
        return null;
    }

    /** Answers the open dialog with its main action (the OK_DONE or YES button), after {@code before}. */
    static void accept(java.util.function.Consumer<javafx.scene.control.DialogPane> before) throws Exception {
        waitFor(() -> dialogPane() != null, "a dialog");
        String name = call(() -> java.util.Objects.requireNonNull(dialogPane()).getButtonTypes().stream()
                .filter(t -> t.getButtonData() == javafx.scene.control.ButtonBar.ButtonData.OK_DONE
                        || t.getButtonData() == javafx.scene.control.ButtonBar.ButtonData.YES)
                .findFirst()
                .orElseThrow()
                .getText());
        answer(name, before);
    }

    static void accept() throws Exception {
        accept(pane -> {});
    }

    /** Cancels the open dialog. */
    static void cancel() throws Exception {
        waitFor(() -> dialogPane() != null, "a dialog");
        String name = call(() -> java.util.Objects.requireNonNull(dialogPane()).getButtonTypes().stream()
                .filter(t -> t.getButtonData() == javafx.scene.control.ButtonBar.ButtonData.CANCEL_CLOSE)
                .findFirst()
                .orElseThrow()
                .getText());
        answer(name);
    }
}
