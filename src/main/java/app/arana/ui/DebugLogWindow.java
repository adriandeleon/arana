package app.arana.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.BiConsumer;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TextArea;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import app.arana.DebugLog;
import app.arana.run.Io;
import atlantafx.base.theme.Styles;

import static app.arana.i18n.Catalog.tr;

/**
 * The Debug Log window (DIAG-03): modeless, so the main window keeps working, with Refresh, Copy, Clear, Export and
 * Report a Problem. It is the only way to see the log in a packaged build. Every button runs a command (KBD-01).
 */
final class DebugLogWindow {

    private final Stage stage = new Stage();
    private final TextArea text = new TextArea();
    private final BiConsumer<String, MessageLog.Severity> echo;
    /** The find bar over the log (FIND-01): a row above the buttons, opened by Ctrl+F or {@code debugLog.find}. */
    private final FindBar findBar = new FindBar(FindBar.over(text), tr("debugLog.findName"));

    DebugLogWindow(Stage owner, Commands commands, BiConsumer<String, MessageLog.Severity> echo) {
        this.echo = echo;
        stage.initOwner(owner); // no modality: the main window keeps working while the log is open
        stage.setTitle(tr("debugLog.title"));
        AppIcons.apply(stage);

        text.setEditable(false);
        text.getStyleClass().addAll("mono", "debug-log-text");
        text.setAccessibleText(tr("debugLog.title"));
        text.setContextMenu(new ContextMenu(
                AppMenus.row(commands, "debugLog.copy", null),
                AppMenus.row(commands, "debugLog.export", null),
                new SeparatorMenuItem(),
                AppMenus.row(commands, "debugLog.refresh", null),
                AppMenus.row(commands, "debugLog.clear", null)));

        var buttons = new HBox(
                6,
                button(commands, tr("debugLog.refresh"), "debugLog.refresh"),
                button(commands, tr("button.copy"), "debugLog.copy"),
                button(commands, tr("button.clear"), "debugLog.clear"),
                button(commands, tr("debugLog.export"), "debugLog.export"),
                button(commands, tr("debugLog.report"), "help.reportProblem"));
        Path file = DebugLog.file();
        var where = new Label(
                file == null
                        ? ""
                        : tr("debugLog.keptIn", file.toString().replace(System.getProperty("user.home"), "~")));
        where.getStyleClass().addAll(Styles.TEXT_SMALL, Styles.TEXT_MUTED);
        var spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        buttons.getChildren().addAll(spacer, where);
        buttons.setAlignment(Pos.CENTER_LEFT);
        buttons.setPadding(new Insets(8));

        findBar.setPadding(new Insets(8, 8, 0, 8));
        var root = new BorderPane(text);
        // The path ends the row of buttons when it fits, and wraps on a line under them when not (INTL-04).
        root.setBottom(new VBox(findBar, Wrapping.tipAtEndOrBelow(buttons, where)));
        var scene = new Scene(root, 860, 500);
        if (owner.getScene() != null) {
            scene.getStylesheets().addAll(owner.getScene().getStylesheets());
            root.getStyleClass().addAll(owner.getScene().getRoot().getStyleClass());
        }
        scene.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (FindBar.ownsKey(e)) {
                return; // Escape in the find bar closes the bar, not the window
            }
            if (e.getCode() == KeyCode.ESCAPE) {
                stage.close();
                e.consume();
            } else if (FIND.match(e)) {
                commands.run("debugLog.find");
                e.consume();
            }
        });
        stage.setScene(scene);
    }

    /** The window's own Find chord: the main window's commands do not reach this scene. */
    static final KeyCombination FIND = KeyCombination.valueOf("Shortcut+F");

    /** Opens the find bar, or steps to the next match when it is open (FIND-04). */
    void find() {
        findBar.openOrNext();
    }

    FindBar findBar() {
        return findBar;
    }

    private static Button button(Commands commands, String label, String id) {
        var button = new Button(label);
        button.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        button.setOnAction(e -> commands.run(id));
        Icons.command(button, commands, id);
        return button;
    }

    void show() {
        refresh();
        stage.show();
        stage.toFront();
    }

    boolean isShowing() {
        return stage.isShowing();
    }

    void close() {
        stage.close();
    }

    void refresh() {
        text.setText(DebugLog.text());
        text.positionCaret(text.getLength());
    }

    void copy() {
        var content = new ClipboardContent();
        content.putString(text.getText());
        Clipboard.getSystemClipboard().setContent(content);
        echo.accept(tr("debugLog.copied"), MessageLog.Severity.INFO);
    }

    void clear() {
        DebugLog.clear();
        refresh();
    }

    /** Saves the log to a file the user picks; the write runs off the FX thread (PERF-01). */
    void export() {
        var chooser = new FileChooser();
        chooser.setTitle(tr("debugLog.exportTitle"));
        chooser.setInitialFileName("arana-debug-log.txt");
        var file = Choosers.save(chooser, stage);
        if (file == null) {
            return;
        }
        String log = text.getText();
        Io.then(
                () -> Files.writeString(file.toPath(), log, StandardCharsets.UTF_8),
                done -> echo.accept(tr("debugLog.exported", file.getName()), MessageLog.Severity.INFO),
                e -> echo.accept(tr("debugLog.exportFailed", e.getMessage()), MessageLog.Severity.ERROR));
    }
}
