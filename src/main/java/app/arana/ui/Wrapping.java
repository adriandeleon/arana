package app.arana.ui;

import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Rows that wrap rather than cut (INTL-04): the layout has to hold in every language at 1024 px wide, and German,
 * today's longest, runs past what fits in English.
 */
final class Wrapping {

    private Wrapping() {}

    /**
     * A bar of buttons ending in a tip: the tip ends the bar while it fits there, and takes a line of its own under
     * the bar, wrapped, when it doesn't, rather than being cut or squeezed beside the buttons. {@code tip} is the
     * bar's last child; the returned box takes the bar's place in the layout.
     */
    static VBox tipAtEndOrBelow(HBox bar, Label tip) {
        tip.setWrapText(true);
        tip.setMinWidth(0);
        var box = new VBox(bar);
        Insets pad = bar.getPadding();
        VBox.setMargin(tip, new Insets(0, pad.getRight(), pad.getBottom(), pad.getLeft()));
        bar.widthProperty().addListener((obs, o, width) -> {
            double need = bar.snappedLeftInset() + bar.snappedRightInset() + tip.prefWidth(-1);
            for (Node n : bar.getChildren()) {
                if (n != tip) {
                    need += n.prefWidth(-1) + bar.getSpacing();
                }
            }
            boolean fits = need <= width.doubleValue();
            if (fits && tip.getParent() != bar) {
                box.getChildren().remove(tip);
                bar.getChildren().add(tip);
            } else if (!fits && tip.getParent() == bar) {
                bar.getChildren().remove(tip);
                box.getChildren().add(tip);
            }
        });
        return box;
    }

    /**
     * A table column's text cell that wraps: the row grows to the wrapped height, since the cell measures itself at
     * its column's width (a table row asks its cells for their height without a width).
     */
    static <S> void wrapCells(TableColumn<S, String> column) {
        column.setCellFactory(c -> new TableCell<>() {
            {
                setWrapText(true);
                setMinHeight(Region.USE_PREF_SIZE);
            }

            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty ? null : item);
            }

            @Override
            protected double computePrefHeight(double width) {
                TableColumn<S, String> col = getTableColumn();
                return super.computePrefHeight(width < 0 && col != null ? col.getWidth() : width);
            }
        });
    }
}
