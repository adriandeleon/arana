package app.arana.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

import org.jspecify.annotations.Nullable;

import static app.arana.i18n.Catalog.tr;

/**
 * In-scene cards (the Message Log) in the window's root {@code StackPane}, over a faint backdrop. Not a
 * {@code javafx.stage.Popup}: on Windows a popup does not reliably take the keyboard. Esc or a click on the backdrop
 * closes the card and gives the focus back to where it was (MLOG-03).
 */
final class OverlayHost {

    private final StackPane root;
    /** A click on it closes the card, so a screen reader hears a button that does the same (ACC-02). */
    private final Region backdrop = new Region() {
        @Override
        public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
            if (action == AccessibleAction.FIRE) {
                hide();
            } else {
                super.executeAccessibleAction(action, parameters);
            }
        }
    };

    private @Nullable Node card;
    private @Nullable Node returnFocus;

    OverlayHost(StackPane root) {
        this.root = root;
        backdrop.getStyleClass().add("overlay-backdrop");
        backdrop.setAccessibleRole(AccessibleRole.BUTTON);
        backdrop.setAccessibleText(tr("button.close"));
        backdrop.setOnMouseClicked(e -> hide());
        root.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (isShowing() && e.getCode() == KeyCode.ESCAPE) {
                hide();
                e.consume();
            }
        });
    }

    boolean isShowing() {
        return card != null;
    }

    /** Shows {@code node} over the backdrop, replacing any card already open. */
    void show(Node node, Pos position, Insets margin) {
        hide();
        Scene scene = root.getScene();
        returnFocus = scene == null ? null : scene.getFocusOwner();
        card = node;
        StackPane.setAlignment(node, position);
        StackPane.setMargin(node, margin);
        root.getChildren().addAll(backdrop, node);
    }

    /** Closes the card and gives the focus back. */
    void hide() {
        Node open = card;
        if (open == null) {
            return;
        }
        card = null;
        root.getChildren().removeAll(backdrop, open);
        Node focus = returnFocus;
        returnFocus = null;
        if (focus != null) {
            focus.requestFocus();
        }
    }
}
