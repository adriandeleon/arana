package app.arana.ui;

import java.util.List;

import javafx.stage.Stage;
import javafx.stage.Window;

import app.arana.run.AppState;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * PERF-14: the first window builds only what it shows. The palette, the Message Log, the request tabs that aren't
 * selected, the response's result views, Settings and the Debug Log come when first opened.
 */
@Tag("fx")
class StartupDeferralFxTest {

    private static MainWindow window;
    private static Stage stage;

    @BeforeAll
    static void open() throws Exception {
        FxTestSupport.boot();
        FxTestSupport.run(() -> {
            var state = new AppState();
            state.shareHistoryWithEditora = false;
            stage = new Stage();
            window = new MainWindow(stage, state);
            window.show();
        });
    }

    @AfterAll
    static void close() throws Exception {
        FxTestSupport.run(() -> {
            for (Window w : List.copyOf(Window.getWindows())) {
                if (w instanceof Stage s) {
                    s.close();
                }
            }
        });
    }

    @Test
    void theFirstWindowBuildsOnlyWhatItShows() throws Exception {
        assertFalse(FxTestSupport.call(window::paletteBuilt), "the palette");
        assertFalse(FxTestSupport.call(window::messageLogBuilt), "the Message Log");
        assertNull(FxTestSupport.call(window::settingsWindow), "Settings");
        assertEquals(
                List.of(true, false, false, false, false, false, false),
                FxTestSupport.call(() -> List.of(RequestPane.Section.values()).stream()
                        .map(window.requestPane()::built)
                        .toList()),
                "only the selected request tab");
        assertNull(
                FxTestSupport.call(() -> stage.getScene().getRoot().lookup(".response-body")),
                "the response's result views");
        assertEquals(
                1,
                FxTestSupport.call(() -> Window.getWindows().stream()
                                .filter(Window::isShowing)
                                .count())
                        .intValue(),
                "no other window");

        // Each is built when first opened.
        FxTestSupport.run(() -> window.commands().run("palette.show"));
        assertTrue(FxTestSupport.call(window::paletteBuilt));
        FxTestSupport.run(() -> window.commands().run("view.messageLog"));
        assertTrue(FxTestSupport.call(window::messageLogBuilt));
    }
}
