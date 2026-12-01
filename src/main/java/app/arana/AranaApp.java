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

    /** Off the FX thread, before the window: the stylesheets at the saved UI zoom (WIN-12, PERF-01). */
    @Override
    public void init() {
        MainWindow.prepare(Main.state);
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

    private static @Nullable Path folderFrom(List<String> args, AppState state) {
        for (String a : args) {
            Path p = Path.of(a).toAbsolutePath().normalize();
            if (Files.isDirectory(p)) {
                return p;
            }
            if (Files.isRegularFile(p) && p.getParent() != null) {
                return p.getParent();
            }
        }
        if (state.lastFolder != null && Files.isDirectory(Path.of(state.lastFolder))) {
            return Path.of(state.lastFolder);
        }
        return null;
    }
}
