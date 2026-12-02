package app.arana.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import javafx.scene.Node;
import javafx.stage.Stage;
import javafx.stage.Window;

import app.arana.run.AppState;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The window between sessions and around its content: its title, the sidebar, and the text zoom. */
@Tag("fx")
class SessionFxTest {

    private static Stage stage;
    private static MainWindow window;
    private static AppState state;
    private static Path dir;

    @BeforeAll
    static void open() throws Exception {
        FxTestSupport.boot();
        dir = Files.createTempDirectory("arana-session");
        Files.writeString(
                dir.resolve("a.http"), "### One\nGET http://127.0.0.1:9/one\n\n### Two\nGET http://127.0.0.1:9/two\n");
        FxTestSupport.run(() -> {
            state = new AppState();
            state.shareHistoryWithEditora = false;
            stage = new Stage();
            window = new MainWindow(stage, state);
            window.show();
            window.openFolder(dir);
        });
        FxTestSupport.waitFor(() -> window.workspaceHas(dir.resolve("a.http")), "the folder");
        FxTestSupport.run(() -> window.openRequest(dir.resolve("a.http"), 0));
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

    /** TABS-10: the title names the open file, its folder and the app, with ● while the file has unsaved edits. */
    @Test
    void theTitleNamesTheFileTheFolderAndTheApp() throws Exception {
        String folder = dir.getFileName().toString();
        FxTestSupport.waitFor(() -> stage.getTitle().equals("a.http — " + folder + " — Arana"), "the title");
        FxTestSupport.run(
                () -> window.requestPane().shownDocument().replaceLines(1, 2, List.of("GET http://127.0.0.1:9/x")));
        FxTestSupport.waitFor(() -> stage.getTitle().startsWith("● a.http"), "the unsaved mark");
        FxTestSupport.waitFor(() -> stage.getTitle().equals("a.http — " + folder + " — Arana"), "saved again");
    }

    /** TABS-19, TABS-15: hiding the sidebar while it has the keys gives them back to the content, and it is kept. */
    @Test
    void hidingTheSidebarGivesTheKeysBack() throws Exception {
        FxTestSupport.run(() -> window.commands().run("request.focusUrl"));
        Node content = FxTestSupport.call(() -> stage.getScene().getFocusOwner());
        FxTestSupport.run(() -> window.commands().run("view.focusSidebar"));
        assertFalse(FxTestSupport.call(() -> stage.getScene().getFocusOwner() == content));
        FxTestSupport.run(() -> window.commands().run("tool.sidebar"));
        assertTrue(FxTestSupport.call(() -> stage.getScene().getFocusOwner() == content), "back where it was");
        assertFalse(FxTestSupport.call(() -> state.sidebarVisible), "remembered for the next launch");
        FxTestSupport.run(() -> window.commands().run("tool.sidebar"));
        assertTrue(FxTestSupport.call(() -> state.sidebarVisible));
    }

    /** WIN-09: the text zooms in, out and back from the keyboard's commands, and the size is kept. */
    @Test
    void theTextZoomsAndComesBack() throws Exception {
        FxTestSupport.run(() -> window.commands().run("view.textZoomIn"));
        assertEquals(AppState.DEFAULT_CODE_FONT + 1, FxTestSupport.call(() -> state.codeFontSize));
        FxTestSupport.run(() -> window.commands().run("view.textZoomOut"));
        FxTestSupport.run(() -> window.commands().run("view.textZoomOut"));
        assertEquals(AppState.DEFAULT_CODE_FONT - 1, FxTestSupport.call(() -> state.codeFontSize));
        FxTestSupport.run(() -> window.commands().run("view.textZoomReset"));
        assertEquals(AppState.DEFAULT_CODE_FONT, FxTestSupport.call(() -> state.codeFontSize));
        assertFalse(FxTestSupport.call(
                () -> window.commands().byId("view.textZoomReset").orElseThrow().isEnabled()));
        FxTestSupport.run(() -> state.codeFontSize = AppState.MAX_CODE_FONT);
        assertFalse(FxTestSupport.call(
                () -> window.commands().byId("view.textZoomIn").orElseThrow().isEnabled()));
        FxTestSupport.run(() -> window.commands().run("view.textZoomReset"));
    }

    /** ACC-06: the keys move from the request to the response, to the sidebar, and back round. */
    @Test
    void theKeysMoveFromAreaToArea() throws Exception {
        FxTestSupport.run(() -> window.commands().run("request.focusUrl"));
        FxTestSupport.run(() -> window.commands().run("view.nextArea"));
        assertTrue(FxTestSupport.call(() -> inside(window.responsePane())), "the response");
        FxTestSupport.run(() -> window.commands().run("view.nextArea"));
        assertTrue(
                FxTestSupport.call(() -> !inside(window.responsePane()) && !inside(window.requestPane())),
                "the sidebar");
        FxTestSupport.run(() -> window.commands().run("view.previousArea"));
        assertTrue(FxTestSupport.call(() -> inside(window.responsePane())), "back to the response");
    }

    private static boolean inside(javafx.scene.Node area) {
        for (Node n = stage.getScene().getFocusOwner(); n != null; n = n.getParent()) {
            if (n == area) {
                return true;
            }
        }
        return false;
    }

    /** ACC-02: the request's title and the status bar's message do for a screen reader what a click does. */
    @Test
    void whatAClickDoesAScreenReaderCanDo() throws Exception {
        javafx.scene.control.Label title = FxTestSupport.call(
                () -> (javafx.scene.control.Label) stage.getScene().lookup(".request-title"));
        assertEquals(javafx.scene.AccessibleRole.BUTTON, FxTestSupport.call(title::getAccessibleRole));
        FxTestSupport.run(() -> title.executeAccessibleAction(javafx.scene.AccessibleAction.FIRE));
        assertFalse(FxTestSupport.call(title::isVisible), "the rename field takes its place");
        FxTestSupport.run(() -> stage.getScene().getRoot().requestFocus()); // leaving the field ends the rename
        javafx.scene.control.Label echo = FxTestSupport.call(
                () -> (javafx.scene.control.Label) stage.getScene().lookup(".echo-area"));
        assertEquals(javafx.scene.AccessibleRole.BUTTON, FxTestSupport.call(echo::getAccessibleRole));
        FxTestSupport.run(() -> echo.executeAccessibleAction(javafx.scene.AccessibleAction.FIRE));
        assertTrue(FxTestSupport.call(() -> window.messageLogView().isShowing()), "the Message Log opens");
        FxTestSupport.run(() -> stage.getScene()
                .getRoot()
                .fireEvent(new javafx.scene.input.KeyEvent(
                        javafx.scene.input.KeyEvent.KEY_PRESSED,
                        "",
                        "",
                        javafx.scene.input.KeyCode.ESCAPE,
                        false,
                        false,
                        false,
                        false)));
    }
}
