package app.arana.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import app.arana.doc.RequestForm.Header;
import atlantafx.base.theme.Styles;
import org.jspecify.annotations.Nullable;
import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.material2.Material2AL;

import static app.arana.i18n.Catalog.tr;

/**
 * Editable name/value rows with a blank row at the bottom that becomes real as you type. Enter moves to the next
 * field. Removing a row and switching one on or off are commands (the window registers them; the row's own
 * button calls the same {@link #remove}), so they work from the keyboard and the palette.
 *
 * <p>At most {@value #MAX_ROWS} rows are built (PERF-08); a request with more is edited in the Source tab.
 */
public class KeyValueEditor extends ScrollPane {

    /** The most rows built; past it the rest are listed as a count and edited in Source. */
    static final int MAX_ROWS = 100;

    private final VBox rows = new VBox(4);
    private final String keyPrompt;
    private final String valuePrompt;
    private final boolean toggles;
    private String removeName = tr("kv.remove");
    private String toggleName = tr("kv.toggle");
    private String sourceName = tr("kv.sourceTab");
    private List<Header> items = new ArrayList<>();
    private Runnable onChange = () -> {};
    private Consumer<Header> onRemoved = h -> {};
    private Runnable onBeforeRemove = () -> {};

    public KeyValueEditor(String keyPrompt, String valuePrompt, boolean toggles) {
        this.keyPrompt = keyPrompt;
        this.valuePrompt = valuePrompt;
        this.toggles = toggles;
        rows.setPadding(new Insets(10));
        setContent(rows);
        setFitToWidth(true);
        getStyleClass().addAll("kv-editor", atlantafx.base.theme.Tweaks.EDGE_TO_EDGE);
    }

    /**
     * Names the rows' remove button and on/off box for tooltips and screen readers (TBAR-01, TBAR-03), and the
     * Source tab the overflow note points to: each a command's title and chord, read from the registry.
     */
    public void setNames(String removeName, String toggleName, String sourceName) {
        this.removeName = removeName;
        this.toggleName = toggleName;
        this.sourceName = sourceName;
    }

    public void setOnChange(Runnable onChange) {
        this.onChange = onChange;
    }

    /** Called before a row is removed, while the list still holds it. */
    public void setOnBeforeRemove(Runnable onBeforeRemove) {
        this.onBeforeRemove = onBeforeRemove;
    }

    /** Called after a row was removed (the change handler has run), with the row's header. */
    public void setOnRemoved(Consumer<Header> onRemoved) {
        this.onRemoved = onRemoved;
    }

    /** Binds the editor to a live list; edits change the list in place, then call the change handler. */
    public void setItems(List<Header> items) {
        this.items = items;
        rows.getChildren().clear();
        int shown = Math.min(items.size(), MAX_ROWS);
        for (int i = 0; i < shown; i++) {
            rows.getChildren().add(row(items.get(i), false));
        }
        if (items.size() > MAX_ROWS) {
            var more = new Label(tr("kv.more", items.size() - MAX_ROWS, sourceName));
            more.getStyleClass().addAll(Styles.TEXT_MUTED, Styles.TEXT_SMALL);
            rows.getChildren().add(more);
        } else {
            rows.getChildren().add(row(new Header(), true));
        }
    }

    /** Focuses the first field (for the tab shortcuts). */
    public void focusFirst() {
        if (!rows.getChildren().isEmpty() && rows.getChildren().getFirst() instanceof HBox row) {
            row.getChildren().stream()
                    .filter(n -> n instanceof TextField)
                    .findFirst()
                    .ifPresent(Node::requestFocus);
        }
    }

    /** The real row (not the blank one) that holds the keyboard focus, or null. */
    private @Nullable HBox focusedRow() {
        Node focus = getScene() == null ? null : getScene().getFocusOwner();
        for (Node n = focus; n != null; n = n.getParent()) {
            if (n instanceof HBox row
                    && row.getParent() == rows
                    && row.getUserData() instanceof Header h
                    && items.contains(h)) {
                return row;
            }
        }
        return null;
    }

    /** Whether a real row has the focus: the remove and on/off commands act on it. */
    public boolean hasFocusedRow() {
        return focusedRow() != null;
    }

    /** Removes the row that has the focus (the remove command). */
    public void removeFocused() {
        HBox row = focusedRow();
        if (row != null) {
            remove(row);
        }
    }

    /** Switches the focused row on or off (the on/off command). */
    public void toggleFocused() {
        HBox row = focusedRow();
        if (row != null && toggles && row.getChildren().getFirst() instanceof CheckBox enabled) {
            enabled.setSelected(!enabled.isSelected());
        }
    }

    /** Removes {@code row}: what the remove command and the row's own button both do. */
    private void remove(HBox row) {
        if (!(row.getUserData() instanceof Header h) || !items.contains(h)) {
            return;
        }
        onBeforeRemove.run();
        int at = rows.getChildren().indexOf(row);
        items.remove(h);
        rows.getChildren().remove(row);
        onChange.run();
        onRemoved.accept(h);
        if (!rows.getChildren().isEmpty()
                && rows.getChildren().get(Math.min(at, rows.getChildren().size() - 1)) instanceof HBox next) {
            next.getChildren().get(1).requestFocus();
        }
    }

    private HBox row(Header h, boolean placeholder) {
        var enabled = new CheckBox();
        enabled.setSelected(h.enabled);
        Icons.name(enabled, toggleName);
        enabled.setVisible(toggles);
        enabled.setManaged(toggles);
        enabled.setFocusTraversable(false);

        var key = new TextField(h.name);
        key.setPromptText(keyPrompt);
        key.setAccessibleText(tr(toggles ? "kv.headerName" : "kv.paramName")); // the prompt goes once typed in (ACC-01)
        key.getStyleClass().add("mono");
        HBox.setHgrow(key, Priority.ALWAYS);
        key.setPrefWidth(180);

        var value = new TextField(h.value);
        value.setPromptText(valuePrompt);
        value.setAccessibleText(tr(toggles ? "kv.headerValue" : "kv.paramValue"));
        value.getStyleClass().add("mono");
        HBox.setHgrow(value, Priority.ALWAYS);
        value.setPrefWidth(320);

        var delete = new Button(null, new FontIcon(Material2AL.CLOSE));
        delete.getStyleClass().addAll(Styles.BUTTON_ICON, Styles.FLAT, Styles.SMALL);
        Icons.name(delete, removeName);
        delete.setFocusTraversable(false);

        var row = new HBox(6, enabled, key, value, delete);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setUserData(h);

        boolean[] isPlaceholder = {placeholder};
        Runnable promote = () -> {
            if (isPlaceholder[0]) {
                isPlaceholder[0] = false;
                items.add(h);
                enabled.setDisable(false);
                delete.setVisible(true);
                if (items.size() < MAX_ROWS) {
                    rows.getChildren().add(row(new Header(), true));
                }
            }
        };
        enabled.setDisable(placeholder);
        delete.setVisible(!placeholder);
        row.setOpacity(h.enabled ? 1 : 0.5);

        enabled.selectedProperty().addListener((obs, o, n) -> {
            h.enabled = n;
            row.setOpacity(n ? 1 : 0.5);
            onChange.run();
        });
        key.textProperty().addListener((obs, o, n) -> {
            h.name = n;
            promote.run();
            onChange.run();
        });
        value.textProperty().addListener((obs, o, n) -> {
            h.value = n;
            promote.run();
            onChange.run();
        });
        delete.setOnAction(e -> remove(row));

        for (TextField f : List.of(key, value)) {
            f.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
                if (e.getCode() == KeyCode.ENTER && !e.isControlDown() && !e.isAltDown()) {
                    if (f == key) {
                        value.requestFocus();
                    } else {
                        int at = rows.getChildren().indexOf(row);
                        if (at + 1 < rows.getChildren().size()
                                && rows.getChildren().get(at + 1) instanceof HBox next) {
                            next.getChildren().get(1).requestFocus();
                        }
                    }
                    e.consume();
                }
            });
        }
        return row;
    }
}
