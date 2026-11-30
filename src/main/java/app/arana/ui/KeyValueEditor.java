package app.arana.ui;

import app.arana.doc.RequestForm.Header;

import atlantafx.base.theme.Styles;

import java.util.ArrayList;
import java.util.List;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.material2.Material2AL;

/**
 * Editable name/value rows with a blank row at the bottom that becomes real as you type. Keyboard: Enter moves
 * to the next field, Ctrl+Space switches a row on or off, Ctrl+Delete removes it.
 */
public class KeyValueEditor extends ScrollPane {
    private final VBox rows = new VBox(4);
    private final String keyPrompt;
    private final String valuePrompt;
    private final boolean toggles;
    private List<Header> items = new ArrayList<>();
    private Runnable onChange = () -> {};

    public KeyValueEditor(String keyPrompt, String valuePrompt, boolean toggles) {
        this.keyPrompt = keyPrompt;
        this.valuePrompt = valuePrompt;
        this.toggles = toggles;
        rows.setPadding(new Insets(10));
        setContent(rows);
        setFitToWidth(true);
        getStyleClass().addAll("kv-editor", atlantafx.base.theme.Tweaks.EDGE_TO_EDGE);
    }

    public void setOnChange(Runnable onChange) {
        this.onChange = onChange;
    }

    /** Binds the editor to a live list; edits change the list in place, then call the change handler. */
    public void setItems(List<Header> items) {
        this.items = items;
        rows.getChildren().clear();
        items.forEach(h -> rows.getChildren().add(row(h, false)));
        rows.getChildren().add(row(new Header(), true));
    }

    /** Focuses the first field (for the tab shortcuts). */
    public void focusFirst() {
        if (!rows.getChildren().isEmpty() && rows.getChildren().getFirst() instanceof HBox row) {
            row.getChildren().stream().filter(n -> n instanceof TextField).findFirst().ifPresent(n -> n.requestFocus());
        }
    }

    private HBox row(Header h, boolean placeholder) {
        var enabled = new CheckBox();
        enabled.setSelected(h.enabled);
        enabled.setTooltip(new Tooltip("On or off (Ctrl+Space)"));
        enabled.setVisible(toggles);
        enabled.setManaged(toggles);
        enabled.setFocusTraversable(false);

        var key = new TextField(h.name);
        key.setPromptText(keyPrompt);
        key.getStyleClass().add("mono");
        HBox.setHgrow(key, Priority.ALWAYS);
        key.setPrefWidth(180);

        var value = new TextField(h.value);
        value.setPromptText(valuePrompt);
        value.getStyleClass().add("mono");
        HBox.setHgrow(value, Priority.ALWAYS);
        value.setPrefWidth(320);

        var delete = new Button(null, new FontIcon(Material2AL.CLOSE));
        delete.getStyleClass().addAll(Styles.BUTTON_ICON, Styles.FLAT, Styles.SMALL);
        delete.setTooltip(new Tooltip("Remove (Ctrl+Delete)"));
        delete.setFocusTraversable(false);

        var row = new HBox(6, enabled, key, value, delete);
        row.setAlignment(Pos.CENTER_LEFT);

        boolean[] isPlaceholder = {placeholder};
        Runnable promote = () -> {
            if (isPlaceholder[0]) {
                isPlaceholder[0] = false;
                items.add(h);
                enabled.setDisable(false);
                delete.setVisible(true);
                rows.getChildren().add(row(new Header(), true));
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
        Runnable remove = () -> {
            if (isPlaceholder[0]) {
                return;
            }
            int at = rows.getChildren().indexOf(row);
            items.remove(h);
            rows.getChildren().remove(row);
            onChange.run();
            if (rows.getChildren().get(Math.min(at, rows.getChildren().size() - 1)) instanceof HBox next) {
                next.getChildren().get(1).requestFocus();
            }
        };
        delete.setOnAction(e -> remove.run());

        for (TextField f : List.of(key, value)) {
            f.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
                if (e.getCode() == KeyCode.SPACE && e.isControlDown() && toggles && !isPlaceholder[0]) {
                    enabled.setSelected(!enabled.isSelected());
                    e.consume();
                } else if (e.getCode() == KeyCode.DELETE && e.isControlDown()) {
                    remove.run();
                    e.consume();
                } else if (e.getCode() == KeyCode.ENTER && !e.isControlDown() && !e.isAltDown()) {
                    if (f == key) {
                        value.requestFocus();
                    } else {
                        int at = rows.getChildren().indexOf(row);
                        if (at + 1 < rows.getChildren().size() && rows.getChildren().get(at + 1) instanceof HBox next) {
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
