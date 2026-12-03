package app.arana.ui;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.VPos;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import app.arana.run.Doctor;
import atlantafx.base.theme.Styles;

import static app.arana.i18n.Catalog.tr;

/**
 * The Doctor (DIAG-07): a row per thing Arana depends on outside itself, its status as a pill, what was found, and
 * for a problem what to do and a link to read more. The checks run off the FX thread; the window says it is checking
 * until they land.
 */
final class DoctorWindow {

    private final Dialog<Void> dialog = new Dialog<>();
    private final GridPane rows = new GridPane();
    private final Label checking = new Label(tr("doctor.checking"));
    private final Supplier<List<Doctor.Check>> checks;
    private final Consumer<String> openUrl;

    DoctorWindow(Supplier<List<Doctor.Check>> checks, Consumer<String> openUrl, Window owner) {
        this.checks = checks;
        this.openUrl = openUrl;
        Dialogs.styled(dialog, owner);
        dialog.setTitle(tr("doctor.title"));
        dialog.setResizable(true);
        rows.setHgap(12);
        rows.setVgap(10);
        rows.getStyleClass().add("doctor-rows");
        // The name and the pill keep their width; what was found takes the rest and wraps (INTL-04).
        var name = new ColumnConstraints();
        name.setMinWidth(Region.USE_PREF_SIZE);
        var pill = new ColumnConstraints();
        pill.setMinWidth(Region.USE_PREF_SIZE);
        var found = new ColumnConstraints();
        found.setHgrow(Priority.ALWAYS);
        found.setFillWidth(true);
        found.setMinWidth(0);
        rows.getColumnConstraints().addAll(name, pill, found);
        checking.getStyleClass().add(Styles.TEXT_MUTED);
        var intro = new Label(tr("doctor.intro"));
        wraps(intro);
        var content = new VBox(12, intro, checking, rows);
        content.setPadding(new Insets(6, 8, 2, 8));
        content.setPrefWidth(600);
        dialog.getDialogPane().setContent(content);
        var closeType = new ButtonType(tr("button.close"), ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().add(closeType);
        if (dialog.getDialogPane().lookupButton(closeType) instanceof Button close) {
            close.setDefaultButton(true);
        }
    }

    /** Shows the window and starts the checks; they start {@code node}, so they run on a thread of their own. */
    void show() {
        dialog.show();
        Thread.ofVirtual().name("arana-doctor").start(() -> {
            List<Doctor.Check> found = checks.get();
            Platform.runLater(() -> fill(found));
        });
    }

    /** One row per check: its name, its status pill, what was found, and the fix with its link. */
    void fill(List<Doctor.Check> found) {
        checking.setVisible(false);
        checking.setManaged(false);
        rows.getChildren().clear();
        int row = 0;
        for (Doctor.Check check : found) {
            var name = new Label(check.name());
            name.getStyleClass().add(Styles.TEXT_BOLD);
            var status = new Label(tr("doctor.status." + check.status().name().toLowerCase(Locale.ROOT)));
            status.getStyleClass().addAll("status-pill", pillClass(check.status()));
            var detail = new Label(check.detail());
            detail.getStyleClass().addAll(Styles.TEXT_MUTED, "mono");
            wraps(detail);
            var what = new VBox(2, detail);
            String fix = check.fix();
            if (fix != null) {
                var how = new Label(fix);
                wraps(how);
                what.getChildren().add(how);
                String link = check.link();
                if (link != null) {
                    var more = new Hyperlink(link);
                    more.setOnAction(e -> openUrl.accept(link));
                    what.getChildren().add(more);
                }
            }
            for (var cell : List.of(name, status)) {
                GridPane.setValignment(cell, VPos.TOP);
            }
            rows.addRow(row++, name, status, what);
        }
    }

    /** A label that wraps and is as tall as its wrapped lines, so a long path or fix is never cut (INTL-04). */
    private static void wraps(Label label) {
        label.setWrapText(true);
        label.setMinWidth(0);
        label.setMinHeight(Region.USE_PREF_SIZE);
    }

    /** The pill's colour: green, amber or red, their meanings only (Caret & Ink's state colours). */
    static String pillClass(Doctor.Status status) {
        return switch (status) {
            case OK -> "ok";
            case WARNING -> "warning";
            case FAILED -> "failed";
        };
    }

    Dialog<Void> dialog() {
        return dialog;
    }

    GridPane rows() {
        return rows;
    }
}
