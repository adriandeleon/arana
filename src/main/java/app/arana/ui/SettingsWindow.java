package app.arana.ui;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import javafx.collections.FXCollections;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;

import app.arana.run.AppState;
import atlantafx.base.controls.ToggleSwitch;
import atlantafx.base.theme.Styles;
import com.editora.http.history.HttpHistory;
import org.jspecify.annotations.Nullable;
import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.material2.Material2AL;
import org.kordamp.ikonli.material2.Material2MZ;

import static app.arana.i18n.Catalog.tr;

/**
 * Arana's settings (SET-02): a sidebar of pages with icons on the left, the open page on the right and a search field
 * above both. The search finds a row by its title, description, visible text, page and keywords, opens the page with
 * the best match and hides every row that does not match (SET-03, {@link SettingsSearch}). Every change applies at
 * once and is saved when made: there is no OK/Cancel (SET-04). Every setting a row changes has a palette command too
 * (SET-06): the row names it. Keyboard: the search has the focus on open; Down goes to the pages, Ctrl+1…7 picks one,
 * Tab moves through it, Esc empties the search and then closes.
 */
final class SettingsWindow {

    /** The pages, in sidebar order, with their icons. */
    enum Page {
        APPEARANCE(Material2AL.COLOR_LENS),
        REQUESTS(Material2AL.CODE),
        HISTORY(Material2AL.HISTORY),
        TRUSTED(Material2MZ.SECURITY),
        KEYBOARD(Material2AL.KEYBOARD),
        UPDATES(Material2MZ.SYSTEM_UPDATE_ALT),
        BACKUP(Material2MZ.SETTINGS_BACKUP_RESTORE);

        final Ikon icon;

        Page(Ikon icon) {
            this.icon = icon;
        }

        /** The page's name, from the catalog. */
        String title() {
            return tr("settings.page." + name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    /** What the main window does when a setting changes. */
    interface Hooks {
        void themeChanged();

        void codeFontChanged();

        void responseViewChanged();

        void historyPlaceChanged();

        /** Zooms the interface to {@code percent} (WIN-12). */
        void zoomChanged(int percent);

        void statusBarChanged();

        /** Picks the keymap the chords come from (KBD-09). */
        void keymapChanged(String id);

        /** Asks for new keys for command {@code id} (KBD-11). */
        void rebind(String id);

        /** Gives command {@code id} the keymap's chord back. */
        void resetBinding(String id);

        /** What the last Detect found (the {@code node.detect} command fills it). */
        javafx.beans.property.StringProperty nodeDetection();

        /** Stops trusting {@code folder} after asking: what {@code trust.remove} does; true when it did. */
        boolean removeTrusted(String folder);
    }

    /**
     * A searchable row. {@code command} is the palette command that changes the row's setting (SET-06), or null for a
     * row that only shows something or runs an action, which {@code setting} false says.
     */
    record Row(
            Page page,
            Node node,
            SettingsSearch.Entry entry,
            @Nullable String command,
            boolean setting) {}

    /** A key binding as the Keyboard page lists it: {@code mine} when the user set it, not the keymap. */
    public record Binding(String id, String command, String category, String shortcut, boolean mine) {
        public String getCommand() {
            return command;
        }

        public String getCategory() {
            return category;
        }

        public String getShortcut() {
            return mine ? tr("settings.keyboard.yours", shortcut) : shortcut;
        }
    }

    private final Stage stage = new Stage();
    private final AppState state;
    private final Hooks hooks;
    private final Commands commands;
    private final TextField search = new TextField();
    private final ListView<Page> sidebar = new ListView<>();
    private final ScrollPane scroll = new ScrollPane();
    private final Map<Page, VBox> pages = new EnumMap<>(Page.class);
    private final Map<Page, Boolean> pageHits = new EnumMap<>(Page.class);
    private final List<Row> rows = new ArrayList<>();
    private final Map<Binding, SettingsSearch.Entry> bindingEntries = new java.util.LinkedHashMap<>();
    private FilteredList<Binding> bindings = new FilteredList<>(FXCollections.observableArrayList());
    private final Debounce searching = new Debounce(() -> applySearch(search.getText()));
    /** The label bound to the main window's Detect result, unbound when Settings closes or rebuilds. */
    private @Nullable Label nodeFound;

    SettingsWindow(Stage owner, AppState state, Commands commands, Hooks hooks) {
        this.state = state;
        this.hooks = hooks;
        this.commands = commands;
        stage.initOwner(owner);
        stage.initModality(Modality.WINDOW_MODAL);
        stage.setTitle(tr("settings.title"));
        AppIcons.apply(stage);

        search.setPromptText(tr("settings.search"));
        search.setAccessibleText(tr("settings.search"));
        search.getStyleClass().add("settings-search");
        search.textProperty().addListener((obs, old, text) -> searching.request());
        var lens = new FontIcon(Material2MZ.SEARCH);
        lens.getStyleClass().add("settings-search-icon");
        var top = new HBox(8, lens, search);
        HBox.setHgrow(search, Priority.ALWAYS);
        top.setAlignment(Pos.CENTER_LEFT);
        top.setPadding(new Insets(10, 12, 10, 12));
        top.getStyleClass().add("settings-top");

        sidebar.getItems().setAll(Page.values());
        sidebar.setCellFactory(v -> new PageCell());
        sidebar.getStyleClass().addAll("settings-nav", Styles.DENSE);
        sidebar.setAccessibleText(tr("settings.pages"));
        Appearance.bind(sidebar.prefWidthProperty(), 200);
        sidebar.getSelectionModel().selectedItemProperty().addListener((obs, old, p) -> {
            if (p != null) {
                scroll.setContent(pages.get(p));
                scroll.setVvalue(0);
            }
        });
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("settings-scroll");

        build();

        var root = new BorderPane(scroll);
        root.setTop(top);
        root.setLeft(sidebar);
        var scene = new Scene(root, 900, 600);
        scene.getStylesheets().addAll(owner.getScene().getStylesheets());
        root.getStyleClass().addAll(owner.getScene().getRoot().getStyleClass());
        root.getStyleClass().add("settings-window");
        scene.addEventFilter(KeyEvent.KEY_PRESSED, this::onKey);
        stage.setScene(scene);
        // Closing releases what Settings bound to the main window (PERF-13), then saves.
        stage.setOnHidden(e -> {
            searching.cancel();
            unbind();
            state.saveSoon();
        });
        sidebar.getSelectionModel().select(Page.APPEARANCE);
    }

    private void onKey(KeyEvent e) {
        if (e.getCode() == KeyCode.ESCAPE) {
            // One layer at a time: a search with something in it empties first, then Esc closes.
            if (search.isFocused() && !search.getText().isEmpty()) {
                search.clear();
            } else {
                stage.close();
            }
            e.consume();
            return;
        }
        if (e.getCode() == KeyCode.DOWN && search.isFocused()) {
            sidebar.requestFocus();
            e.consume();
            return;
        }
        Page[] all = Page.values();
        for (int i = 0; i < all.length; i++) {
            if (new KeyCodeCombination(KeyCode.getKeyCode(String.valueOf(i + 1)), KeyCombination.SHORTCUT_DOWN)
                    .match(e)) {
                sidebar.getSelectionModel().select(all[i]);
                sidebar.requestFocus();
                e.consume();
            }
        }
    }

    void show() {
        show(Page.APPEARANCE);
    }

    /** Opens the window on {@code page}, the focus in the search field. */
    void show(Page page) {
        sidebar.getSelectionModel().select(page);
        stage.show();
        stage.toFront();
        search.requestFocus();
    }

    /** Builds every page again from the settings as they are now (after an import), keeping the page and search. */
    void reload() {
        Page showing = sidebar.getSelectionModel().getSelectedItem();
        build();
        scroll.setContent(pages.get(showing == null ? Page.APPEARANCE : showing));
        applySearch(search.getText());
        if (search.getText().isBlank() && showing != null) {
            sidebar.getSelectionModel().select(showing);
        }
    }

    private void build() {
        unbind();
        rows.clear();
        bindingEntries.clear();
        for (Page page : Page.values()) {
            var content = new VBox(14);
            content.getStyleClass().add("settings-page");
            content.setPadding(new Insets(18, 24, 24, 24));
            content.setFillWidth(true);
            var title = new Label(page.title());
            title.getStyleClass().add(Styles.TITLE_3);
            content.getChildren().add(title);
            pages.put(page, content);
        }
        appearance();
        requests();
        history();
        trusted();
        keyboard();
        updates();
        backup();
    }

    private void unbind() {
        if (nodeFound != null) {
            nodeFound.textProperty().unbind();
            nodeFound = null;
        }
    }

    // ------------------------------------------------------------------------------------------- pages

    private void appearance() {
        // ICON-16: the theme can follow the system's light or dark mode, and change with it.
        var group = new ToggleGroup();
        var themes = new HBox(16);
        for (String theme : AppState.THEMES) {
            var choice = new RadioButton(
                    theme.equals(AppState.THEME_SYSTEM) ? tr("theme.systemShort") : Appearance.label(theme));
            choice.setUserData(theme);
            choice.setToggleGroup(group);
            choice.setSelected(theme.equals(state.theme));
            themes.getChildren().add(choice);
        }
        group.selectedToggleProperty().addListener((obs, o, n) -> {
            if (n != null && n.getUserData() instanceof String theme && !theme.equals(state.theme)) {
                state.theme = theme;
                state.saveSoon();
                hooks.themeChanged();
            }
        });
        row(
                Page.APPEARANCE,
                tr("settings.theme.title"),
                tr("settings.theme.desc"),
                themes,
                "settings.theme",
                "dark light mode colour color system automatic os");

        // INTL-14: the language of the menus and messages; "" follows the system's. Read at start-up.
        var languages = new java.util.ArrayList<String>();
        languages.add("");
        languages.addAll(app.arana.i18n.Catalog.available().keySet());
        var language = new javafx.scene.control.ComboBox<String>(FXCollections.observableArrayList(languages));
        language.setValue(state.language);
        language.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(@Nullable String code) {
                return code == null ? "" : languageName(code);
            }

            @Override
            public @Nullable String fromString(String text) {
                return null;
            }
        });
        language.valueProperty().addListener((obs, o, n) -> {
            if (n != null && !n.equals(state.language)) {
                state.language = n;
                state.saveSoon();
            }
        });
        row(
                Page.APPEARANCE,
                tr("settings.language.title"),
                tr("settings.language.desc"),
                language,
                "settings.language",
                "language locale translation spanish portuguese french italian german english");

        // WIN-12: the whole interface, menus included, from one setting.
        var zoom = new javafx.scene.control.ComboBox<Integer>(FXCollections.observableArrayList(Appearance.levels()));
        zoom.setValue(state.uiZoom);
        zoom.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(@Nullable Integer value) {
                return value == null ? "" : value + "%";
            }

            @Override
            public @Nullable Integer fromString(String text) {
                return null;
            }
        });
        zoom.valueProperty().addListener((obs, o, n) -> {
            // The window ignores a choice it is already showing or building, so going back while a zoom is
            // still being built is never lost.
            if (n != null) {
                hooks.zoomChanged(n);
            }
        });
        row(
                Page.APPEARANCE,
                tr("settings.zoom.title"),
                tr(
                        "settings.zoom.desc",
                        Icons.chord(commands, "view.uiZoomIn"),
                        Icons.chord(commands, "view.uiZoomOut")),
                zoom,
                "settings.uiZoom",
                "scale size larger smaller bigger interface font accessibility");

        var size = new Spinner<Double>(AppState.MIN_CODE_FONT, AppState.MAX_CODE_FONT, state.codeFontSize, 0.5);
        size.setEditable(true);
        size.setPrefWidth(100);
        validated(size, AppState.MIN_CODE_FONT, AppState.MAX_CODE_FONT, false, tr("settings.fontSize.takes"));
        size.valueProperty().addListener((obs, o, n) -> {
            if (!isValid(size)) {
                return;
            }
            state.codeFontSize = n;
            state.saveSoon();
            hooks.codeFontChanged();
        });
        row(
                Page.APPEARANCE,
                tr("settings.fontSize.title"),
                tr("settings.fontSize.desc"),
                size,
                "settings.codeFontSize",
                "text zoom larger smaller monospace");

        row(
                Page.APPEARANCE,
                tr("settings.wrap.title"),
                tr("settings.wrap.desc"),
                toggle(state.wrapResponse, on -> {
                    state.wrapResponse = on;
                    state.saveSoon();
                    hooks.responseViewChanged();
                }),
                "view.wrapResponse",
                "word wrap response body horizontal scroll");
        row(
                Page.APPEARANCE,
                tr("settings.lineNumbers.title"),
                tr("settings.lineNumbers.desc"),
                toggle(state.lineNumbers, on -> {
                    state.lineNumbers = on;
                    state.saveSoon();
                    hooks.responseViewChanged();
                }),
                "view.lineNumbers",
                "gutter response body");
        row(
                Page.APPEARANCE,
                tr("settings.statusBar.title"),
                tr("settings.statusBar.desc"),
                toggle(state.showStatusBar, on -> {
                    state.showStatusBar = on;
                    state.saveSoon();
                    hooks.statusBarChanged();
                }),
                "view.statusBar",
                "bottom echo messages hide show");
        // WIN-03: on Windows and Linux; elsewhere the row stays, disabled, and says why (OS-01).
        String noTitleBar = MainWindow.titleBarMenusUnavailable();
        var titleBar = toggle(state.titleBarMenus, on -> {
            state.titleBarMenus = on;
            state.saveSoon();
        });
        titleBar.setDisable(noTitleBar != null);
        row(
                Page.APPEARANCE,
                tr("settings.titleBar.title"),
                tr("settings.titleBar.desc") + (noTitleBar == null ? "" : " " + noTitleBar),
                titleBar,
                "view.titleBarMenus",
                "header window decoration chrome menu bar");
    }

    private void requests() {
        var node = new TextField(state.nodePath);
        node.setPromptText(tr("settings.node.prompt"));
        node.setAccessibleText(tr("settings.node.name"));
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
                    () -> typed.isEmpty() || app.arana.run.Doctor.isProgram(typed),
                    ok -> {
                        if (asked != nodeCheck[0]) {
                            return; // a newer check is on its way (PERF-03)
                        }
                        node.pseudoClassStateChanged(Styles.STATE_DANGER, !ok);
                        nodeProblem.setText(ok ? "" : tr("settings.node.notAProgram", typed));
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
        var browse = new Button(tr("settings.node.browse"));
        browse.setOnAction(e -> {
            commands.run("node.choose");
            node.setText(state.nodePath);
        });
        Icons.command(browse, commands, "node.choose");
        var found = new Label();
        found.getStyleClass().addAll(Styles.TEXT_MUTED, Styles.TEXT_SMALL, "mono");
        found.textProperty().bind(hooks.nodeDetection());
        nodeFound = found;
        var detect = new Button(tr("settings.node.detect"));
        detect.setOnAction(e -> commands.run("node.detect"));
        Icons.command(detect, commands, "node.detect");
        HBox.setHgrow(node, Priority.ALWAYS);
        // What Detect found and what is wrong with the path take room only when they say something.
        for (Label said : List.of(found, nodeProblem)) {
            said.managedProperty().bind(said.textProperty().isNotEmpty());
            said.visibleProperty().bind(said.managedProperty());
        }
        var line = new HBox(6, node, browse, detect);
        line.setAlignment(Pos.CENTER_LEFT);
        block(
                Page.REQUESTS,
                tr("settings.node.title"),
                tr("settings.node.desc"),
                new VBox(4, line, found, nodeProblem),
                "node.choose",
                "javascript js handler script runtime path program");
        // DIAG-07: the Doctor opens from here as well as from the palette.
        var doctor = new Button(tr("settings.doctor.open"));
        doctor.setOnAction(e -> commands.run("help.doctor"));
        Icons.command(doctor, commands, "help.doctor");
        row(
                Page.REQUESTS,
                tr("settings.doctor.title"),
                tr("settings.doctor.desc"),
                doctor,
                "help.doctor",
                "doctor diagnose check setup environment node java folder permission");

        var timeout = new Spinner<Integer>(
                AppState.MIN_SCRIPT_TIMEOUT, AppState.MAX_SCRIPT_TIMEOUT, state.scriptTimeoutSeconds, 1);
        timeout.setEditable(true);
        timeout.setPrefWidth(100);
        validated(timeout, 1, 600, true, tr("settings.timeout.takes"));
        timeout.valueProperty().addListener((obs, o, n) -> {
            if (!isValid(timeout)) {
                return; // JavaFX clamps what was typed: an invalid entry changes nothing (SET-04)
            }
            state.scriptTimeoutSeconds = n;
            state.saveSoon();
        });
        row(
                Page.REQUESTS,
                tr("settings.timeout.title"),
                tr("settings.timeout.desc"),
                timeout,
                "settings.scriptTimeout",
                "seconds limit node javascript");
        note(Page.REQUESTS, tr("settings.timeout.note"), "timeout connection request");
    }

    private void history() {
        var where = hint("");
        Runnable describe = () -> where.setText(tr(
                "settings.history.keptIn",
                (state.shareHistoryWithEditora ? HttpHistory.editoraConfigDir() : AppState.configDir())
                        .resolve("http-history")));
        describe.run();
        row(
                Page.HISTORY,
                tr("settings.history.share.title"),
                tr("settings.history.share.desc", HttpHistory.MAX_RESPONSES),
                toggle(state.shareHistoryWithEditora, on -> {
                    state.shareHistoryWithEditora = on;
                    state.saveSoon();
                    describe.run();
                    hooks.historyPlaceChanged();
                }),
                "history.share",
                "editora responses saved");
        note(Page.HISTORY, where, "folder path location");
        note(Page.HISTORY, tr("settings.history.privacy"), "secrets privacy mask");
        var clear = new Button(tr("settings.history.clearButton"));
        clear.getStyleClass().add(Styles.DANGER);
        clear.setOnAction(e -> commands.run("history.clear"));
        Icons.command(clear, commands, "history.clear");
        action(
                Page.HISTORY,
                tr("settings.history.clear.title"),
                tr("settings.history.clear.desc"),
                clear,
                "delete remove responses");
    }

    private void trusted() {
        var list = new ListView<String>(FXCollections.observableArrayList(state.trustedFolders));
        list.getStyleClass().add("mono");
        list.setPrefHeight(240);
        list.setAccessibleText(tr("settings.page.trusted"));
        list.setPlaceholder(new Label(tr("settings.trusted.none")));
        var remove = new Button(tr("kv.remove"));
        remove.disableProperty()
                .bind(list.getSelectionModel().selectedItemProperty().isNull());
        Runnable removeSelected = () -> {
            String s = list.getSelectionModel().getSelectedItem();
            if (s != null && hooks.removeTrusted(s)) {
                list.getItems().remove(s);
            }
        };
        remove.setOnAction(e -> removeSelected.run());
        Icons.command(remove, commands, "trust.remove");
        list.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.DELETE || e.getCode() == KeyCode.BACK_SPACE) {
                removeSelected.run();
            }
        });
        var box = new VBox(8, list, remove);
        // The list is what was answered "Trust folder"; removing one is an action, with its command.
        actionBlock(
                Page.TRUSTED,
                tr("settings.page.trusted"),
                tr("settings.trusted.desc"),
                box,
                "trust secrets scripts security allow");
    }

    private void keyboard() {
        // KBD-09: the keymap the chords come from.
        var keymap = new javafx.scene.control.ComboBox<String>(
                FXCollections.observableArrayList(app.arana.keys.Keymap.PRESETS));
        keymap.setValue(state.keymap);
        keymap.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(@Nullable String id) {
                return id == null ? "" : app.arana.keys.Keymap.load(id).name();
            }

            @Override
            public @Nullable String fromString(String text) {
                return null;
            }
        });
        keymap.valueProperty().addListener((obs, o, n) -> {
            if (n != null && !n.equals(state.keymap)) {
                hooks.keymapChanged(n);
            }
        });
        row(
                Page.KEYBOARD,
                tr("settings.keymap.title"),
                tr("settings.keymap.desc"),
                keymap,
                "settings.keymap",
                "emacs cua shortcuts keys bindings preset");

        var all = FXCollections.<Binding>observableArrayList();
        for (var c : commands.all()) {
            var b = new Binding(
                    c.id(), c.title(), c.category(), c.shortcutText(), state.keybindings.containsKey(c.id()));
            all.add(b);
            bindingEntries.put(
                    b,
                    new SettingsSearch.Entry(
                            c.title(), c.category(), c.shortcutText(), Page.KEYBOARD.title(), "shortcut key binding"));
        }
        bindings = new FilteredList<>(all);
        var table = new TableView<>(bindings);
        var cmd = new TableColumn<Binding, String>(tr("settings.keyboard.command"));
        cmd.setCellValueFactory(new PropertyValueFactory<>("command"));
        cmd.setPrefWidth(300);
        Wrapping.wrapCells(cmd); // INTL-04: a long command name wraps rather than being cut
        var cat = new TableColumn<Binding, String>(tr("settings.keyboard.category"));
        cat.setCellValueFactory(new PropertyValueFactory<>("category"));
        cat.setPrefWidth(110);
        var key = new TableColumn<Binding, String>(tr("settings.keyboard.shortcut"));
        key.setCellValueFactory(new PropertyValueFactory<>("shortcut"));
        key.setPrefWidth(180);
        table.getColumns().setAll(List.of(cmd, cat, key));
        table.getStyleClass().add(Styles.DENSE);
        table.setPrefHeight(340);
        table.setAccessibleText(tr("settings.keyboard.shortcuts"));
        // KBD-11: change a command's keys, or give it the keymap's back. Enter on a row changes it too.
        var change = new Button(tr("settings.keyboard.change"));
        var reset = new Button(tr("settings.keyboard.reset"));
        change.disableProperty()
                .bind(table.getSelectionModel().selectedItemProperty().isNull());
        reset.disableProperty()
                .bind(javafx.beans.binding.Bindings.createBooleanBinding(
                        () -> {
                            Binding b = table.getSelectionModel().getSelectedItem();
                            return b == null || !b.mine();
                        },
                        table.getSelectionModel().selectedItemProperty()));
        change.setOnAction(e -> {
            Binding b = table.getSelectionModel().getSelectedItem();
            if (b != null) {
                hooks.rebind(b.id());
            }
        });
        reset.setOnAction(e -> {
            Binding b = table.getSelectionModel().getSelectedItem();
            if (b != null) {
                hooks.resetBinding(b.id());
            }
        });
        Icons.command(change, commands, "keyboard.rebind");
        Icons.command(reset, commands, "keyboard.reset");
        table.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER && table.getSelectionModel().getSelectedItem() != null) {
                hooks.rebind(table.getSelectionModel().getSelectedItem().id());
                e.consume();
            }
        });
        var buttons = new HBox(8, change, reset);
        var page = page(Page.KEYBOARD);
        var hint = hint(tr("settings.keyboard.hint", Icons.chord(commands, "palette.show")));
        hint.setWrapText(true);
        page.getChildren().addAll(hint, table, buttons);
    }

    private void updates() {
        row(
                Page.UPDATES,
                tr("settings.updates.auto.title"),
                tr("settings.updates.auto.desc"),
                toggle(state.checkForUpdates, on -> {
                    state.checkForUpdates = on;
                    state.saveSoon();
                }),
                "settings.checkForUpdates",
                "release version network github");
        var now = new Button(tr("settings.updates.now"));
        now.setOnAction(e -> commands.run("help.checkForUpdates"));
        Icons.command(now, commands, "help.checkForUpdates");
        action(
                Page.UPDATES,
                tr("settings.updates.check.title"),
                tr("settings.updates.check.desc"),
                now,
                "release version");
    }

    private void backup() {
        var folder = new Label(AppState.configDir().toString().replace(System.getProperty("user.home"), "~"));
        folder.getStyleClass().addAll("mono", Styles.TEXT_SMALL);
        folder.setWrapText(true);
        note(Page.BACKUP, tr("settings.backup.keptIn"), "config folder directory path location");
        note(Page.BACKUP, folder, "config folder directory path location");
        var export = new Button(tr("debugLog.export"));
        export.setOnAction(e -> commands.run("config.export"));
        Icons.command(export, commands, "config.export");
        action(
                Page.BACKUP,
                tr("settings.backup.export.title"),
                tr("settings.backup.export.desc"),
                export,
                "backup zip save copy");
        var importButton = new Button(tr("settings.backup.importButton"));
        importButton.setOnAction(e -> commands.run("config.import"));
        Icons.command(importButton, commands, "config.import");
        action(
                Page.BACKUP,
                tr("settings.backup.import.title"),
                tr("settings.backup.import.desc"),
                importButton,
                "backup zip restore load");
    }

    // ----------------------------------------------------------------------------------------- rows

    private VBox page(Page page) {
        return Objects.requireNonNull(pages.get(page));
    }

    /** A setting: its title and description on the left, its control on the right, and its palette command. */
    private void row(Page page, String title, String description, Node control, String command, String keywords) {
        addRow(page, title, description, control, command, true, false, keywords);
    }

    /** A setting whose control is too wide for the right: title and description above it. */
    private void block(Page page, String title, String description, Node control, String command, String keywords) {
        addRow(page, title, description, control, command, true, true, keywords);
    }

    /** A row that runs an action (its button runs a command): no setting of its own. */
    private void action(Page page, String title, String description, Node control, String keywords) {
        addRow(page, title, description, control, null, false, false, keywords);
    }

    private void actionBlock(Page page, String title, String description, Node control, String keywords) {
        addRow(page, title, description, control, null, false, true, keywords);
    }

    /** A paragraph that only says something. */
    private void note(Page page, String text, String keywords) {
        var label = hint(text);
        label.setWrapText(true);
        note(page, label, keywords);
    }

    private void note(Page page, Label label, String keywords) {
        label.getStyleClass().add("setting-note");
        page(page).getChildren().add(label);
        rows.add(new Row(
                page, label, new SettingsSearch.Entry("", label.getText(), page.title(), keywords), null, false));
    }

    private void addRow(
            Page page,
            String title,
            String description,
            Node control,
            @Nullable String command,
            boolean setting,
            boolean stacked,
            String keywords) {
        var name = new Label(title);
        name.getStyleClass().add("setting-title");
        name.setWrapText(true);
        if (control instanceof javafx.scene.control.Control named && !(control instanceof Label)) {
            name.setLabelFor(named); // the row's title names its control for a screen reader (ACC-01)
        }
        var desc = hint(description);
        desc.setWrapText(true);
        var text = new VBox(2, name, desc);
        Node node;
        if (stacked) {
            var box = new VBox(8, text, control);
            box.setFillWidth(true);
            node = box;
        } else {
            HBox.setHgrow(text, Priority.ALWAYS);
            text.setMinWidth(0);
            if (control instanceof Region r) {
                r.setMinWidth(Region.USE_PREF_SIZE);
            }
            var box = new HBox(16, text, control);
            box.setAlignment(Pos.CENTER_LEFT);
            node = box;
        }
        node.getStyleClass().add("setting-row");
        page(page).getChildren().add(node);
        rows.add(new Row(
                page,
                node,
                new SettingsSearch.Entry(title, description, visibleText(control), page.title(), keywords),
                command,
                setting));
    }

    /** A language by its own name ("Deutsch"); "" is the system's, named after what it resolves to. */
    static String languageName(String code) {
        var all = app.arana.i18n.Catalog.available();
        if (code.isEmpty()) {
            String system = app.arana.i18n.Catalog.resolve(
                    "", java.util.Locale.getDefault().getLanguage());
            return tr("settings.language.system", all.getOrDefault(system, system));
        }
        return all.getOrDefault(code, code);
    }

    /** An on/off switch for a boolean setting, which the keyboard and a screen reader operate (KBD-18). */
    private static ToggleSwitch toggle(boolean on, java.util.function.Consumer<Boolean> changed) {
        var toggle = new SettingSwitch();
        toggle.setSelected(on);
        toggle.selectedProperty().addListener((obs, o, n) -> changed.accept(n));
        return toggle;
    }

    /** The text a row's controls show (button and label text), so a search finds a row by it. */
    static String visibleText(Node control) {
        var text = new StringBuilder();
        if (control instanceof javafx.scene.control.Labeled labeled && labeled.getText() != null) {
            text.append(labeled.getText()).append(' ');
        }
        if (control instanceof javafx.scene.Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                text.append(visibleText(child));
            }
        }
        return text.toString();
    }

    // ----------------------------------------------------------------------------------------- search

    /** Filters every page by {@code query} and opens the page with the best match (SET-03). */
    void applySearch(String query) {
        Page best = null;
        int bestScore = 0;
        for (Page page : Page.values()) {
            pageHits.put(page, false);
        }
        for (Row row : rows) {
            int score = SettingsSearch.score(query, row.entry());
            boolean show = score > 0;
            row.node().setVisible(show);
            row.node().setManaged(show);
            if (show) {
                pageHits.put(row.page(), true);
            }
            if (score > bestScore) {
                bestScore = score;
                best = row.page();
            }
        }
        // The key bindings are a list rather than rows: the search narrows the list.
        var matched = new java.util.HashSet<Binding>();
        for (var binding : bindingEntries.entrySet()) {
            int score = SettingsSearch.score(query, binding.getValue());
            if (score > 0) {
                matched.add(binding.getKey());
                pageHits.put(Page.KEYBOARD, true);
            }
            if (score > bestScore) {
                bestScore = score;
                best = Page.KEYBOARD;
            }
        }
        bindings.setPredicate(matched::contains);
        sidebar.refresh();
        if (best != null && !query.isBlank()) {
            sidebar.getSelectionModel().select(best);
        }
    }

    // ----------------------------------------------------------------------------------------- helpers

    /**
     * Marks an editable spinner whose text is not a number in {@code [min, max]} (SET-04): the field turns red and
     * its tooltip says what it takes, instead of the value being dropped without a word.
     */
    private static <T extends Number> void validated(
            Spinner<T> spinner, double min, double max, boolean whole, String takes) {
        var editor = spinner.getEditor();
        spinner.getProperties().put(VALID, true);
        // The text's one reading, the same for the mark and for what Enter commits: digits and a dot, whatever
        // the locale, in range; anything else is null.
        java.util.function.Function<String, @Nullable Double> read = text -> parse(text, min, max, whole);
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
            Icons.name(spinner, ok ? "" : tr("settings.takes", takes));
        });
    }

    /**
     * A number typed for a setting: digits (and, unless {@code whole}, one dot) within {@code [min, max]}, else null.
     * The Settings fields and the palette's prompts read it the same way.
     */
    static @Nullable Double parse(@Nullable String text, double min, double max, boolean whole) {
        String t = text == null ? "" : text.strip();
        if (!t.matches(whole ? "\\d+" : "\\d+(\\.\\d+)?")) {
            return null;
        }
        double v = Double.parseDouble(t);
        return v >= min && v <= max ? v : null;
    }

    private static final String VALID = "arana.valid";

    private static boolean isValid(Spinner<?> spinner) {
        return !Boolean.FALSE.equals(spinner.getProperties().get(VALID));
    }

    private static Label hint(String text) {
        var l = new Label(text);
        l.getStyleClass().addAll(Styles.TEXT_MUTED, Styles.TEXT_SMALL);
        return l;
    }

    // ----------------------------------------------------------------------------------------- for tests

    Stage stage() {
        return stage;
    }

    TextField search() {
        return search;
    }

    ListView<Page> sidebar() {
        return sidebar;
    }

    List<Row> rows() {
        return List.copyOf(rows);
    }

    FilteredList<Binding> bindings() {
        return bindings;
    }

    Map<Page, Boolean> pageHits() {
        return pageHits;
    }

    /** A sidebar row: the page's icon and name, greyed when a search finds nothing on it. */
    private final class PageCell extends ListCell<Page> {
        @Override
        protected void updateItem(@Nullable Page page, boolean empty) {
            super.updateItem(page, empty);
            getStyleClass().remove("no-match");
            if (empty || page == null) {
                setText(null);
                setGraphic(null);
                return;
            }
            setText(page.title());
            var icon = new FontIcon(page.icon);
            icon.getStyleClass().add("settings-page-icon");
            setGraphic(icon);
            if (!search.getText().isBlank() && !pageHits.getOrDefault(page, true)) {
                getStyleClass().add("no-match");
            }
            Cells.styleNow(this);
        }
    }
}
