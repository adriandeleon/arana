package app.arana;

import app.arana.run.AppState;
import app.arana.ui.MainWindow;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import javafx.application.Application;
import javafx.stage.Stage;

/** The desktop app. {@code arana [folder]} opens a folder of .http files; with none, the last one. */
public final class AranaApp extends Application {

    @Override
    public void start(Stage stage) {
        AppState state = AppState.load();
        var window = new MainWindow(stage, state);
        window.show();
        Path folder = folderFrom(getParameters().getRaw(), state);
        if (folder != null) {
            window.openFolder(folder);
        }
        String tour = System.getProperty("arana.tour");
        if (tour != null && !tour.isBlank()) {
            window.runTour(Path.of(tour));
        }
    }

    private static Path folderFrom(List<String> args, AppState state) {
        for (String a : args) {
            if (a.startsWith("-")) {
                continue;
            }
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
