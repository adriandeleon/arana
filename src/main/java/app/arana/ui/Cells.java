package app.arana.ui;

import javafx.scene.Node;
import javafx.scene.control.Cell;

import org.jspecify.annotations.Nullable;

/**
 * Showing what a list or tree row built in {@code updateItem}, drawn on the pulse that built it.
 *
 * <p>Selecting a cell makes JavaFX call its {@code updateItem} again from {@code Cell.layoutChildren}
 * (JDK-8145588): in the layout pass, after that pulse's CSS. Labels made there have no skin yet, so the newly
 * selected row draws its highlight and no text until another pulse styles them; on an idle window that is the
 * caret's next blink, half a second later, and a snapshot never sees them. {@code VirtualFlow} styles the cells it
 * fills itself; this does the same for the rebuild a selection asks for.
 */
final class Cells {

    private Cells() {}

    /** Shows {@code graphic} (and no text) in {@code cell}, styled now if the cell is in a scene. */
    static void show(Cell<?> cell, @Nullable Node graphic) {
        cell.setText(null);
        cell.setGraphic(graphic);
        styleNow(cell);
    }

    /** Applies CSS to {@code cell} and what it shows now, for a row whose content changed outside the CSS pass. */
    static void styleNow(Cell<?> cell) {
        if (cell.getScene() != null) {
            cell.applyCss();
        }
    }
}
