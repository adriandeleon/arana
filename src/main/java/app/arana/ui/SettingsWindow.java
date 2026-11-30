package app.arana.ui;

import app.arana.run.AppState;

import atlantafx.base.theme.Styles;

import com.editora.http.history.HttpHistory;
import com.editora.http.support.ProcessRunner;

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
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;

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
    }

    private final Stage stage = new Stage();
    private final AppState state;
    private final Hooks hooks;
    private final Commands commands;
    private final ListView<String> nav = new ListView<>();
    private final StackPane page = new StackPane();

    SettingsWindow(Stage owner, AppState state, Commands commands, Hooks hooks) {
        this.state = state;
        this.hooks = hooks;
        this.commands = commands;
        stage.initOwner(owner);
        stage.initModality(Modality.WINDOW_MODAL);
        stage.setTitle("Settings");

        List<String> sections = List.of("Appearance", "Requests & scripts", "History", "Trusted folders", "Keyboard");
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
                if (new KeyCodeCombination(KeyCode.getKeyCode(String.valueOf(i + 1)), KeyCombination.SHORTCUT_DOWN).match(e)) {
                    nav.getSelectionModel().select(i);
                    nav.requestFocus();
                    e.consume();
                }
            }
        });
        stage.setScene(scene);
        stage.setOnHidden(e -> state.save());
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
            state.save();
            hooks.themeChanged();
        });

        var size = new Spinner<Double>(9, 24, state.codeFontSize, 0.5);
        size.setEditable(true);
        size.setPrefWidth(100);
        size.valueProperty().addListener((obs, o, n) -> {
            state.codeFontSize = n;
            state.save();
            hooks.codeFontChanged();
        });

        var wrap = new CheckBox("Wrap long lines in the response body");
        wrap.setSelected(state.wrapResponse);
        wrap.selectedProperty().addListener((obs, o, n) -> {
            state.wrapResponse = n;
            state.save();
            hooks.responseViewChanged();
        });
        var numbers = new CheckBox("Line numbers in the response body");
        numbers.setSelected(state.lineNumbers);
        numbers.selectedProperty().addListener((obs, o, n) -> {
            state.lineNumbers = n;
            state.save();
            hooks.responseViewChanged();
        });

        var grid = grid();
        grid.addRow(0, label("Theme"), new HBox(16, dark, light), hint("Ctrl+Alt+T"));
        grid.addRow(1, label("Code font size"), size, hint("URL, bodies and responses"));
        return page("Appearance", grid, wrap, numbers);
    }

    private Node requests() {
        var node = new TextField(state.nodePath);
        node.setPromptText("node (found on your PATH)");
        node.getStyleClass().add("mono");
        node.setPrefWidth(380);
        node.textProperty().addListener((obs, o, n) -> {
            state.nodePath = n.strip();
            state.save();
        });
        var browse = new Button("Browse…");
        browse.setOnAction(e -> {
            var chooser = new FileChooser();
            chooser.setTitle("Node.js executable");
            var f = chooser.showOpenDialog(stage);
            if (f != null) {
                node.setText(f.getAbsolutePath());
            }
        });
        var found = new Label();
        found.getStyleClass().addAll(Styles.TEXT_MUTED, Styles.TEXT_SMALL, "mono");
        var detect = new Button("Detect");
        detect.setOnAction(e -> {
            String exe = ProcessRunner.resolveExecutable(List.of("node")).getFirst();
            found.setText(exe.equals("node") ? "Not found on the PATH" : "Found: " + exe);
        });

        var timeout = new Spinner<Integer>(1, 600, state.scriptTimeoutSeconds, 1);
        timeout.setEditable(true);
        timeout.setPrefWidth(100);
        timeout.valueProperty().addListener((obs, o, n) -> {
            state.scriptTimeoutSeconds = n;
            state.save();
        });

        var grid = grid();
        grid.addRow(0, label("Node.js"), new HBox(6, node, browse, detect));
        grid.add(found, 1, 1);
        grid.addRow(2, label("Script timeout"), new HBox(8, timeout, hint("seconds, per handler or pre-request script")));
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
        Runnable describe = () -> where.setText("Kept in " + (state.shareHistoryWithEditora
                ? HttpHistory.editoraConfigDir() : AppState.configDir()).resolve("http-history"));
        describe.run();
        share.selectedProperty().addListener((obs, o, n) -> {
            state.shareHistoryWithEditora = n;
            state.save();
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
        remove.disableProperty().bind(list.getSelectionModel().selectedItemProperty().isNull());
        Runnable removeSelected = () -> {
            String s = list.getSelectionModel().getSelectedItem();
            if (s != null) {
                state.trustedFolders.remove(s);
                state.save();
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
        filter.textProperty().addListener((obs, o, n) -> {
            String q = n.toLowerCase(Locale.ROOT);
            table.setItems(rows.filtered(r -> (r.command() + " " + r.category() + " " + r.shortcut())
                    .toLowerCase(Locale.ROOT).contains(q)));
        });
        VBox.setVgrow(table, Priority.ALWAYS);
        return page("Keyboard", filter, table, hint("Every command is also in the command palette (Ctrl+K)."));
    }

    // ----------------------------------------------------------------------------------------- helpers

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
