package app.arana;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.stage.Stage;

import app.arana.run.AppState;
import app.arana.ui.MainWindow;
import org.jspecify.annotations.Nullable;

/** The desktop app. {@code arana [folder]} opens a folder of .http files; with none, the last one. */
public final class AranaApp extends Application {

    /** The running app's end of the hand-off (CLI-07), or null with --new-instance or where it can't bind. */
    private app.arana.instance.@Nullable SingleInstance instance;

    /** The window hand-offs go to, once it exists; what arrives before waits in {@link #pending}. */
    private @Nullable MainWindow window;

    private final List<List<String>> pending = new java.util.ArrayList<>();

    /**
     * Off the FX thread, before the window: the stylesheets at the saved UI zoom (WIN-12, PERF-01), and the
     * single-instance endpoint, which a later launch hands its folders to (CLI-07). Binding a socket is I/O, so it
     * happens here, not in start().
     */
    @Override
    public void init() {
        Main.settingsRead(); // PERF-16: the read main started, overlapped with the toolkit's start
        MainWindow.prepare(Main.state);
        if (!Main.newInstance) {
            instance = app.arana.instance.SingleInstance.listen(
                    app.arana.run.AppState.configDir(),
                    args -> javafx.application.Platform.runLater(() -> handOff(args)));
        }
    }

    /** A later launch's folders: the running window opens the first one there is and comes to the front. */
    private void handOff(List<String> args) {
        MainWindow w = window;
        if (w == null) {
            pending.add(args);
            return;
        }
        w.bringToFront();
        // Which of them is a folder or a file is a look at the disk: made off the FX thread (PERF-01).
        app.arana.run.Io.then(() -> plan(args, null), plan -> open(w, plan), e -> {});
    }

    @Override
    public void stop() {
        if (instance != null) {
            instance.close();
        }
        if (sampler != null) {
            sampler.stop();
        }
    }

    /** The FX thread's stall sampler, when asked for (PERF-20). */
    private app.arana.ui.@Nullable StallSampler sampler;

    @Override
    public void start(Stage stage) {
        sampler = app.arana.ui.StallSampler.startIfAsked(); // PERF-20: off unless -Darana.sampleFx asks
        // Inter before any stylesheet, then on every window's scene (ICON-01, ICON-02).
        app.arana.ui.Fonts.load();
        app.arana.ui.Fonts.install();
        AppState state = Main.state;
        var window = new MainWindow(stage, state);
        window.setUrlOpener(getHostServices()::showDocument);
        window.show();
        StartupMarks.mark("window"); // PERF-19
        window.afterFirstFrame(() -> {
            StartupMarks.mark("first-paint");
            java.util.logging.Logger.getLogger(AranaApp.class.getName())
                    .info("Start-up: " + StartupMarks.line(StartupMarks.marks()));
            startupMarks(System.getProperty(StartupMarks.PROPERTY), Platform::exit);
        });
        this.window = window;
        List<List<String>> waiting = List.copyOf(pending);
        pending.clear();
        waiting.forEach(this::handOff);
        if (Main.noSession) {
            state.lastRequestFile = null; // CLI-04: neither the last folder nor its request
        }
        // Which folder to open is a look at the disk: made off the FX thread (PERF-01).
        app.arana.run.Io.then(
                () -> plan(Main.folders, Main.noSession ? null : state), plan -> open(window, plan), e -> {});
        app.arana.instance.ConfigLock lock = Main.configLock;
        if (lock != null && !lock.alone()) {
            window.warnAtStart(app.arana.i18n.Catalog.tr("status.sharedConfig")); // CLI-08
        }
        if (Os.isMac()) {
            MacOpenFiles.install(this::handOff); // a .http file opened from Finder (CLI-07)
        }
        String tour = System.getProperty("arana.tour");
        if (tour != null && !tour.isBlank()) {
            window.tourWhenOpen(Path.of(tour));
        }
        smokeTest(System.getProperty(SMOKE_TEST), Platform::exit);
        aotTrain(System.getProperty(AOT_TRAIN), Platform::exit);
    }

    /**
     * {@code -Darana.smokeTest=<file>}: the packaged-app check ({@code scripts/smoke-test.sh}, REL-29). Once the
     * window is showing, {@code window-shown} is written to the file and the app exits: the launcher, the bundled
     * runtime, the JavaFX natives and Arana's start-up all worked.
     */
    static final String SMOKE_TEST = "arana.smokeTest";

    /**
     * {@code -Darana.aotTrain=1}: the AOT cache's training run ({@code scripts/aot-train.sh}, REL-10). The window
     * paints and settles, so the scene, control and CSS classes a start loads are recorded, then the app exits.
     */
    static final String AOT_TRAIN = "arana.aotTrain";

    /** How long a training run lets the first window settle before it exits. */
    static final javafx.util.Duration AOT_SETTLE = javafx.util.Duration.seconds(3);

    static void smokeTest(@Nullable String file, Runnable exit) {
        if (file == null || file.isBlank()) {
            return;
        }
        // On a later pulse, so the window has shown; the write is I/O, off the FX thread (PERF-01).
        Platform.runLater(() -> app.arana.run.Io.then(
                () -> Files.writeString(Path.of(file), "window-shown\n"), written -> exit.run(), e -> exit.run()));
    }

    /** A measuring run (PERF-19): the marks to {@code file}, off the FX thread, then the app exits. */
    static void startupMarks(@Nullable String file, Runnable exit) {
        if (file == null || file.isBlank()) {
            return;
        }
        String marks = StartupMarks.file(StartupMarks.marks());
        app.arana.run.Io.then(() -> Files.writeString(Path.of(file), marks), written -> exit.run(), e -> exit.run());
    }

    static void aotTrain(@Nullable String flag, Runnable exit) {
        if (flag == null || flag.isBlank()) {
            return;
        }
        var settle = new javafx.animation.PauseTransition(AOT_SETTLE);
        settle.setOnFinished(e -> exit.run());
        settle.play();
    }

    /**
     * What a launch opens (CLI-06): the folder, the first .http file named in it, whose request opens first, and the
     * named files outside that folder, which a window of one folder can't show.
     */
    record Plan(@Nullable Path folder, @Nullable Path file, List<Path> elsewhere) {}

    /** Works out the {@link Plan} for {@code args}: a look at the disk, off the FX thread. */
    static Plan plan(List<String> args, @Nullable AppState state) {
        Path folder = folderFrom(args, state);
        Path file = null;
        List<Path> elsewhere = new java.util.ArrayList<>();
        for (String a : args) {
            Path p = Path.of(a).toAbsolutePath().normalize();
            if (!Files.isRegularFile(p)) {
                continue;
            }
            if (folder != null && folder.equals(p.getParent())) {
                if (file == null) {
                    file = p;
                }
            } else {
                elsewhere.add(p);
            }
        }
        return new Plan(folder, file, List.copyOf(elsewhere));
    }

    private static void open(MainWindow window, Plan plan) {
        Path folder = plan.folder();
        if (folder == null) {
            return;
        }
        if (plan.file() != null) {
            window.openFolderAt(folder, plan.file());
        } else {
            window.openFolder(folder);
        }
        for (Path p : plan.elsewhere()) {
            window.warnAtStart(app.arana.i18n.Catalog.tr("status.notInFolder", p.getFileName(), folder));
        }
    }

    /** The folder {@code args} name (a folder, or a file's folder), else {@code state}'s last one when given. */
    private static @Nullable Path folderFrom(List<String> args, @Nullable AppState state) {
        for (String a : args) {
            Path p = Path.of(a).toAbsolutePath().normalize();
            if (Files.isDirectory(p)) {
                return p;
            }
            if (Files.isRegularFile(p) && p.getParent() != null) {
                return p.getParent();
            }
        }
        if (state != null && state.lastFolder != null && Files.isDirectory(Path.of(state.lastFolder))) {
            return Path.of(state.lastFolder);
        }
        return null;
    }
}
