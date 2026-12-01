package app.arana.run;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import javafx.application.Platform;

/**
 * The one background thread for Arana's file work: reading and writing .http files, settings and env files, and
 * the formatting a response needs before it is shown. Nothing here runs on the FX thread (PERF-01); results come
 * back to it with {@link #then}.
 */
public final class Io {

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "arana-io");
        t.setDaemon(true);
        return t;
    });

    private Io() {}

    public static void run(Runnable work) {
        WORKER.execute(() -> {
            try {
                work.run();
            } catch (RuntimeException e) {
                java.util.logging.Logger.getLogger(Io.class.getName())
                        .log(java.util.logging.Level.WARNING, "Background work failed", e);
            }
        });
    }

    /** Runs {@code work} off the FX thread, then hands its result (or failure) to {@code onFx} on the FX thread. */
    public static <T> void then(Callable<T> work, Consumer<T> onFx, Consumer<Exception> onError) {
        WORKER.execute(() -> {
            try {
                T result = work.call();
                Platform.runLater(() -> onFx.accept(result));
            } catch (Exception e) {
                Platform.runLater(() -> onError.accept(e));
            }
        });
    }

    /** Waits briefly for queued work (the last writes as the app quits), then stops the thread. */
    public static void shutdown() {
        WORKER.shutdown();
        try {
            WORKER.awaitTermination(3, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
