package app.arana.ui;

import java.util.Arrays;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Logger;
import java.util.stream.Collectors;

import javafx.application.Platform;

import org.jspecify.annotations.Nullable;

/**
 * What the FX thread is doing when the window stops answering (PERF-20). Off unless asked: {@code -Darana.sampleFx}
 * or {@code ARANA_SAMPLE_FX}, set to nothing for a 500 ms threshold or to one in milliseconds. A background thread
 * posts a heartbeat to the FX thread every 100 ms; while one waits longer than the threshold, the FX thread's stack
 * goes to the Debug Log, at most once a second, so a stall names the line it is stuck on.
 */
public final class StallSampler {

    public static final String PROPERTY = "arana.sampleFx";
    public static final String ENV = "ARANA_SAMPLE_FX";
    static final long DEFAULT_THRESHOLD_MS = 500;

    private static final Logger LOG = Logger.getLogger(StallSampler.class.getName());

    private final Thread fx;
    private final long thresholdNanos;
    private final ScheduledExecutorService ticker;
    private final AtomicBoolean waiting = new AtomicBoolean();
    private volatile long posted;
    private long lastReport;

    private StallSampler(Thread fx, long thresholdMs) {
        this.fx = fx;
        this.thresholdNanos = TimeUnit.MILLISECONDS.toNanos(thresholdMs);
        this.ticker = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "arana-stall-sampler");
            t.setDaemon(true);
            return t;
        });
    }

    /**
     * The threshold the switch asks for, in milliseconds, or null when the sampler is off: the property first, then
     * the environment variable. An empty or non-numeric value is the default. Pure.
     */
    static @Nullable Long threshold(@Nullable String property, @Nullable String env) {
        String asked = property != null ? property : env;
        if (asked == null) {
            return null;
        }
        try {
            long ms = Long.parseLong(asked.strip());
            return ms > 0 ? ms : DEFAULT_THRESHOLD_MS;
        } catch (NumberFormatException e) {
            return DEFAULT_THRESHOLD_MS;
        }
    }

    /** Starts sampling the calling thread, the FX thread, when the switch is on; null when it is off. */
    public static @Nullable StallSampler startIfAsked() {
        Long ms = threshold(System.getProperty(PROPERTY), System.getenv(ENV));
        if (ms == null) {
            return null;
        }
        var sampler = new StallSampler(Thread.currentThread(), ms);
        sampler.ticker.scheduleAtFixedRate(sampler::tick, 100, 100, TimeUnit.MILLISECONDS);
        LOG.info("Sampling the FX thread: a stall of " + ms + " ms or more is logged with its stack");
        return sampler;
    }

    private void tick() {
        long now = System.nanoTime();
        if (waiting.compareAndSet(false, true)) {
            posted = now;
            Platform.runLater(() -> waiting.set(false));
            return;
        }
        long stalled = now - posted;
        if (stalled > thresholdNanos && now - lastReport > TimeUnit.SECONDS.toNanos(1)) {
            lastReport = now;
            LOG.warning(describe(TimeUnit.NANOSECONDS.toMillis(stalled), fx.getStackTrace()));
        }
    }

    /** The log line for a stall: how long, then the FX thread's stack, a frame a line. Pure. */
    static String describe(long stalledMs, StackTraceElement[] stack) {
        return "The FX thread has not answered for " + stalledMs + " ms; it is at:\n"
                + Arrays.stream(stack).map(f -> "    at " + f).collect(Collectors.joining("\n"));
    }

    public void stop() {
        ticker.shutdownNow();
    }
}
