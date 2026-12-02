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
        app.arana.run.Io.then(
                () -> java.util.Optional.ofNullable(folderFrom(args, null)),
                folder -> folder.ifPresent(w::openFolder),
                e -> {});
    }

    @Override
    public void stop() {
        if (instance != null) {
            instance.close();
        }
    }

    @Override
    public void start(Stage stage) {
        // Inter before any stylesheet, then on every window's scene (ICON-01, ICON-02).
        app.arana.ui.Fonts.load();
        app.arana.ui.Fonts.install();
        AppState state = Main.state;
        var window = new MainWindow(stage, state);
        window.setUrlOpener(getHostServices()::showDocument);
        window.show();
        this.window = window;
        List<List<String>> waiting = List.copyOf(pending);
        pending.clear();
        waiting.forEach(this::handOff);
        // Which folder to open is a look at the disk: made off the FX thread (PERF-01).
        app.arana.run.Io.then(
                () -> java.util.Optional.ofNullable(folderFrom(Main.folders, state)),
                folder -> folder.ifPresent(window::openFolder),
                e -> {});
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

    static void aotTrain(@Nullable String flag, Runnable exit) {
        if (flag == null || flag.isBlank()) {
            return;
        }
        var settle = new javafx.animation.PauseTransition(AOT_SETTLE);
        settle.setOnFinished(e -> exit.run());
        settle.play();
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
