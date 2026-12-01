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

    /** The worker; a new one starts if work comes after {@link #shutdown} (a window opened again, in the tests). */
    private static ExecutorService worker = newWorker();

    private static ExecutorService newWorker() {
        return Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "arana-io");
            t.setDaemon(true);
            return t;
        });
    }

    private static synchronized ExecutorService worker() {
        if (worker.isShutdown()) {
            worker = newWorker();
        }
        return worker;
    }

    private Io() {}

    public static void run(Runnable work) {
        worker().execute(() -> {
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
        worker().execute(() -> {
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
        ExecutorService w;
        synchronized (Io.class) {
            w = worker;
        }
        w.shutdown();
        try {
            w.awaitTermination(3, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
