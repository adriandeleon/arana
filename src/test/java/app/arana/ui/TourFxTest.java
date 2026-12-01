package app.arana.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

import javafx.stage.Stage;
import javafx.stage.Window;

import app.arana.run.AppState;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The smoke tour ({@code -Darana.tour=DIR}) walks the real window through its commands and saves a screenshot at each
 * step, then quits: run here end to end, against a server on loopback, it must leave every screenshot behind.
 */
@Tag("fx")
class TourFxTest {

    private static EchoServer server;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.boot();
        server = new EchoServer();
    }

    @AfterAll
    static void close() throws Exception {
        server.close();
        FxTestSupport.run(() -> {
            for (Window w : List.copyOf(Window.getWindows())) {
                if (w instanceof Stage s) {
                    s.close();
                }
            }
        });
    }

    @Test
    void theTourWalksTheAppAndLeavesItsScreenshots() throws Exception {
        Path folder = Files.createTempDirectory("arana-tour");
        Path shots = Files.createTempDirectory("arana-tour-shots");
        Files.writeString(folder.resolve("a.http"), """
                ### One
                GET %1$s/one

                ### Two
                POST %1$s/two
                Content-Type: application/json

                {"a": 1}
                """.formatted(server.base()));
        Stage stage = FxTestSupport.call(() -> {
            var state = new AppState();
            state.shareHistoryWithEditora = false;
            var s = new Stage();
            var window = new MainWindow(s, state);
            window.setOnExit(s::close); // the toolkit stays up for the other tests
            window.tourStepMillis = 400;
            window.show();
            window.openFolder(folder);
            window.tourWhenOpen(shots);
            return s;
        });
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(90);
        while (FxTestSupport.call(stage::isShowing)) {
            assertTrue(System.nanoTime() < until, "the tour never finished");
            Thread.sleep(200);
        }
        Thread.sleep(500); // the last screenshot is written in the background
        for (String shot : List.of("1-request", "2-response", "4-palette", "5-run-all", "7-settings", "8-light")) {
            assertTrue(Files.isRegularFile(shots.resolve(shot + ".png")), shot);
        }
    }
}
