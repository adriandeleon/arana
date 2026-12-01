package app.arana;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import javafx.application.Application;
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
        String tour = System.getProperty("arana.tour");
        if (tour != null && !tour.isBlank()) {
            window.tourWhenOpen(Path.of(tour));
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
