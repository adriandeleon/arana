package app.arana.ui;

import java.util.List;
import java.util.Locale;

import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.RadioButton;
import javafx.scene.control.Spinner;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;

import app.arana.run.AppState;
import atlantafx.base.theme.Styles;
import com.editora.http.history.HttpHistory;
import org.jspecify.annotations.Nullable;

/**
 * Arana's settings, one section per page. Every change applies at once and is saved when made: there is no
 * OK/Cancel. Keyboard: Up/Down (or Ctrl+1…5) pick a section, Tab moves through it, Esc closes.
 */
final class SettingsWindow {

    /** What the main window does when a setting changes. */
    interface Hooks {
        void themeChanged();

        void codeFontChanged();

        void responseViewChanged();

        void historyPlaceChanged();

        /** What the last Detect found (the {@code node.detect} command fills it). */
        javafx.beans.property.StringProperty nodeDetection();

        /** Stops trusting {@code folder} after asking: what {@code trust.remove} does; true when it did. */
        boolean removeTrusted(String folder);
    }

    private final Stage stage = new Stage();
    private final AppState state;
    private final Hooks hooks;
    private final Commands commands;
    private final ListView<String> nav = new ListView<>();
    private final StackPane page = new StackPane();
    /** The label bound to the main window's Detect result, unbound when Settings closes. */
    private @Nullable Label nodeFound;

    SettingsWindow(Stage owner, AppState state, Commands commands, Hooks hooks) {
        this.state = state;
        this.hooks = hooks;
        this.commands = commands;
        stage.initOwner(owner);
        stage.initModality(Modality.WINDOW_MODAL);
        stage.setTitle("Settings");

        List<String> sections =
                List.of("Appearance", "Requests & scripts", "History", "Trusted folders", "Keyboard", "Updates");
        nav.setItems(FXCollections.observableArrayList(sections));
        nav.getStyleClass().addAll("settings-nav", Styles.DENSE);
        nav.setPrefWidth(190);
        nav.getSelectionModel().selectedIndexProperty().addListener((obs, o, n) -> show(n.intValue()));

        var root = new BorderPane(page);
        root.setLeft(nav);
        page.setPadding(new Insets(20, 24, 20, 24));
        page.setAlignment(Pos.TOP_LEFT);
        var scene = new Scene(root, 860, 560);
        scene.getStylesheets().addAll(owner.getScene().getStylesheets());
        root.getStyleClass().addAll(owner.getScene().getRoot().getStyleClass());
        scene.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                stage.close();
                e.consume();
            }
            for (int i = 0; i < sections.size(); i++) {
                if (new KeyCodeCombination(KeyCode.getKeyCode(String.valueOf(i + 1)), KeyCombination.SHORTCUT_DOWN)
                        .match(e)) {
                    nav.getSelectionModel().select(i);
                    nav.requestFocus();
                    e.consume();
                }
            }
        });
        stage.setScene(scene);
        // Closing releases what Settings bound to the main window (PERF-13), then saves.
        stage.setOnHidden(e -> {
            if (nodeFound != null) {
                nodeFound.textProperty().unbind();
            }
            state.saveSoon();
        });
    }

    void show() {
        nav.getSelectionModel().select(0);
        stage.show();
        nav.requestFocus();
    }

    private void show(int section) {
        Node content = switch (section) {
            case 0 -> appearance();
            case 1 -> requests();
            case 2 -> history();
            case 3 -> trusted();
            case 4 -> keyboard();
            case 5 -> updates();
            default -> new Label("");
        };
        page.getChildren().setAll(content);
    }

    // ------------------------------------------------------------------------------------------- pages

    private Node appearance() {
        var dark = new RadioButton("Dark");
        var light = new RadioButton("Light");
        var group = new ToggleGroup();
        dark.setToggleGroup(group);
        light.setToggleGroup(group);
        (state.darkMode ? dark : light).setSelected(true);
        group.selectedToggleProperty().addListener((obs, o, n) -> {
            state.darkMode = n == dark;
            state.saveSoon();
            hooks.themeChanged();
        });

        var size = new Spinner<Double>(AppState.MIN_CODE_FONT, AppState.MAX_CODE_FONT, state.codeFontSize, 0.5);
        size.setEditable(true);
        size.setPrefWidth(100);
        validated(size, 9, 24, false, "a size from 9 to 24");
        size.valueProperty().addListener((obs, o, n) -> {
            if (!isValid(size)) {
                return;
            }
            state.codeFontSize = n;
            state.saveSoon();
            hooks.codeFontChanged();
        });

        var wrap = new CheckBox("Wrap long lines in the response body");
        wrap.setSelected(state.wrapResponse);
        wrap.selectedProperty().addListener((obs, o, n) -> {
            state.wrapResponse = n;
            state.saveSoon();
            hooks.responseViewChanged();
        });
        var numbers = new CheckBox("Line numbers in the response body");
        numbers.setSelected(state.lineNumbers);
        numbers.selectedProperty().addListener((obs, o, n) -> {
            state.lineNumbers = n;
            state.saveSoon();
            hooks.responseViewChanged();
        });

        var grid = grid();
        grid.addRow(0, label("Theme"), new HBox(16, dark, light), hint(Icons.commandName(commands, "view.theme")));
        grid.addRow(1, label("Code font size"), size, hint("URL, bodies and responses"));
        return page("Appearance", grid, wrap, numbers);
    }

    /** The automatic update check's off switch (DIAG-10); Check now runs the command. */
    private Node updates() {
        var auto = new CheckBox("Check for updates automatically");
        auto.setSelected(state.checkForUpdates);
        auto.selectedProperty().addListener((obs, o, n) -> {
            state.checkForUpdates = n;
            state.saveSoon();
        });
        var now = new Button("Check now");
        now.setOnAction(e -> commands.run("help.checkForUpdates"));
        Icons.command(now, commands, "help.checkForUpdates");
        var about = hint("Once a day, a few seconds after Arana starts, it asks GitHub for the latest release and says "
                + "in the status bar when there is a newer one. It never downloads or installs anything.");
        about.setWrapText(true);
        about.setMaxWidth(520);
        return page("Updates", auto, about, now);
    }

    private Node requests() {
        var node = new TextField(state.nodePath);
        node.setPromptText("node (found on your PATH)");
        node.getStyleClass().add("mono");
        node.setPrefWidth(380);
        // Applied on Enter or when the field loses focus, not per keystroke (SET-04).
        var nodeProblem = hint("");
        nodeProblem.getStyleClass().add(Styles.DANGER);
        long[] nodeCheck = {0};
        Runnable applyNode = () -> {
            String typed = node.getText().strip();
            long asked = ++nodeCheck[0];
            // A path that is not a program is marked and not kept (SET-04); the check reads the disk, off the FX
            // thread.
            app.arana.run.Io.then(
                    () -> typed.isEmpty() || isProgram(typed),
                    ok -> {
                        if (asked != nodeCheck[0]) {
                            return; // a newer check is on its way (PERF-03)
                        }
                        node.pseudoClassStateChanged(Styles.STATE_DANGER, !ok);
                        nodeProblem.setText(ok ? "" : "Not a program: " + typed);
                        if (ok && !typed.equals(state.nodePath)) {
                            state.nodePath = typed;
                            state.saveSoon();
                        }
                    },
                    e -> {});
        };
        node.setOnAction(e -> applyNode.run());
        node.focusedProperty().addListener((obs, o, focused) -> {
            if (!focused) {
                applyNode.run();
            }
        });
        // Both buttons run their commands (KBD-01), so the palette reaches the same work.
        var browse = new Button("Browse…");
        browse.setOnAction(e -> {
            commands.run("node.choose");
            node.setText(state.nodePath);
        });
        var found = new Label();
        found.getStyleClass().addAll(Styles.TEXT_MUTED, Styles.TEXT_SMALL, "mono");
        found.textProperty().bind(hooks.nodeDetection());
        nodeFound = found;
        var detect = new Button("Detect");
        detect.setOnAction(e -> commands.run("node.detect"));

        var timeout = new Spinner<Integer>(
                AppState.MIN_SCRIPT_TIMEOUT, AppState.MAX_SCRIPT_TIMEOUT, state.scriptTimeoutSeconds, 1);
        timeout.setEditable(true);
        timeout.setPrefWidth(100);
        validated(timeout, 1, 600, true, "a whole number of seconds from 1 to 600");
        timeout.valueProperty().addListener((obs, o, n) -> {
            if (!isValid(timeout)) {
                return; // JavaFX clamps what was typed: an invalid entry changes nothing (SET-04)
            }
            state.scriptTimeoutSeconds = n;
            state.saveSoon();
        });

        var grid = grid();
        grid.addRow(0, label("Node.js"), new HBox(6, node, browse, detect));
        grid.add(new VBox(2, found, nodeProblem), 1, 1);
        grid.addRow(
                2, label("Script timeout"), new HBox(8, timeout, hint("seconds, per handler or pre-request script")));
        var note = hint("Response handlers (> {% %}) and pre-request scripts (< {% %}) run with Node.js, "
                + "as in Editora. Connect and request timeouts are set per request with # @timeout and "
                + "# @connection-timeout (the Options tab).");
        note.setWrapText(true);
        return page("Requests & scripts", grid, note);
    }

    private Node history() {
        var share = new CheckBox("Share response history with Editora");
        share.setSelected(state.shareHistoryWithEditora);
        var where = hint("");
        Runnable describe = () -> where.setText("Kept in "
                + (state.shareHistoryWithEditora ? HttpHistory.editoraConfigDir() : AppState.configDir())
                        .resolve("http-history"));
        describe.run();
        share.selectedProperty().addListener((obs, o, n) -> {
            state.shareHistoryWithEditora = n;
            state.saveSoon();
            describe.run();
            hooks.historyPlaceChanged();
        });
        var clear = new Button("Clear history of the current file…");
        clear.setOnAction(e -> commands.run("history.clear"));
        var note = hint("Shared, the last " + HttpHistory.MAX_RESPONSES + " responses of each .http file and the "
                + "environment chosen for it are the same in both apps. Credential headers and the values of $env / "
                + "$dotenv secrets are masked before anything is saved; bodies over 1 MB are cut; # @no-log requests "
                + "are never saved.");
        note.setWrapText(true);
        return page("History", share, where, note, clear);
    }

    private Node trusted() {
        var list = new ListView<String>(FXCollections.observableArrayList(state.trustedFolders));
        list.getStyleClass().add("mono");
        list.setPrefHeight(280);
        var remove = new Button("Remove");
        remove.disableProperty()
                .bind(list.getSelectionModel().selectedItemProperty().isNull());
        Runnable removeSelected = () -> {
            String s = list.getSelectionModel().getSelectedItem();
            if (s != null && hooks.removeTrusted(s)) {
                list.getItems().remove(s);
            }
        };
        remove.setOnAction(e -> removeSelected.run());
        list.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.DELETE || e.getCode() == KeyCode.BACK_SPACE) {
                removeSelected.run();
            }
        });
        var note = hint("Requests in these folders may read secrets ($env, $dotenv) and run scripts without asking. "
                + "Answer \"Trust folder\" when Arana asks to add one.");
        note.setWrapText(true);
        VBox.setVgrow(list, Priority.ALWAYS);
        return page("Trusted folders", note, list, remove);
    }

    private Node keyboard() {
        record Row(String command, String category, String shortcut) {
            public String getCommand() {
                return command;
            }

            public String getCategory() {
                return category;
            }

            public String getShortcut() {
                return shortcut;
            }
        }
        var rows = FXCollections.<Row>observableArrayList();
        for (var c : commands.all()) {
            rows.add(new Row(c.title(), c.category(), c.shortcutText()));
        }
        var table = new TableView<>(rows);
        var cmd = new TableColumn<Row, String>("Command");
        cmd.setCellValueFactory(new PropertyValueFactory<>("command"));
        cmd.setPrefWidth(320);
        var cat = new TableColumn<Row, String>("Category");
        cat.setCellValueFactory(new PropertyValueFactory<>("category"));
        cat.setPrefWidth(120);
        var key = new TableColumn<Row, String>("Shortcut");
        key.setCellValueFactory(new PropertyValueFactory<>("shortcut"));
        key.setPrefWidth(160);
        table.getColumns().setAll(List.of(cmd, cat, key));
        table.getStyleClass().add(Styles.DENSE);
        var filter = new TextField();
        filter.setPromptText("Filter…");
        boolean[] filterPending = {false};
        filter.textProperty().addListener((obs, o, n) -> {
            if (filterPending[0]) {
                return; // one rebuild per pass, with the text as it is then (PERF-06)
            }
            filterPending[0] = true;
            javafx.application.Platform.runLater(() -> {
                filterPending[0] = false;
                String q = filter.getText().toLowerCase(Locale.ROOT);
                table.setItems(rows.filtered(r -> (r.command() + " " + r.category() + " " + r.shortcut())
                        .toLowerCase(Locale.ROOT)
                        .contains(q)));
            });
        });
        VBox.setVgrow(table, Priority.ALWAYS);
        return page(
                "Keyboard",
                filter,
                table,
                hint("Every command is also in the command palette (" + Icons.chord(commands, "palette.show") + ")."));
    }

    // ----------------------------------------------------------------------------------------- helpers

    /** A program to run: a path to an executable file, or a name found on the PATH. Blocking: off the FX thread. */
    private static boolean isProgram(String typed) {
        if (typed.contains("/") || typed.contains("\\")) {
            java.nio.file.Path p = java.nio.file.Path.of(typed);
            return java.nio.file.Files.isRegularFile(p) && java.nio.file.Files.isExecutable(p);
        }
        return !com.editora.http.support.ProcessRunner.resolveExecutable(List.of(typed))
                .getFirst()
                .equals(typed);
    }

    /**
     * Marks an editable spinner whose text is not a number in {@code [min, max]} (SET-04): the field turns red and
     * its tooltip says what it takes, instead of the value being dropped without a word.
     */
    private static <T extends Number> void validated(
            Spinner<T> spinner, double min, double max, boolean whole, String takes) {
        var editor = spinner.getEditor();
        spinner.getProperties().put(VALID, true);
        java.util.regex.Pattern shape = java.util.regex.Pattern.compile(whole ? "\\d+" : "\\d+(\\.\\d+)?");
        // The text's one reading, the same for the mark and for what Enter commits: digits and a dot, whatever
        // the locale, in range; anything else is null.
        java.util.function.Function<String, @Nullable Double> read = text -> {
            String t = text == null ? "" : text.strip();
            if (!shape.matcher(t).matches()) {
                return null;
            }
            double v = Double.parseDouble(t);
            return v >= min && v <= max ? v : null;
        };
        // What Enter or leaving the field commits goes through the factory's converter: a value that is not valid
        // keeps the setting as it was instead of being clamped into range and saved (SET-04).
        var factory = spinner.getValueFactory();
        factory.setConverter(new javafx.util.StringConverter<T>() {
            @Override
            public String toString(T value) {
                if (value == null) {
                    return "";
                }
                double v = value.doubleValue();
                return whole || v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
            }

            @Override
            @SuppressWarnings("unchecked")
            public T fromString(String text) {
                Double v = read.apply(text);
                if (v == null) {
                    return factory.getValue(); // not valid: the setting stays as it was
                }
                return (T) (whole ? (Number) Integer.valueOf(v.intValue()) : (Number) v);
            }
        });
        editor.setText(factory.getConverter().toString(factory.getValue()));
        editor.textProperty().addListener((obs, o, text) -> {
            boolean ok = read.apply(text) != null;
            spinner.getProperties().put(VALID, ok);
            editor.pseudoClassStateChanged(Styles.STATE_DANGER, !ok);
            Icons.name(spinner, ok ? "" : "Takes " + takes);
        });
    }

    private static final String VALID = "arana.valid";

    private static boolean isValid(Spinner<?> spinner) {
        return !Boolean.FALSE.equals(spinner.getProperties().get(VALID));
    }

    private static VBox page(String title, Node... content) {
        var t = new Label(title);
        t.getStyleClass().add(Styles.TITLE_3);
        var box = new VBox(14);
        box.getChildren().add(t);
        box.getChildren().addAll(content);
        box.setFillWidth(true);
        return box;
    }

    private static GridPane grid() {
        var g = new GridPane(14, 12);
        g.setAlignment(Pos.TOP_LEFT);
        return g;
    }

    private static Label label(String text) {
        var l = new Label(text);
        l.setMinWidth(130);
        return l;
    }

    private static Label hint(String text) {
        var l = new Label(text);
        l.getStyleClass().addAll(Styles.TEXT_MUTED, Styles.TEXT_SMALL);
        return l;
    }
}
