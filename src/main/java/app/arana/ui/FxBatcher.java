package app.arana.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.util.Duration;

import org.jspecify.annotations.Nullable;

/**
 * Hands items that arrive on other threads (file-system events, Run All progress) to the FX thread in batches at
 * least {@value #MIN_INTERVAL_MS} ms apart, never one {@code runLater} per item (PERF-07).
 */
final class FxBatcher<T> {

    static final long MIN_INTERVAL_MS = 16;

    private final List<T> buffer = new ArrayList<>();
    private final AtomicBoolean scheduled = new AtomicBoolean();
    private final Consumer<List<T>> onFx;
    private long lastDrain;
    private @Nullable PauseTransition wait;

    FxBatcher(Consumer<List<T>> onFx) {
        this.onFx = onFx;
    }

    /** From any thread. */
    void offer(T item) {
        synchronized (buffer) {
            buffer.add(item);
        }
        if (scheduled.compareAndSet(false, true)) {
            Platform.runLater(this::drainWhenDue);
        }
    }

    private void drainWhenDue() {
        long since = System.currentTimeMillis() - lastDrain;
        if (since < MIN_INTERVAL_MS) {
            if (wait == null) {
                wait = new PauseTransition();
                wait.setOnFinished(e -> drain());
            }
            wait.setDuration(Duration.millis(MIN_INTERVAL_MS - since));
            wait.playFromStart();
        } else {
            drain();
        }
    }

    private void drain() {
        List<T> batch;
        synchronized (buffer) {
            batch = new ArrayList<>(buffer);
            buffer.clear();
        }
        scheduled.set(false);
        lastDrain = System.currentTimeMillis();
        if (!batch.isEmpty()) {
            onFx.accept(batch);
        }
        synchronized (buffer) {
            if (!buffer.isEmpty() && scheduled.compareAndSet(false, true)) {
                Platform.runLater(this::drainWhenDue);
            }
        }
    }

    void stop() {
        if (wait != null) {
            wait.stop();
        }
    }
}
