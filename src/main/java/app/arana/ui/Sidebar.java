package app.arana.ui;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import app.arana.doc.HttpDocument;
import app.arana.doc.Sections;
import app.arana.doc.Workspace;
import atlantafx.base.theme.Styles;
import atlantafx.base.theme.Tweaks;
import com.editora.http.HttpLayout;
import org.jspecify.annotations.Nullable;
import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.material2.Material2AL;

import static app.arana.i18n.Catalog.tr;

/** The workspace's files and their requests. Arrows move, Enter opens, Space sends, F2 renames, Delete deletes. */
public final class Sidebar extends VBox {

    /** A row: a file, or one of its requests. */
    public record Entry(HttpDocument doc, int index) {
        boolean isFile() {
            return index < 0;
        }
    }

    private final TreeView<Entry> tree = new TreeView<>();
    private final Label header = new Label();
    private @Nullable Workspace workspace;
    private BiConsumer<HttpDocument, Integer> onOpen = (d, i) -> {};
    private Runnable onSend = () -> {};
    private Runnable onRename = () -> {};
    private Runnable onDelete = () -> {};
    private boolean selecting;

    public Sidebar() {
        getStyleClass().add("sidebar");
        header.getStyleClass().addAll(Styles.TEXT_CAPTION, Styles.TEXT_MUTED, "sidebar-header");
        header.setPadding(new Insets(12, 12, 6, 14));
        tree.setShowRoot(false);
        tree.getStyleClass().addAll(Styles.DENSE, Tweaks.EDGE_TO_EDGE, "request-tree");
        tree.setCellFactory(tv -> new Cell());
        tree.setAccessibleText(tr("sidebar.name"));
        VBox.setVgrow(tree, Priority.ALWAYS);
        getChildren().addAll(header, tree);

        tree.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> {
            if (!selecting && n != null && !n.getValue().isFile()) {
                onOpen.accept(n.getValue().doc(), n.getValue().index());
            }
        });
        tree.setOnKeyPressed(e -> {
            TreeItem<Entry> item = tree.getSelectionModel().getSelectedItem();
            if (item == null) {
                return;
            }
            boolean request = !item.getValue().isFile();
            switch (e.getCode()) {
                case ENTER -> {
                    if (request) {
                        onOpen.accept(item.getValue().doc(), item.getValue().index());
                        e.consume();
                    }
                }
                case SPACE -> {
                    if (request) {
                        onSend.run();
                        e.consume();
                    }
                }
                case F2 -> {
                    if (request) {
                        onRename.run();
                        e.consume();
                    }
                }
                case DELETE -> {
                    if (request) {
                        onDelete.run();
                        e.consume();
                    }
                }
                default -> {}
            }
            if (e.getCode() == KeyCode.LEFT && request) {
                tree.getSelectionModel().select(item.getParent());
                e.consume();
            }
        });
    }

    public void setOnOpen(BiConsumer<HttpDocument, Integer> onOpen) {
        this.onOpen = onOpen;
    }

    public void setOnSend(Runnable r) {
        onSend = r;
    }

    public void setOnRename(Runnable r) {
        onRename = r;
    }

    public void setOnDelete(Runnable r) {
        onDelete = r;
    }

    public void focus() {
        tree.requestFocus();
    }

    public void setWorkspace(@Nullable Workspace ws) {
        this.workspace = ws;
        requestRefresh();
    }

    private boolean refreshPending;
    private @Nullable Entry pendingReveal;

    /** Refreshes on the next pass (once, however often asked) and then selects request {@code index} of {@code doc}. */
    public void reveal(HttpDocument doc, int index) {
        pendingReveal = new Entry(doc, index);
        requestRefresh();
    }

    /**
     * Asks for one {@link #refresh} on the next pass of the FX thread; asks that come while one is queued add
     * nothing, so a burst of changes rebuilds the tree once (PERF-06).
     */
    public void requestRefresh() {
        if (refreshPending) {
            return;
        }
        refreshPending = true;
        javafx.application.Platform.runLater(() -> {
            refreshPending = false;
            refresh();
            if (pendingReveal != null) {
                Entry e = pendingReveal;
                pendingReveal = null;
                select(e.doc(), e.index());
            }
        });
    }

    /**
     * Redraws the visible rows only, for a change that leaves the tree's shape as it is (a file saved: its unsaved
     * mark goes). No row is rebuilt (PERF-08).
     */
    public void refreshMarks() {
        tree.refresh();
    }

    /** Rebuilds the rows, keeping expanded files and the selection. */
    public void refresh() {
        Set<String> collapsed = new HashSet<>();
        if (tree.getRoot() != null) {
            for (TreeItem<Entry> f : tree.getRoot().getChildren()) {
                if (!f.isExpanded()) {
                    collapsed.add(f.getValue().doc().path().toString());
                }
            }
        }
        Entry selected = tree.getSelectionModel().getSelectedItem() == null
                ? null
                : tree.getSelectionModel().getSelectedItem().getValue();
        var root = new TreeItem<Entry>();
        if (workspace != null) {
            header.setText(workspace.name().toUpperCase());
            for (HttpDocument doc : workspace.documents()) {
                var file = new TreeItem<>(new Entry(doc, -1));
                file.setExpanded(!collapsed.contains(doc.path().toString()));
                List<HttpLayout.Layout> requests = doc.requests();
                for (int i = 0; i < requests.size(); i++) {
                    file.getChildren().add(new TreeItem<>(new Entry(doc, i)));
                }
                root.getChildren().add(file);
            }
        } else {
            header.setText(tr("sidebar.noFolder"));
        }
        selecting = true;
        try {
            tree.setRoot(root);
            if (selected != null) {
                select(selected.doc(), selected.index());
            }
        } finally {
            selecting = false;
        }
    }

    /** Selects a row without opening it again. */
    public void select(HttpDocument doc, int index) {
        if (tree.getRoot() == null) {
            return;
        }
        boolean was = selecting;
        selecting = true;
        try {
            for (TreeItem<Entry> f : tree.getRoot().getChildren()) {
                if (f.getValue().doc() == doc) {
                    TreeItem<Entry> target =
                            index < 0 || index >= f.getChildren().size()
                                    ? f
                                    : f.getChildren().get(index);
                    f.setExpanded(true);
                    tree.getSelectionModel().select(target);
                    int row = tree.getRow(target);
                    if (row >= 0) {
                        tree.scrollTo(Math.max(0, row - 5));
                    }
                    return;
                }
            }
        } finally {
            selecting = was;
        }
    }

    private final class Cell extends TreeCell<Entry> {
        @Override
        protected void updateItem(Entry entry, boolean empty) {
            super.updateItem(entry, empty);
            setText(null);
            if (empty || entry == null) {
                setGraphic(null);
                return;
            }
            if (entry.isFile()) {
                var icon = new FontIcon(Material2AL.DESCRIPTION);
                icon.getStyleClass().add("file-icon");
                String name = workspace == null ? entry.doc().fileName() : workspace.relative(entry.doc());
                var label = new Label(name);
                label.getStyleClass().add("file-label");
                var dirty = new Label(entry.doc().isDirty() ? "●" : "");
                dirty.getStyleClass().add("dirty-mark");
                var row = new HBox(6, icon, label, dirty);
                row.setAlignment(Pos.CENTER_LEFT);
                row.setAccessibleText(entry.doc().isDirty() ? tr("sidebar.unsaved", name) : name); // ACC-01
                Cells.show(this, row);
            } else {
                HttpLayout.Layout l = entry.doc().request(entry.index());
                if (l == null) {
                    setGraphic(null);
                    return;
                }
                var badge = Methods.badge(l.request().method());
                var title = new Label(Sections.title(l));
                title.setMinWidth(0);
                var spacer = new Region();
                HBox.setHgrow(spacer, Priority.ALWAYS);
                var row = new HBox(8, badge, title, spacer);
                row.setAlignment(Pos.CENTER_LEFT);
                row.setAccessibleText(l.request().method() + " " + title.getText()); // ACC-01
                Cells.show(this, row);
            }
        }
    }
}
