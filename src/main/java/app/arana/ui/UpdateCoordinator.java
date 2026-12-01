package app.arana.ui;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.logging.Logger;

import javafx.animation.PauseTransition;
import javafx.application.Platform;

import app.arana.AppInfo;
import app.arana.run.AppState;
import app.arana.update.ReleaseInfo;
import app.arana.update.UpdateCheck;
import app.arana.update.UpdateService;
import org.jspecify.annotations.Nullable;

import static app.arana.i18n.Catalog.tr;

/**
 * The update check (DIAG-05): once per app session, at most once a day, a few seconds after the first frame, and only
 * while the setting is on. A newer release is said in the status bar and in About (DIAG-09, ABOUT-02); Check for
 * Updates runs it by hand (DIAG-10). It never downloads or installs anything.
 */
final class UpdateCoordinator {

    /** What About shows. */
    enum State {
        NEVER,
        CHECKING,
        AVAILABLE,
        UP_TO_DATE,
        FAILED
    }

    /** The system property the test suite sets to {@code off}, so no test reaches GitHub. */
    static final String PROPERTY = "arana.updateCheck";

    /** How long after the first frame the automatic check waits (PERF-15: three seconds or more). */
    static final Duration STARTUP_DELAY = Duration.ofSeconds(5);

    private static final Logger LOG = Logger.getLogger(UpdateCoordinator.class.getName());

    private final AppState state;
    private final Function<String, UpdateService.Outcome> check;
    private final BiConsumer<String, MessageLog.Severity> echo;
    private final Duration startupDelay;
    private final LongSupplier clock;
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();
    private State current = State.NEVER;
    private @Nullable ReleaseInfo latest;
    private @Nullable String error;
    private boolean scheduled;
    /** The current request; an answer to an older one is dropped (PERF-03). */
    private final AtomicLong generation = new AtomicLong();
    /** The startup check's wait, while it waits: {@link #cancel} stops it, so a closed app checks nothing. */
    private @Nullable PauseTransition pending;

    UpdateCoordinator(AppState state, BiConsumer<String, MessageLog.Severity> echo) {
        this(state, new UpdateService()::check, echo, STARTUP_DELAY, System::currentTimeMillis);
    }

    UpdateCoordinator(
            AppState state,
            Function<String, UpdateService.Outcome> check,
            BiConsumer<String, MessageLog.Severity> echo,
            Duration startupDelay,
            LongSupplier clock) {
        this.state = state;
        this.check = check;
        this.echo = echo;
        this.startupDelay = startupDelay;
        this.clock = clock;
    }

    State state() {
        return current;
    }

    @Nullable
    ReleaseInfo latest() {
        return latest;
    }

    @Nullable
    String error() {
        return error;
    }

    void addListener(Runnable listener) {
        listeners.add(listener);
    }

    void removeListener(Runnable listener) {
        listeners.remove(listener);
    }

    /** Whether the automatic check may run at all: the setting, and not switched off for the tests. */
    boolean automaticAllowed() {
        return state.checkForUpdates && !"off".equals(System.getProperty(PROPERTY));
    }

    /**
     * Schedules the automatic check, once per session, when it is allowed and a day has passed since the last one.
     * The caller calls it after the first frame; the check then waits {@link #STARTUP_DELAY}. Returns whether it did.
     */
    boolean scheduleStartupCheck() {
        if (scheduled || !automaticAllowed()) {
            return false;
        }
        if (!UpdateCheck.isDue(state.lastUpdateCheck, clock.getAsLong())) {
            return false;
        }
        scheduled = true;
        var delay = new PauseTransition(javafx.util.Duration.millis(startupDelay.toMillis()));
        delay.setOnFinished(e -> {
            pending = null;
            checkNow(false);
        });
        pending = delay;
        delay.play();
        return true;
    }

    /** Runs a check now, off the FX thread. A {@code manual} check also says "up to date" and failures. */
    void checkNow(boolean manual) {
        if (current == State.CHECKING) {
            return;
        }
        current = State.CHECKING;
        fire();
        if (manual) {
            echo.accept(tr("update.checking"), MessageLog.Severity.INFO);
        }
        long mine = generation.incrementAndGet();
        Thread.ofPlatform().daemon().name("update-check").start(() -> {
            UpdateService.Outcome outcome = check.apply(AppInfo.VERSION);
            Platform.runLater(() -> {
                if (mine == generation.get()) {
                    finish(outcome, manual);
                }
            });
        });
    }

    /** Drops the check in flight, if any: its answer is never applied. A startup check still waiting never runs. */
    void cancel() {
        PauseTransition waiting = pending;
        pending = null;
        if (waiting != null) {
            waiting.stop();
        }
        generation.incrementAndGet();
        if (current == State.CHECKING) {
            current = State.NEVER;
            fire();
        }
    }

    boolean startupCheckPending() {
        return pending != null;
    }

    void finish(UpdateService.Outcome outcome, boolean manual) {
        state.lastUpdateCheck = clock.getAsLong();
        state.saveSoon();
        latest = outcome.newer();
        error = outcome.error();
        ReleaseInfo found = latest;
        String failure = error;
        if (found != null) {
            current = State.AVAILABLE;
            echo.accept(tr("update.available", AppInfo.NAME, found.version()), MessageLog.Severity.INFO);
        } else if (failure != null) {
            current = State.FAILED;
            LOG.info("Update check failed: " + failure);
            if (manual) {
                echo.accept(tr("update.failed", failure), MessageLog.Severity.WARNING);
            }
        } else {
            current = State.UP_TO_DATE;
            if (manual) {
                echo.accept(tr("update.upToDate", AppInfo.NAME, AppInfo.VERSION), MessageLog.Severity.INFO);
            }
        }
        fire();
    }

    /** About's line for the last check, whatever it answered (ABOUT-02). */
    String summary() {
        ReleaseInfo found = latest;
        return switch (current) {
            case NEVER -> state.lastUpdateCheck > 0 ? tr("update.summary.earlier") : tr("update.summary.never");
            case CHECKING -> tr("update.checking");
            case AVAILABLE ->
                found == null
                        ? tr("update.summary.someAvailable")
                        : tr("update.summary.available", AppInfo.NAME, found.version());
            case UP_TO_DATE -> tr("update.summary.upToDate");
            case FAILED -> tr("update.summary.failed", error);
        };
    }

    private void fire() {
        listeners.forEach(Runnable::run);
    }
}
