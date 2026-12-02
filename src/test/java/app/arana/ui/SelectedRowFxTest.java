package app.arana.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.IndexedCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TreeView;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Text;
import javafx.stage.Stage;

import app.arana.doc.Workspace;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A row that has just been selected draws its text on the same pulse. Selecting a cell makes JavaFX call its
 * {@code updateItem} again during the layout pass (JDK-8145588), after that pulse's CSS; a row that builds new
 * labels there must style them at once, or they stay blank until another pulse comes (on an idle window, the
 * caret's next blink, half a second later; in a snapshot, never).
 */
@Tag("fx")
class SelectedRowFxTest {

    private Stage stage;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.boot();
    }

    @AfterEach
    void close() throws Exception {
        FxTestSupport.run(() -> {
            if (stage != null) {
                stage.close();
            }
        });
    }

    @Test
    void thePaletteRowSelectedDrawsItsTitleOnThatPulse() throws Exception {
        List<CommandPalette.Item> requests = List.of(
                new CommandPalette.Item("Request", "List users", "", "", "GET", () -> {}),
                new CommandPalette.Item("Request", "Create user", "", "", "POST", () -> {}),
                new CommandPalette.Item("Request", "Delete user", "", "", "DELETE", () -> {}));
        CommandPalette palette = FxTestSupport.call(() -> {
            var p = new CommandPalette(List::of, () -> requests, List::of);
            stage = new Stage();
            stage.setScene(new Scene(new StackPane(p), 800, 600));
            stage.show();
            p.show(CommandPalette.Mode.REQUESTS);
            return p;
        });
        FxTestSupport.waitFor(() -> !list(palette).getItems().isEmpty(), "the palette's rows");
        for (int row : List.of(0, 1, 2)) {
            String drawn = FxTestSupport.call(() -> {
                ListView<?> list = list(palette);
                list.getSelectionModel().select(row);
                pulse(palette.getScene());
                return selectedText(list);
            });
            String title = requests.get(row).title();
            assertTrue(drawn.contains(title), "row " + row + " shows \"" + title + "\" when selected, drew: " + drawn);
        }
    }

    @Test
    void theSidebarRowSelectedDrawsItsTitleOnThatPulse() throws Exception {
        Path dir = Files.createTempDirectory("arana-selected-row");
        Files.writeString(dir.resolve("a.http"), """
                ### Health check
                GET http://127.0.0.1:1/health

                ### Not found
                GET http://127.0.0.1:1/status/404
                """);
        var ws = new Workspace(dir);
        ws.scan();
        Sidebar sidebar = FxTestSupport.call(() -> {
            var s = new Sidebar();
            stage = new Stage();
            stage.setScene(new Scene(s, 300, 400));
            stage.show();
            s.setWorkspace(ws);
            return s;
        });
        FxTestSupport.waitFor(() -> tree(sidebar).getExpandedItemCount() == 3, "the sidebar's rows");
        for (var row : List.of(new int[] {1, 0}, new int[] {2, 1}, new int[] {1, 0})) {
            String title = row[1] == 0 ? "Health check" : "Not found";
            String drawn = FxTestSupport.call(() -> {
                TreeView<?> tree = tree(sidebar);
                tree.getSelectionModel().select(row[0]);
                pulse(sidebar.getScene());
                return selectedText(tree);
            });
            assertTrue(drawn.contains(title), "\"" + title + "\" shows when selected, drew: " + drawn);
        }
    }

    private static ListView<?> list(CommandPalette palette) {
        return (ListView<?>) palette.lookup(".palette-list");
    }

    private static TreeView<?> tree(Sidebar sidebar) {
        return (TreeView<?>) sidebar.lookup(".request-tree");
    }

    /** What one pulse does to a scene before it draws: the CSS pass, then the layout pass. */
    private static void pulse(Scene scene) {
        scene.getRoot().applyCss();
        scene.getRoot().layout();
    }

    /** The text the selected cell would draw now: every laid-out, visible text node under it. */
    private static String selectedText(Parent view) {
        Optional<Node> cell = view.lookupAll(".indexed-cell").stream()
                .filter(n -> n instanceof IndexedCell<?> c && c.isSelected() && !c.isEmpty() && c.isVisible())
                .findFirst();
        if (cell.isEmpty()) {
            return "(no selected cell)";
        }
        var texts = new ArrayList<String>();
        collect(cell.get(), texts);
        return String.join(" | ", texts);
    }

    private static void collect(Node node, List<String> into) {
        if (!node.isVisible()) {
            return;
        }
        if (node instanceof Text t
                && !t.getText().isBlank()
                && t.getLayoutBounds().getWidth() > 0) {
            into.add(t.getText());
        }
        if (node instanceof Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) {
                collect(child, into);
            }
        }
    }
}
