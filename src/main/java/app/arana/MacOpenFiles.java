package app.arana;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.sun.glass.ui.Application;
import org.jspecify.annotations.Nullable;

/**
 * A {@code .http} file opened from Finder reaches the running window (CLI-07, the macOS half). Finder sends it as
 * an AppKit {@code openFiles} event, never as a command-line argument, so neither {@code main} nor the
 * single-instance hand-off sees it; this wraps Glass's event handler to receive it. After Editora's
 * {@code MacOpenFiles}.
 *
 * <p>A class of its own, loaded only when {@link #install} runs on macOS: without the {@code --add-exports} of
 * {@code com.sun.glass.ui} (the launcher, the {@code ./arana} script and the pom carry it) the failure is logged and
 * the app starts as before. The bundle declares {@code .http} as a document type
 * ({@code scripts/fix-mac-bundle-version.sh}).
 */
final class MacOpenFiles {

    private static final Logger LOG = Logger.getLogger(MacOpenFiles.class.getName());

    private MacOpenFiles() {}

    /** Hands each batch of opened files to {@code onOpen}, on the FX thread; every other event stays JavaFX's. */
    static void install(Consumer<List<String>> onOpen) {
        try {
            Application app = Application.GetApplication();
            if (app == null) {
                return;
            }
            app.setEventHandler(new Handler(app.getEventHandler(), onOpen));
        } catch (Throwable t) {
            LOG.log(Level.FINE, "macOS open-files handler unavailable", t);
        }
    }

    /** Glass's handler with {@code openFiles} forwarded too; {@code setEventHandler} replaces it whole. */
    static final class Handler extends Application.EventHandler {
        private final Application.@Nullable EventHandler delegate;
        private final Consumer<List<String>> onOpen;

        Handler(Application.@Nullable EventHandler delegate, Consumer<List<String>> onOpen) {
            this.delegate = delegate;
            this.onOpen = onOpen;
        }

        @Override
        public void handleOpenFilesAction(Application app, long time, String @Nullable [] files) {
            if (delegate != null) {
                delegate.handleOpenFilesAction(app, time, files);
            }
            if (files == null) {
                return;
            }
            List<String> paths = Arrays.stream(files)
                    .filter(Objects::nonNull)
                    .filter(f -> !f.isBlank())
                    .toList();
            if (!paths.isEmpty()) {
                javafx.application.Platform.runLater(() -> onOpen.accept(paths));
            }
        }

        @Override
        public void handleWillFinishLaunchingAction(Application app, long time) {
            if (delegate != null) {
                delegate.handleWillFinishLaunchingAction(app, time);
            }
        }

        @Override
        public void handleDidFinishLaunchingAction(Application app, long time) {
            if (delegate != null) {
                delegate.handleDidFinishLaunchingAction(app, time);
            }
        }

        @Override
        public void handleWillBecomeActiveAction(Application app, long time) {
            if (delegate != null) {
                delegate.handleWillBecomeActiveAction(app, time);
            }
        }

        @Override
        public void handleDidBecomeActiveAction(Application app, long time) {
            if (delegate != null) {
                delegate.handleDidBecomeActiveAction(app, time);
            }
        }

        @Override
        public void handleWillResignActiveAction(Application app, long time) {
            if (delegate != null) {
                delegate.handleWillResignActiveAction(app, time);
            }
        }

        @Override
        public void handleDidResignActiveAction(Application app, long time) {
            if (delegate != null) {
                delegate.handleDidResignActiveAction(app, time);
            }
        }

        @Override
        public void handleDidReceiveMemoryWarning(Application app, long time) {
            if (delegate != null) {
                delegate.handleDidReceiveMemoryWarning(app, time);
            }
        }

        @Override
        public void handleWillHideAction(Application app, long time) {
            if (delegate != null) {
                delegate.handleWillHideAction(app, time);
            }
        }

        @Override
        public void handleDidHideAction(Application app, long time) {
            if (delegate != null) {
                delegate.handleDidHideAction(app, time);
            }
        }

        @Override
        public void handleWillUnhideAction(Application app, long time) {
            if (delegate != null) {
                delegate.handleWillUnhideAction(app, time);
            }
        }

        @Override
        public void handleDidUnhideAction(Application app, long time) {
            if (delegate != null) {
                delegate.handleDidUnhideAction(app, time);
            }
        }

        @Override
        public void handleQuitAction(Application app, long time) {
            if (delegate != null) {
                delegate.handleQuitAction(app, time);
            }
        }

        @Override
        public void handlePreferencesChanged(Map<String, Object> preferences) {
            if (delegate != null) {
                delegate.handlePreferencesChanged(preferences);
            }
        }
    }
}
