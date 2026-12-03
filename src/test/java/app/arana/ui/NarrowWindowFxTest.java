package app.arana.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Labeled;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javafx.stage.Window;

import app.arana.i18n.Catalog;
import app.arana.run.AppState;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * INTL-04: at 1024 px wide, in German (today's longest), the rows wrap and nothing is cut: the sidebar's long request
 * titles, the response's status line, and Run All's title and addresses.
 */
@Tag("fx")
class NarrowWindowFxTest {

    private static final String LONG_TITLE =
            "Bestellungen eines Kunden mit allen Positionen, Versandadressen und Zahlungsarten abrufen";

    private static EchoServer server;
    private static Stage stage;
    private static MainWindow window;

    @BeforeAll
    static void open() throws Exception {
        FxTestSupport.boot();
        Catalog.init("de");
        server = new EchoServer();
        Path dir = Files.createTempDirectory("arana-narrow");
        String base = server.base();
        Files.writeString(dir.resolve("bestellungen-und-rechnungen-des-kunden.http"), """
                ### %1$s
                GET %2$s/items/kunden/12345/bestellungen?mitPositionen=true&mitVersandadressen=true&seite=1

                ### %1$s, zweite Seite
                GET %2$s/items/kunden/12345/bestellungen?mitPositionen=true&mitVersandadressen=true&seite=2
                """.formatted(LONG_TITLE, base));
        window = FxTestSupport.call(() -> {
            var state = new AppState();
            state.shareHistoryWithEditora = false;
            state.windowWidth = 1024;
            state.windowHeight = 720;
            stage = new Stage();
            var w = new MainWindow(stage, state);
            w.show();
            stage.setWidth(1024);
            stage.setHeight(720);
            w.openFolder(dir);
            return w;
        });
        FxTestSupport.waitFor(
                () -> window.commands().byId("request.send").orElseThrow().isEnabled(), "a request");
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
        Catalog.init("en");
    }

    @Test
    void theSidebarAndTheRequestsHeaderWrap() throws Exception {
        FxTestSupport.run(() -> window.commands().run("view.statusBar")); // a layout pass, nothing else
        FxTestSupport.run(() -> window.commands().run("view.statusBar"));
        assertEquals(List.of(), cut(stage, ".sidebar"));
        assertEquals(List.of(), cut(stage, ".request-pane"));
        FxTestSupport.run(() -> window.commands().run("request.tab.body")); // its tip moves under the bar
        assertEquals(List.of(), cut(stage, ".request-pane"));
    }

    @Test
    void theStatusLineAndRunAllWrap() throws Exception {
        FxTestSupport.run(() -> window.commands().run("request.send"));
        FxTestSupport.waitFor(
                () -> window.responsePane().shown() != null
                        && window.responsePane().shown().result().status() == 200,
                "the response");
        assertEquals(List.of(), cut(stage, ".response-pane"));
        FxTestSupport.run(() -> window.commands().run("request.runAll"));
        FxTestSupport.waitFor(() -> window.responsePane().isShowingRunAll(), "Run All's results");
        assertEquals(List.of(), cut(stage, ".response-pane"));
    }

    /** Every Settings page, the keyboard table's long command names among them. */
    @Test
    void everySettingsPageWraps() throws Exception {
        FxTestSupport.run(() -> window.commands().run("settings.open"));
        SettingsWindow settings = FxTestSupport.call(() -> window.settingsWindow());
        Stage in = FxTestSupport.call(settings::stage);
        try {
            for (SettingsWindow.Page page : SettingsWindow.Page.values()) {
                FxTestSupport.run(() -> settings.sidebar().getSelectionModel().select(page));
                assertEquals(List.of(), cut(in, ".settings-scroll"), page.name());
            }
        } finally {
            FxTestSupport.run(in::close);
        }
    }

    /** The Debug Log: the file it is kept in ends the row of buttons, or takes a line under them. */
    @Test
    void theDebugLogsPathWraps() throws Exception {
        FxTestSupport.run(() -> window.commands().run("help.debugLog"));
        Stage in = FxTestSupport.call(() -> Window.getWindows().stream()
                .filter(w -> w != stage && w instanceof Stage s && s.isShowing())
                .map(w -> (Stage) w)
                .findFirst()
                .orElseThrow());
        try {
            FxTestSupport.run(() -> in.setWidth(640));
            assertEquals(List.of(), cut(in, ".root"));
        } finally {
            FxTestSupport.run(in::close);
        }
    }

    /** The Doctor (DIAG-07): its long paths and fixes wrap, and its names and pills keep their width. */
    @Test
    void theDoctorsRowsWrap() throws Exception {
        FxTestSupport.run(() -> window.commands().run("help.doctor"));
        Stage doctor = FxTestSupport.call(() -> Window.getWindows().stream()
                .filter(w -> w != stage && w instanceof Stage)
                .map(w -> (Stage) w)
                .findFirst()
                .orElseThrow());
        FxTestSupport.waitFor(
                () -> doctor.getScene().getRoot().lookupAll(".status-pill").size() >= 5, "the Doctor's rows");
        try {
            assertEquals(List.of(), cut(doctor, ".dialog-pane"));
        } finally {
            FxTestSupport.run(doctor::close);
        }
    }

    /**
     * Every label shown under {@code selector} in {@code in} whose text is cut: drawn with an ellipsis, or running past the right
     * edge of the area that holds it.
     */
    private static List<String> cut(Stage in, String selector) throws Exception {
        return FxTestSupport.call(() -> {
            in.getScene().getRoot().applyCss();
            in.getScene().getRoot().layout();
            Node area = in.getScene().getRoot().lookup(selector);
            Bounds edge = area.localToScene(area.getLayoutBounds());
            List<String> found = new ArrayList<>();
            collect(area, edge, found);
            return found;
        });
    }

    private static void collect(Node node, Bounds edge, List<String> found) {
        if (!node.isVisible()
                || node.getStyleClass().contains("response-body") // a code area: it wraps as the Wrap setting says
                || node.getStyleClass().contains("tab-header-area")) { // tabs that don't fit go to its overflow menu
            return;
        }
        if (node instanceof Labeled l && l.getText() != null && !l.getText().isEmpty()) {
            String drawn = l.lookupAll(".text").stream()
                    .filter(Text.class::isInstance)
                    .map(t -> ((Text) t).getText())
                    .findFirst()
                    .orElse(l.getText());
            Bounds b = l.localToScene(l.getLayoutBounds());
            if (!drawn.replace("\n", " ")
                    .strip()
                    .equals(l.getText().replace("\n", " ").strip())) {
                found.add("ellipsis: " + l.getText() + " drawn as [" + drawn + "] "
                        + l.getClass().getSimpleName() + " " + l.getStyleClass() + " in "
                        + (l.getParent() == null ? "" : l.getParent().getStyleClass()));
            } else if (b.getMaxX() > edge.getMaxX() + 1) {
                found.add("past the edge by " + Math.round(b.getMaxX() - edge.getMaxX()) + " px: " + l.getText());
            }
        }
        if (node instanceof Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) {
                collect(child, edge, found);
            }
        }
    }
}
