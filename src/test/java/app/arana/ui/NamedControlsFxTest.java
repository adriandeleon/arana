package app.arana.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Cell;
import javafx.scene.control.Control;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.SeparatorMenuItem;
import javafx.stage.Stage;
import javafx.stage.Window;

import app.arana.run.AppState;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * ACC-01: every control a person can reach with Tab or the mouse has a name a screen reader can say: its text, a label
 * pointing at it, or its accessible text. Opens the main window with a request and its response, each request and
 * response tab, the find bars, the palette, the Message Log, Settings (every page), About, the Pauta window, the Debug
 * Log and Report a Problem, and fails on each control that reads as nothing; every menu row too.
 */
@Tag("fx")
class NamedControlsFxTest {

    /** Containers and decorations, not controls a person names: each part inside them is checked on its own. */
    private static final Set<Class<?>> NOT_A_CONTROL = Set.of(
            Label.class,
            ScrollBar.class,
            ScrollPane.class,
            Separator.class,
            javafx.scene.control.ToolBar.class,
            javafx.scene.control.SplitPane.class,
            javafx.scene.control.ButtonBar.class,
            javafx.scene.control.TabPane.class, // each tab reads as its own title
            javafx.scene.control.MenuBar.class, // each menu reads as its own title
            javafx.scene.control.ProgressBar.class,
            javafx.scene.control.TableRow.class); // a table row reads as its cells, which are checked

    private static MainWindow window;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.boot();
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
    void everyControlInEveryWindowHasAName(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("a.http"), """
                ### One
                POST {{base_url}}/items
                Content-Type: application/json
                X-Trace: 1

                {"name": "alpha"}
                """);
        window = FxTestSupport.call(() -> {
            var state = new AppState();
            state.shareHistoryWithEditora = false;
            var w = new MainWindow(new Stage(), state);
            w.show();
            w.openFolder(dir);
            return w;
        });
        Commands commands = FxTestSupport.call(window::commands);
        waitUntil(() -> commands.byId("request.send").orElseThrow().isEnabled());
        // A send with no base_url fails at once, with no network: the response pane then shows a result.
        FxTestSupport.run(() -> commands.run("request.send"));
        waitUntil(() -> window.responsePane().isShowingResult());

        List<String> unnamed = new ArrayList<>();
        Stage main =
                FxTestSupport.call(() -> (Stage) window.requestPane().getScene().getWindow());
        for (String tab : List.of("params", "headers", "body", "auth", "options", "scripts", "source")) {
            FxTestSupport.run(() -> commands.run("request.tab." + tab));
            sweep(main, "request " + tab, unnamed);
        }
        for (String tab : List.of("body", "headers", "tests", "request", "notes")) {
            FxTestSupport.run(() -> commands.run("response.tab." + tab));
            sweep(main, "response " + tab, unnamed);
        }
        // The find bars, open.
        FxTestSupport.run(() -> commands.run("request.tab.source"));
        FxTestSupport.run(() -> commands.run("find.show"));
        sweep(main, "find bar", unnamed);
        FxTestSupport.run(() -> window.requestPane().sourceFind().close());

        FxTestSupport.run(() -> commands.run("palette.show"));
        sweep(main, "palette", unnamed);
        FxTestSupport.run(() -> main.getScene()
                .getFocusOwner()
                .fireEvent(new javafx.scene.input.KeyEvent(
                        javafx.scene.input.KeyEvent.KEY_PRESSED,
                        "",
                        "",
                        javafx.scene.input.KeyCode.ESCAPE,
                        false,
                        false,
                        false,
                        false)));

        FxTestSupport.run(() -> commands.run("view.messageLog"));
        sweep(main, "message log", unnamed);
        FxTestSupport.run(() -> window.messageLogView().filter().fireEvent(esc()));

        // Settings, page by page.
        FxTestSupport.run(() -> commands.run("settings.open"));
        SettingsWindow settings = FxTestSupport.call(window::settingsWindow);
        for (SettingsWindow.Page page : SettingsWindow.Page.values()) {
            FxTestSupport.run(() -> settings.sidebar().getSelectionModel().select(page));
            sweep(settings.stage(), "settings " + page, unnamed);
        }
        FxTestSupport.run(() -> settings.stage().close());

        // The other windows and dialogs, each opened by its command; non-modal ones stay open while swept.
        for (String id : List.of("help.debugLog", "help.about", "help.pauta", "help.reportProblem")) {
            FxTestSupport.run(() -> javafx.application.Platform.runLater(() -> commands.run(id)));
            Window opened = waitForWindow(main);
            sweep(opened, id, unnamed);
            FxTestSupport.run(opened::hide);
        }

        // Every menu row, in the menu bar and its submenus.
        MenuBar bar =
                FxTestSupport.call(() -> (MenuBar) main.getScene().getRoot().lookup(".app-menu-bar"));
        for (Menu menu : FxTestSupport.call(() -> List.copyOf(bar.getMenus()))) {
            rows(menu, menu.getText(), unnamed);
        }

        assertEquals(List.of(), unnamed, "controls a screen reader can't name");
    }

    private static javafx.scene.input.KeyEvent esc() {
        return new javafx.scene.input.KeyEvent(
                javafx.scene.input.KeyEvent.KEY_PRESSED,
                "",
                "",
                javafx.scene.input.KeyCode.ESCAPE,
                false,
                false,
                false,
                false);
    }

    private static void rows(Menu menu, String where, List<String> unnamed) throws Exception {
        for (MenuItem item : FxTestSupport.call(() -> List.copyOf(menu.getItems()))) {
            if (item instanceof SeparatorMenuItem) {
                continue;
            }
            if (item instanceof Menu sub) {
                rows(sub, where + " › " + sub.getText(), unnamed);
                continue;
            }
            String name = FxTestSupport.call(() ->
                    item instanceof CustomMenuItem custom ? custom.getContent().getAccessibleText() : item.getText());
            if (!has(name)) {
                unnamed.add(where + ": menu row " + item.getUserData());
            }
        }
    }

    private static void sweep(Window window, String where, List<String> unnamed) throws Exception {
        FxTestSupport.run(() -> {
            Parent root = window.getScene().getRoot();
            root.applyCss();
            root.layout();
            walk(root, labelled(root), unnamed, where);
        });
    }

    private static Window waitForWindow(Window main) throws Exception {
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < until) {
            Window found = FxTestSupport.call(() -> Window.getWindows().stream()
                    .filter(w -> w != main && w.isShowing() && w instanceof Stage)
                    .findFirst()
                    .orElse(null));
            if (found != null) {
                return found;
            }
            Thread.sleep(20);
        }
        throw new AssertionError("the window never opened");
    }

    private static void waitUntil(java.util.concurrent.Callable<Boolean> condition) throws Exception {
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!FxTestSupport.call(condition)) {
            if (System.nanoTime() > until) {
                throw new AssertionError("timed out");
            }
            Thread.sleep(20);
        }
    }

    private static Set<Node> labelled(Parent root) {
        Set<Node> named = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Node node : root.lookupAll(".label")) {
            if (node instanceof Label label && label.getLabelFor() != null) {
                named.add(label.getLabelFor());
            }
        }
        return named;
    }

    private static void walk(Node node, Set<Node> labelled, List<String> unnamed, String where) {
        if (!node.isVisible()) {
            return;
        }
        if (node instanceof Control control
                && NOT_A_CONTROL.stream().noneMatch(c -> c.isInstance(control))
                && !control.isDisabled()
                && !named(control, labelled)) {
            // One line per control, wherever it was first met.
            String found = describe(control);
            if (unnamed.stream().noneMatch(u -> u.endsWith(": " + found))) {
                unnamed.add(where + ": " + found);
            }
        }
        // A combo box's and a spinner's own parts (a popup's list, an editor) are their skin's: the box carries the
        // name.
        if (node instanceof Parent parent
                && !(node instanceof javafx.scene.control.ComboBoxBase<?>)
                && !(node instanceof javafx.scene.control.Spinner<?>)) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                walk(child, labelled, unnamed, where);
            }
        }
    }

    private static boolean named(Control control, Set<Node> labelled) {
        if (has(control.getAccessibleText()) || labelled.contains(control)) {
            return true;
        }
        if (control instanceof Labeled labeled && has(labeled.getText())) {
            return true;
        }
        if (control instanceof Cell<?> cell) {
            // An empty cell is no row; a filled one reads its text or its graphic's.
            if (cell.isEmpty()) {
                return true;
            }
            Node graphic = cell.getGraphic();
            return graphic != null && has(graphic.getAccessibleText());
        }
        return false;
    }

    private static boolean has(String text) {
        return text != null && !text.isBlank();
    }

    private static String describe(Control control) {
        var path = new StringBuilder();
        for (Parent p = control.getParent(); p != null && path.length() < 160; p = p.getParent()) {
            if (!p.getStyleClass().isEmpty()) {
                path.append(" < ").append(p.getStyleClass());
            }
        }
        return control.getClass().getSimpleName() + " " + control.getStyleClass() + path;
    }
}
