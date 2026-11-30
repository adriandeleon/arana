package app.arana.ui;

import app.arana.doc.HttpDocument;
import app.arana.doc.Sections;
import app.arana.doc.Workspace;
import app.arana.run.AppState;
import app.arana.run.History;
import app.arana.run.Runner;

import atlantafx.base.theme.PrimerDark;
import atlantafx.base.theme.PrimerLight;
import atlantafx.base.theme.Styles;

import com.editora.http.CurlExport;
import com.editora.http.CurlImport;
import com.editora.http.HttpClientService;
import com.editora.http.HttpEnvironments;
import com.editora.http.HttpExchange;
import com.editora.http.HttpFile;
import com.editora.http.HttpLayout;
import com.editora.http.history.HistoryEntries;
import com.editora.http.history.HttpHistory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import javafx.animation.KeyFrame;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.SplitPane;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.util.Duration;

import org.jspecify.annotations.Nullable;
import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.material2.Material2AL;
import org.kordamp.ikonli.material2.Material2MZ;

/** Arana's window: sidebar, request, response, command palette — and every command, each with a shortcut. */
public final class MainWindow {

    private final Stage stage;
    private final AppState state;
    private final Commands commands = new Commands();
    private final Sidebar sidebar = new Sidebar();
    private final RequestPane requestPane = new RequestPane();
    private final ResponsePane responsePane = new ResponsePane();
    private final CommandPalette palette;
    private final Runner runner;
    private final History history;
    private final MenuButton envButton = new MenuButton();
    private final Label workspaceLabel = new Label();
    private final Label statusLeft = new Label();
    private final Label statusRight = new Label();
    private final SplitPane outer;
    private final SplitPane inner;
    private final PauseTransition autosave = new PauseTransition(Duration.millis(400));
    private final PauseTransition statusFade = new PauseTransition(Duration.seconds(4));
    private final Map<String, Shown> lastExchange = new HashMap<>();
    private final Map<HttpDocument, Runnable> docListeners = new HashMap<>();
    private final Map<HttpDocument, String> sidebarShape = new HashMap<>();

    private @Nullable Workspace workspace;
    private HttpClientService.@Nullable Handle running;
    private boolean sidebarVisible = true;
    private final Scene scene;

    private record Shown(HttpExchange exchange, LocalTime at) {}

    public MainWindow(Stage stage, AppState state) {
        this.stage = stage;
        this.state = state;
        this.history = new History(History.configDir(state));
        history.setOnProblem(this::status);
        this.runner = new Runner(state, new Runner.Prompts() {
            @Override
            public Runner.Answer secrets(Path folder, List<String> reads, List<String> hosts) {
                return Dialogs.secrets(stage, folder, reads, hosts);
            }

            @Override
            public Runner.Answer scripts(Path folder) {
                return Dialogs.scripts(stage, folder);
            }
        }, () -> workspace == null ? null : Runner.projectRootFor(workspace.root()), history);
        this.palette = new CommandPalette(this::commandItems, this::requestItems, this::environmentItems);
        palette.setHistory(this::historyItems);

        inner = new SplitPane(requestPane, responsePane);
        inner.setOrientation(Orientation.HORIZONTAL);
        inner.setDividerPositions(state.editorDivider);
        outer = new SplitPane(sidebar, inner);
        outer.setDividerPositions(state.sidebarDivider);
        SplitPane.setResizableWithParent(sidebar, false);

        var main = new BorderPane(outer);
        main.setTop(topBar());
        main.setBottom(statusBar());
        var root = new StackPane(main, palette);
        scene = new Scene(root, state.windowWidth, state.windowHeight);
        scene.getStylesheets().add(Objects.requireNonNull(MainWindow.class.getResource("/app/arana/arana.css")).toExternalForm());

        registerCommands();
        commands.setSuspended(palette::isOpen);
        commands.install(scene);

        sidebar.setOnOpen(this::open);
        sidebar.setOnSend(this::send);
        sidebar.setOnRename(() -> commands.run("request.rename"));
        sidebar.setOnDelete(() -> commands.run("request.delete"));
        requestPane.setOnSend(() -> {
            if (running != null) {
                cancel();
            } else {
                send();
            }
        });
        requestPane.setOnTitleChanged(this::refreshSidebarIfShapeChanged);
        requestPane.setEmptyState(welcome());
        responsePane.setOnCopyCurl(() -> commands.run("response.copyCurl"));
        responsePane.setOnSaveBody(() -> commands.run("response.saveBody"));
        responsePane.showEmpty(cheatSheet());

        autosave.setOnFinished(e -> saveAll());
        statusFade.setOnFinished(e -> statusLeft.setText(""));
        var watcher = new Timeline(new KeyFrame(Duration.seconds(1.5), e -> checkDisk()));
        watcher.setCycleCount(Timeline.INDEFINITE);
        watcher.play();
        stage.focusedProperty().addListener((obs, o, focused) -> {
            if (focused) {
                rescan();
            }
        });

        stage.setTitle("Arana");
        stage.setScene(scene);
        stage.setOnCloseRequest(e -> shutdown());
        applyTheme();
        applyCodeFont();
        responsePane.setWrap(state.wrapResponse);
        responsePane.setLineNumbers(state.lineNumbers);
    }

    public void show() {
        stage.show();
    }

    /**
     * A scripted walk through the app that saves a screenshot at each step to {@code dir}, then quits: a smoke
     * test of the real window ({@code -Darana.tour=DIR}). It drives the app through its commands, as keys would.
     */
    public void runTour(Path dir) {
        List<Runnable> steps = List.of(
                () -> shot(dir, "1-request"),
                () -> commands.run("request.send"),
                () -> shot(dir, "2-response"),
                () -> commands.run("request.tab.headers"),
                () -> shot(dir, "3-headers"),
                () -> commands.run("palette.open"),
                () -> shot(dir, "4-palette"),
                () -> palette.hide(),
                () -> commands.run("request.tab.body"),
                () -> {
                    responsePane.select(ResponsePane.Section.BODY);
                    shot(dir, "4b-body");
                },
                () -> commands.run("request.runAll"),
                () -> shot(dir, "5-run-all"),
                () -> commands.run("history.show"),
                () -> shot(dir, "6-history"),
                () -> palette.hide(),
                () -> commands.run("settings.open"),
                () -> shot(dir, "7-settings"),
                () -> {
                    for (var w : javafx.stage.Window.getWindows().stream().toList()) {
                        if (w != stage && w instanceof Stage s) {
                            s.close();
                        }
                    }
                    state.darkMode = false;
                    applyTheme();
                    commands.run("request.next");
                },
                () -> shot(dir, "8-light"),
                () -> {
                    shutdown();
                    Platform.exit();
                });
        var timeline = new Timeline();
        for (int i = 0; i < steps.size(); i++) {
            Runnable step = steps.get(i);
            timeline.getKeyFrames().add(new KeyFrame(Duration.millis(1500 + i * 1100L), e -> step.run()));
        }
        timeline.play();
    }

    private void shot(Path dir, String name) {
        try {
            Files.createDirectories(dir);
            var target = javafx.stage.Window.getWindows().stream()
                    .filter(w -> w != stage && w.isShowing() && w instanceof Stage)
                    .map(w -> w.getScene())
                    .findFirst()
                    .orElse(scene);
            var image = target.getRoot().snapshot(null, null);
            int w = (int) image.getWidth();
            int h = (int) image.getHeight();
            var out = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            var reader = image.getPixelReader();
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    out.setRGB(x, y, reader.getArgb(x, y));
                }
            }
            javax.imageio.ImageIO.write(out, "png", dir.resolve(name + ".png").toFile());
        } catch (IOException e) {
            System.err.println("tour: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------------------------------------------- layout

    private Node topBar() {
        var brand = new Label("Arana");
        brand.getStyleClass().add("brand");
        brand.setMinWidth(Region.USE_PREF_SIZE);
        workspaceLabel.getStyleClass().addAll(Styles.TEXT_MUTED);
        workspaceLabel.setMinWidth(0);
        workspaceLabel.setMaxWidth(260);
        var search = new Button("Search or run a command…");
        search.getStyleClass().add("palette-launcher");
        search.setGraphic(new FontIcon(Material2MZ.SEARCH));
        var kbd = new Label("Ctrl+K");
        kbd.getStyleClass().add("kbd");
        search.setContentDisplay(javafx.scene.control.ContentDisplay.LEFT);
        var searchBox = new HBox(search);
        HBox.setHgrow(search, Priority.ALWAYS);
        search.setMaxWidth(Double.MAX_VALUE);
        search.setOnAction(e -> palette.show(CommandPalette.Mode.ALL));
        search.setFocusTraversable(false);
        var searchWrap = new StackPane(searchBox, kbd);
        StackPane.setAlignment(kbd, Pos.CENTER_RIGHT);
        StackPane.setMargin(kbd, new Insets(0, 8, 0, 0));
        searchWrap.setMaxWidth(520);
        searchWrap.setMinWidth(260);
        searchWrap.setPrefWidth(520);
        HBox.setHgrow(searchWrap, Priority.ALWAYS);
        envButton.getStyleClass().addAll("env-button", Styles.FLAT);
        envButton.setMinWidth(Region.USE_PREF_SIZE);
        envButton.setFocusTraversable(false);
        envButton.setOnShowing(e -> fillEnvMenu());
        var theme = new Button(null, new FontIcon(Material2AL.BRIGHTNESS_6));
        theme.getStyleClass().addAll(Styles.BUTTON_ICON, Styles.FLAT);
        theme.setFocusTraversable(false);
        theme.setOnAction(e -> commands.run("view.theme"));
        var left = new HBox(10, brand, workspaceLabel);
        left.setAlignment(Pos.CENTER_LEFT);
        left.setMinWidth(Region.USE_PREF_SIZE);
        var spacer1 = new Region();
        var spacer2 = new Region();
        HBox.setHgrow(spacer1, Priority.ALWAYS);
        HBox.setHgrow(spacer2, Priority.ALWAYS);
        var bar = new HBox(10, left, spacer1, searchWrap, spacer2, envButton, theme);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(6, 10, 6, 12));
        bar.getStyleClass().add("top-bar");
        return bar;
    }

    private Node statusBar() {
        statusLeft.getStyleClass().addAll(Styles.TEXT_SMALL);
        statusRight.getStyleClass().addAll(Styles.TEXT_SMALL, Styles.TEXT_MUTED);
        statusRight.setText("Ctrl+K commands  ·  Ctrl+P go to request  ·  Ctrl+Enter send  ·  F1 shortcuts");
        var spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        var bar = new HBox(statusLeft, spacer, statusRight);
        bar.setPadding(new Insets(3, 12, 3, 12));
        bar.getStyleClass().add("status-bar");
        return bar;
    }

    private Node welcome() {
        var title = new Label("No request selected");
        title.getStyleClass().add(Styles.TITLE_3);
        var text = new Label(workspace == null
                ? "Open a folder with .http files, or start a new one."
                : "Pick a request in the sidebar, or create one.");
        text.getStyleClass().add(Styles.TEXT_MUTED);
        var grid = shortcutGrid(List.of(
                "folder.open", "file.new", "request.new", "request.importCurl", "palette.requests", "palette.open"));
        var box = new VBox(12, title, text, grid);
        box.setAlignment(Pos.CENTER);
        return box;
    }

    private Node cheatSheet() {
        var title = new Label("Keyboard first");
        title.getStyleClass().add(Styles.TITLE_3);
        var grid = shortcutGrid(List.of(
                "request.send", "request.runAll", "palette.open", "palette.requests", "env.choose",
                "request.focusUrl", "request.cycleMethod", "request.next", "request.new", "request.duplicate",
                "request.rename", "response.copyCurl", "view.focusSidebar", "help.shortcuts"));
        var box = new VBox(14, title, grid);
        box.setAlignment(Pos.CENTER);
        return box;
    }

    private GridPane shortcutGrid(List<String> ids) {
        var grid = new GridPane(18, 8);
        grid.setAlignment(Pos.CENTER);
        int row = 0;
        for (String id : ids) {
            var c = commands.byId(id).orElse(null);
            if (c == null) {
                continue;
            }
            var name = new Label(c.title());
            name.getStyleClass().add(Styles.TEXT_MUTED);
            var key = new Label(c.shortcutText());
            key.getStyleClass().add("kbd");
            grid.addRow(row++, name, key);
        }
        return grid;
    }

    // ----------------------------------------------------------------------------------------------- commands

    private void registerCommands() {
        var c = commands;
        c.add("request.send", "Request", "Send request", "Shortcut+Enter", this::send, this::hasRequest);
        c.add("request.cancel", "Request", "Cancel request", "Esc", this::cancel, () -> running != null);
        c.add("response.backToRunAll", "Response", "Back to Run All results", "Esc", responsePane::backToRunAll,
                () -> running == null && !responsePane.isShowingRunAll() && lastRunAll);
        c.add("request.runAll", "Request", "Run all requests in this file", "Shortcut+Shift+Enter", this::runAll,
                () -> currentDoc() != null && running == null);
        c.add("palette.open", "General", "Command palette", "Shortcut+K", () -> palette.show(CommandPalette.Mode.ALL));
        c.add("palette.commands", "General", "Run a command", "Shortcut+Shift+P", () -> palette.show(CommandPalette.Mode.COMMANDS));
        c.add("palette.requests", "General", "Go to request", "Shortcut+P", () -> palette.show(CommandPalette.Mode.REQUESTS));
        c.add("env.choose", "Environment", "Choose environment", "Shortcut+E", () -> palette.show(CommandPalette.Mode.ENVIRONMENTS),
                () -> currentDoc() != null);
        c.add("env.edit", "Environment", "Edit environments (http-client.env.json)", "Shortcut+Shift+E", this::editEnvironments,
                () -> currentDoc() != null || workspace != null);
        c.add("request.new", "Request", "New request", "Shortcut+N", this::newRequest, () -> workspace != null);
        c.add("request.duplicate", "Request", "Duplicate request", "Shortcut+D", this::duplicate, this::hasRequest);
        c.add("request.rename", "Request", "Rename request", "F2", requestPane::startRename, this::hasRequest);
        c.add("request.delete", "Request", "Delete request", "Shortcut+Shift+Delete", this::deleteRequest, this::hasRequest);
        c.add("request.moveUp", "Request", "Move request up", "Alt+Shift+Up", () -> move(-1), this::hasRequest);
        c.add("request.moveDown", "Request", "Move request down", "Alt+Shift+Down", () -> move(1), this::hasRequest);
        c.add("request.prev", "Request", "Previous request", "Alt+Up", () -> step(-1), () -> workspace != null);
        c.add("request.next", "Request", "Next request", "Alt+Down", () -> step(1), () -> workspace != null);
        c.add("request.focusUrl", "Request", "Focus URL", "Shortcut+L", requestPane::focusUrl, this::hasRequest);
        c.add("request.cycleMethod", "Request", "Next method", "Shortcut+M", requestPane::cycleMethod, this::hasRequest);
        for (String m : Methods.COMMON) {
            c.add("method." + m, "Method", "Method: " + m, null, () -> requestPane.setMethod(m), this::hasRequest);
        }
        RequestPane.Section[] rs = RequestPane.Section.values();
        String[] rsNames = {"Params", "Headers", "Body", "Auth", "Options", "Scripts", "Source"};
        for (int i = 0; i < rs.length; i++) {
            RequestPane.Section s = rs[i];
            c.add("request.tab." + s.name().toLowerCase(), "Request", "Show " + rsNames[i], "Shortcut+" + (i + 1),
                    () -> requestPane.select(s), this::hasRequest);
        }
        ResponsePane.Section[] ps = ResponsePane.Section.values();
        String[] psNames = {"Body", "Headers", "Tests", "Request as sent", "Notes"};
        for (int i = 0; i < ps.length; i++) {
            ResponsePane.Section s = ps[i];
            c.add("response.tab." + s.name().toLowerCase(), "Response", "Show response " + psNames[i], "Alt+" + (i + 1),
                    () -> responsePane.select(s), () -> responsePane.shown() != null);
        }
        c.add("response.copyCurl", "Response", "Copy as cURL", "Shortcut+Shift+C", this::copyCurl,
                () -> responsePane.shown() != null);
        c.add("response.saveBody", "Response", "Save response body…", "Shortcut+Shift+S", this::saveBody,
                () -> responsePane.shown() != null && !responsePane.shown().result().failed());
        c.add("request.importCurl", "Request", "Import cURL from clipboard", "Shortcut+Shift+I", this::importCurl,
                () -> workspace != null);
        c.add("file.new", "File", "New .http file", "Shortcut+Shift+N", this::newFile, () -> workspace != null);
        c.add("file.save", "File", "Save", "Shortcut+S", this::saveAll);
        c.add("file.reload", "File", "Reload from disk", "Shortcut+R", this::reloadAll, () -> workspace != null);
        c.add("folder.open", "File", "Open folder…", "Shortcut+O", this::chooseFolder);
        c.add("view.sidebar", "View", "Toggle sidebar", "Shortcut+B", this::toggleSidebar);
        c.add("view.focusSidebar", "View", "Focus sidebar", "Shortcut+0", () -> {
            if (!sidebarVisible) {
                toggleSidebar();
            }
            sidebar.focus();
        });
        c.add("view.theme", "View", "Toggle light/dark theme", "Shortcut+Alt+T", () -> {
            state.darkMode = !state.darkMode;
            applyTheme();
            state.save();
        });
        c.add("history.show", "History", "Response history of this file", "Shortcut+H",
                () -> palette.show(CommandPalette.Mode.HISTORY), () -> currentDoc() != null);
        c.add("history.clear", "History", "Clear response history of this file", null, this::clearHistory,
                () -> currentDoc() != null);
        c.add("settings.open", "General", "Settings", "Shortcut+COMMA", this::openSettings);
        c.add("help.shortcuts", "Help", "Keyboard shortcuts", "F1", () -> palette.show(CommandPalette.Mode.COMMANDS));
        c.add("app.quit", "General", "Quit", "Shortcut+Q", () -> {
            shutdown();
            Platform.exit();
        });
    }

    private boolean lastRunAll;

    private List<CommandPalette.Item> commandItems() {
        List<CommandPalette.Item> out = new ArrayList<>();
        for (var c : commands.all()) {
            if (c.isEnabled() && !c.id().equals("request.cancel") && !c.id().equals("response.backToRunAll")) {
                out.add(new CommandPalette.Item(c.category(), c.title(), "", c.shortcutText(), null, c.action()));
            }
        }
        return out;
    }

    private List<CommandPalette.Item> requestItems() {
        List<CommandPalette.Item> out = new ArrayList<>();
        if (workspace == null) {
            return out;
        }
        for (HttpDocument doc : workspace.documents()) {
            List<HttpLayout.Layout> rs = doc.requests();
            for (int i = 0; i < rs.size(); i++) {
                HttpLayout.Layout l = rs.get(i);
                int index = i;
                out.add(new CommandPalette.Item(
                        "Request", Sections.title(l), workspace.relative(doc) + "  " + l.request().url(), "",
                        Methods.badge(l.request().method()), () -> {
                            open(doc, index);
                            sidebar.select(doc, index);
                            requestPane.focusUrl();
                        }));
            }
        }
        return out;
    }

    private List<CommandPalette.Item> environmentItems() {
        List<CommandPalette.Item> out = new ArrayList<>();
        HttpDocument doc = currentDoc();
        if (doc == null) {
            return out;
        }
        String current = runner.environment(doc);
        out.add(new CommandPalette.Item("Environment", "No environment", current.isEmpty() ? "● current" : "", "", null,
                () -> setEnvironment(doc, "")));
        for (String name : runner.envFiles(doc).names()) {
            out.add(new CommandPalette.Item("Environment", name, name.equals(current) ? "● current" : "", "", null,
                    () -> setEnvironment(doc, name)));
        }
        out.add(new CommandPalette.Item("Environment", "Edit environments…", HttpEnvironments.envDir(doc.path(), projectRoot()).toString(),
                "Ctrl+Shift+E", null, this::editEnvironments));
        return out;
    }

    // ------------------------------------------------------------------------------------------- workspace

    public void openFolder(Path folder) {
        saveAll();
        var ws = new Workspace(folder);
        try {
            ws.scan();
        } catch (IOException e) {
            Dialogs.error(stage, "Open folder", "Could not read " + folder + ": " + e.getMessage());
            return;
        }
        docListeners.forEach(HttpDocument::removeListener);
        docListeners.clear();
        workspace = ws;
        ws.documents().forEach(this::watch);
        state.rememberFolder(folder);
        state.save();
        workspaceLabel.setText(ws.name());
        workspaceLabel.setTooltip(new javafx.scene.control.Tooltip(ws.root().toString()));
        stage.setTitle(ws.name() + " — Arana");
        sidebar.setWorkspace(ws);
        requestPane.setEmptyState(welcome());
        // Reopen the last request, else the first one.
        HttpDocument reopen = null;
        int index = -1;
        for (HttpDocument d : ws.documents()) {
            if (d.path().toString().equals(state.lastRequestFile) && d.request(state.lastRequestIndex) != null) {
                reopen = d;
                index = state.lastRequestIndex;
            }
        }
        if (reopen == null && !ws.documents().isEmpty() && !ws.documents().getFirst().requests().isEmpty()) {
            reopen = ws.documents().getFirst();
            index = 0;
        }
        if (reopen != null) {
            open(reopen, index);
            sidebar.select(reopen, index);
        } else {
            requestPane.show(null, -1);
            updateEnvButton();
        }
    }

    private void watch(HttpDocument doc) {
        Runnable l = () -> {
            refreshSidebarIfShapeChanged();
            if (doc.isDirty()) {
                autosave.playFromStart();
            }
        };
        doc.addListener(l);
        docListeners.put(doc, l);
        sidebarShape.put(doc, shape(doc));
    }

    private static String shape(HttpDocument doc) {
        var sb = new StringBuilder();
        for (HttpLayout.Layout l : doc.requests()) {
            sb.append(l.request().method()).append(' ').append(Sections.title(l)).append('\n');
        }
        return sb.toString();
    }

    private void refreshSidebarIfShapeChanged() {
        if (workspace == null) {
            return;
        }
        boolean changed = false;
        for (HttpDocument d : workspace.documents()) {
            String s = shape(d);
            if (!s.equals(sidebarShape.get(d))) {
                sidebarShape.put(d, s);
                changed = true;
            }
        }
        if (changed) {
            sidebar.refresh();
        }
    }

    private void rescan() {
        if (workspace == null) {
            return;
        }
        var before = workspace.documents();
        try {
            workspace.scan();
        } catch (IOException e) {
            return;
        }
        var after = workspace.documents();
        if (!before.equals(after)) {
            after.stream().filter(d -> !docListeners.containsKey(d)).forEach(this::watch);
            sidebar.refresh();
        }
    }

    /** Picks up edits made elsewhere (Editora, git) to files with no unsaved changes here. */
    private void checkDisk() {
        if (workspace == null) {
            return;
        }
        for (HttpDocument d : workspace.documents()) {
            if (d.changedOnDisk()) {
                if (d.isDirty()) {
                    status("⚠ " + d.fileName() + " changed on disk and here — Ctrl+R reloads it, Ctrl+S keeps yours.");
                } else {
                    try {
                        d.reload();
                        status("Reloaded " + d.fileName() + " (changed on disk)");
                    } catch (IOException ignored) {
                        // deleted or unreadable: the next rescan drops it
                    }
                }
            }
        }
    }

    private void saveAll() {
        if (workspace == null) {
            return;
        }
        for (HttpDocument d : workspace.documents()) {
            if (d.isDirty()) {
                if (d.changedOnDisk()) {
                    continue; // never overwrite someone else's edit silently: see checkDisk
                }
                try {
                    d.save();
                } catch (IOException e) {
                    status("⚠ Could not save " + d.fileName() + ": " + e.getMessage());
                }
            }
        }
        sidebar.refresh();
    }

    private void reloadAll() {
        if (workspace == null) {
            return;
        }
        for (HttpDocument d : workspace.documents()) {
            try {
                d.reload();
            } catch (IOException ignored) {
                // gone: rescan handles it
            }
        }
        rescan();
        status("Reloaded from disk");
    }

    private void chooseFolder() {
        var chooser = new DirectoryChooser();
        chooser.setTitle("Open a folder of .http files");
        if (workspace != null) {
            chooser.setInitialDirectory(workspace.root().toFile());
        }
        var dir = chooser.showDialog(stage);
        if (dir != null) {
            openFolder(dir.toPath());
        }
    }

    private @Nullable Path projectRoot() {
        return workspace == null ? null : Runner.projectRootFor(workspace.root());
    }

    // --------------------------------------------------------------------------------------------- requests

    private @Nullable HttpDocument currentDoc() {
        return requestPane.document();
    }

    private boolean hasRequest() {
        HttpDocument d = currentDoc();
        return d != null && d.request(requestPane.index()) != null;
    }

    private void open(HttpDocument doc, int index) {
        requestPane.show(doc, index);
        state.lastRequestFile = doc.path().toString();
        state.lastRequestIndex = index;
        updateEnvButton();
        if (running == null) {
            Shown s = lastExchange.get(key(doc, index));
            if (s != null) {
                responsePane.showExchange(s.exchange(), s.at());
            } else if (!showSaved(doc, index) && !responsePane.isShowingRunAll()) {
                responsePane.showEmpty(cheatSheet());
            }
        }
        history.load(doc, h -> {
            updateEnvButton();
            if (running == null && currentDoc() == doc && requestPane.index() == index
                    && lastExchange.get(key(doc, index)) == null && !responsePane.isShowingRunAll()) {
                showSaved(doc, index);
            }
        });
    }

    /** Shows the newest saved response of request {@code index}, if the history has one. */
    private boolean showSaved(HttpDocument doc, int index) {
        HttpLayout.Layout l = doc.request(index);
        if (l == null) {
            return false;
        }
        HttpHistory.Response r = history.latest(doc, l.name(), index, l.request().method());
        if (r == null) {
            return false;
        }
        showStored(r);
        return true;
    }

    private void showStored(HttpHistory.Response r) {
        HistoryEntries.Restored back = HistoryEntries.fromStored(r);
        LocalTime at = java.time.Instant.ofEpochMilli(r.at()).atZone(java.time.ZoneId.systemDefault()).toLocalTime();
        responsePane.showExchange(back.exchange(), at, "from history ·");
    }

    private List<CommandPalette.Item> historyItems() {
        List<CommandPalette.Item> out = new ArrayList<>();
        HttpDocument doc = currentDoc();
        History.FileHistory h = doc == null ? null : history.get(doc);
        if (h == null) {
            return out;
        }
        var fmt = java.time.format.DateTimeFormatter.ofPattern("MMM d HH:mm:ss");
        for (HttpHistory.Response r : h.responses) {
            String when = java.time.Instant.ofEpochMilli(r.at()).atZone(java.time.ZoneId.systemDefault()).format(fmt);
            String state = r.error() != null && !r.error().isBlank() ? "ERR" : String.valueOf(r.status());
            String title = state + "  " + (r.name() != null ? r.name() : r.method() + " " + r.url());
            String env = r.environment() == null || r.environment().isEmpty() ? "" : "  · " + r.environment();
            out.add(new CommandPalette.Item("History", title, when + env + "  " + r.elapsedMs() + " ms", "",
                    Methods.badge(r.method()), () -> {
                        if (r.requestIndex() >= 0 && doc.request(r.requestIndex()) != null) {
                            requestPane.show(doc, r.requestIndex());
                            sidebar.select(doc, r.requestIndex());
                        }
                        showStored(r);
                    }));
        }
        if (out.isEmpty()) {
            out.add(new CommandPalette.Item("History", "No saved responses for " + doc.fileName(), "", "", null, () -> {}));
        }
        return out;
    }

    private void clearHistory() {
        HttpDocument doc = currentDoc();
        if (doc == null || !Dialogs.confirm(stage, "Clear history",
                "Clear the saved responses of " + doc.fileName() + "?\nThis clears them in Editora too.", "Clear")) {
            return;
        }
        history.clear(doc);
        lastExchange.keySet().removeIf(k -> k.startsWith(doc.path() + "#"));
        responsePane.showEmpty(cheatSheet());
        status("Cleared the history of " + doc.fileName());
    }

    private static String key(HttpDocument doc, int index) {
        HttpLayout.Layout l = doc.request(index);
        String name = l == null ? null : l.name();
        return doc.path() + "#" + (name != null ? name : String.valueOf(index));
    }

    private void step(int delta) {
        if (workspace == null) {
            return;
        }
        List<Sidebar.Entry> all = new ArrayList<>();
        for (HttpDocument d : workspace.documents()) {
            for (int i = 0; i < d.requests().size(); i++) {
                all.add(new Sidebar.Entry(d, i));
            }
        }
        if (all.isEmpty()) {
            return;
        }
        int at = 0;
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).doc() == currentDoc() && all.get(i).index() == requestPane.index()) {
                at = Math.floorMod(i + delta, all.size());
                break;
            }
        }
        Sidebar.Entry e = all.get(at);
        open(e.doc(), e.index());
        sidebar.select(e.doc(), e.index());
    }

    private void send() {
        HttpDocument doc = currentDoc();
        int index = requestPane.index();
        if (doc == null || doc.request(index) == null || running != null) {
            return;
        }
        saveAll();
        String title = Sections.title(doc.request(index));
        String k = key(doc, index);
        HttpFile.Parsed parsed = HttpFile.parseRequest(doc.request(index).request());
        long at = System.currentTimeMillis();
        String env = runner.environment(doc);
        responsePane.showRunning("Sending " + title + "…");
        requestPane.setRunning(true);
        lastRunAll = false;
        try {
            running = runner.run(doc, index, ex -> {
                running = null;
                requestPane.setRunning(false);
                Shown s = new Shown(ex, LocalTime.now());
                lastExchange.put(k, s);
                history.record(doc, ex, parsed, index, at, env);
                if (currentDoc() == doc && key(doc, requestPane.index()).equals(k)) {
                    responsePane.showExchange(ex, s.at());
                } else {
                    status((ex.result().failed() ? "✗ " : "✓ ") + title + " finished");
                }
            });
        } catch (RuntimeException e) {
            running = null;
            requestPane.setRunning(false);
            responsePane.showEmpty(new Label("Could not send: " + e.getMessage()));
        }
    }

    private void runAll() {
        HttpDocument doc = currentDoc();
        if (doc == null || running != null || doc.requests().isEmpty()) {
            return;
        }
        saveAll();
        int n = doc.requests().size();
        long start = System.currentTimeMillis();
        List<HttpFile.Parsed> parsed = doc.requests().stream().map(l -> HttpFile.parseRequest(l.request())).toList();
        String env = runner.environment(doc);
        requestPane.setRunning(true);
        responsePane.showRunning("Running 1 of " + n + " in " + doc.fileName() + "…");
        running = runner.runAll(doc,
                i -> Platform.runLater(() -> {
                    if (running != null) {
                        responsePane.showRunning("Running " + (i + 1) + " of " + n + " in " + doc.fileName() + "…");
                    }
                }),
                exchanges -> {
                    running = null;
                    requestPane.setRunning(false);
                    lastRunAll = true;
                    LocalTime now = LocalTime.now();
                    for (int i = 0; i < exchanges.size() && i < doc.requests().size(); i++) {
                        lastExchange.put(key(doc, i), new Shown(exchanges.get(i), now));
                        if (i < parsed.size()) {
                            history.record(doc, exchanges.get(i), parsed.get(i), i, start, env); // one Run All, one time
                        }
                    }
                    List<String> titles = doc.requests().stream().map(Sections::title).toList();
                    // Results that arrive while the palette or a dialog is up do not take the keyboard from it.
                    boolean takeFocus = !palette.isOpen() && stage.isFocused();
                    responsePane.showRunAll(doc.fileName(), exchanges, titles, System.currentTimeMillis() - start, takeFocus, ex -> {
                        int i = exchanges.indexOf(ex);
                        if (i >= 0 && doc.request(i) != null) {
                            requestPane.show(doc, i);
                            sidebar.select(doc, i);
                            updateEnvButton();
                        }
                        responsePane.showExchange(ex, now);
                    });
                });
    }

    private void cancel() {
        if (running != null) {
            running.cancel();
        }
    }

    private void newRequest() {
        HttpDocument doc = currentDoc();
        if (doc == null) {
            doc = ensureFile("requests.http");
            if (doc == null) {
                return;
            }
        }
        int i = doc.appendRequest(HttpDocument.newRequestLines("New request", "GET", "https://"));
        open(doc, i);
        sidebar.refresh();
        sidebar.select(doc, i);
        requestPane.focusUrl();
    }

    private void duplicate() {
        HttpDocument doc = currentDoc();
        HttpLayout.Layout l = doc == null ? null : doc.request(requestPane.index());
        if (l == null) {
            return;
        }
        int i = doc.duplicateRequest(requestPane.index(), Sections.title(l) + " (copy)");
        open(doc, i);
        sidebar.refresh();
        sidebar.select(doc, i);
        requestPane.focusUrl();
    }

    private void deleteRequest() {
        HttpDocument doc = currentDoc();
        int index = requestPane.index();
        HttpLayout.Layout l = doc == null ? null : doc.request(index);
        if (l == null) {
            return;
        }
        if (!Dialogs.confirm(stage, "Delete request", "Delete \"" + Sections.title(l) + "\" from " + doc.fileName()
                + "?\nIts lines are removed from the file.", "Delete")) {
            return;
        }
        doc.deleteRequest(index);
        sidebar.refresh();
        int next = Math.min(index, doc.requests().size() - 1);
        if (next >= 0) {
            open(doc, next);
            sidebar.select(doc, next);
        } else {
            requestPane.show(doc, -1);
        }
        sidebar.focus();
    }

    private void move(int direction) {
        HttpDocument doc = currentDoc();
        if (doc == null) {
            return;
        }
        int to = doc.moveRequest(requestPane.index(), direction);
        sidebar.refresh();
        open(doc, to);
        sidebar.select(doc, to);
    }

    private void newFile() {
        if (workspace == null) {
            return;
        }
        Dialogs.ask(stage, "New .http file", "File name:", "requests.http").ifPresent(name -> {
            String n = name.endsWith(".http") || name.endsWith(".rest") ? name : name + ".http";
            HttpDocument doc = ensureFile(n);
            if (doc != null && doc.requests().isEmpty()) {
                int i = doc.appendRequest(HttpDocument.newRequestLines("New request", "GET", "https://"));
                open(doc, i);
                sidebar.refresh();
                sidebar.select(doc, i);
                requestPane.focusUrl();
            }
        });
    }

    private @Nullable HttpDocument ensureFile(String name) {
        if (workspace == null) {
            return null;
        }
        Path p = workspace.root().resolve(name).normalize();
        if (!p.startsWith(workspace.root())) {
            return null;
        }
        for (HttpDocument d : workspace.documents()) {
            if (d.path().equals(p)) {
                return d;
            }
        }
        try {
            HttpDocument doc = Files.exists(p) ? HttpDocument.load(p) : HttpDocument.create(p, "");
            doc.save();
            workspace.add(doc);
            watch(doc);
            sidebar.refresh();
            return doc;
        } catch (IOException e) {
            Dialogs.error(stage, "New file", "Could not create " + p + ": " + e.getMessage());
            return null;
        }
    }

    private void importCurl() {
        String text = Clipboard.getSystemClipboard().getString();
        if (text == null || !text.strip().startsWith("curl")) {
            status("⚠ The clipboard holds no curl command");
            return;
        }
        String request;
        try {
            request = CurlImport.toHttpRequest(text);
        } catch (RuntimeException e) {
            status("⚠ Could not read that curl command: " + e.getMessage());
            return;
        }
        HttpDocument doc = currentDoc() != null ? currentDoc() : ensureFile("requests.http");
        if (doc == null) {
            return;
        }
        List<String> lines = new ArrayList<>();
        lines.add("### Imported from cURL");
        lines.addAll(List.of(request.strip().split("\n", -1)));
        lines.add("");
        int i = doc.appendRequest(lines);
        open(doc, i);
        sidebar.refresh();
        sidebar.select(doc, i);
        status("Imported a curl command into " + doc.fileName());
    }

    private void copyCurl() {
        HttpExchange ex = responsePane.shown();
        if (ex == null) {
            return;
        }
        var content = new ClipboardContent();
        content.putString(CurlExport.toCurl(ex));
        Clipboard.getSystemClipboard().setContent(content);
        status("Copied as cURL");
    }

    private void saveBody() {
        HttpExchange ex = responsePane.shown();
        if (ex == null || ex.result().failed()) {
            return;
        }
        var chooser = new FileChooser();
        chooser.setInitialFileName("response" + com.editora.http.HttpResponseFormat.extensionFor(ex.result().contentType()));
        HttpDocument doc = currentDoc();
        if (doc != null) {
            chooser.setInitialDirectory(doc.folder().toFile());
        }
        var file = chooser.showSaveDialog(stage);
        if (file == null) {
            return;
        }
        try {
            byte[] raw = ex.result().rawBody();
            Files.write(file.toPath(), raw != null ? raw : ex.result().body().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            status("Saved " + file.getName());
        } catch (IOException e) {
            Dialogs.error(stage, "Save response", e.getMessage());
        }
    }

    // ----------------------------------------------------------------------------------------- environments

    private void setEnvironment(HttpDocument doc, String env) {
        runner.setEnvironment(doc, env);
        updateEnvButton();
        status(env.isEmpty() ? "No environment" : "Environment: " + env);
    }

    private void updateEnvButton() {
        HttpDocument doc = currentDoc();
        if (doc == null) {
            envButton.setText("No environment");
            envButton.setDisable(true);
            return;
        }
        envButton.setDisable(false);
        var files = runner.envFiles(doc);
        String env = HttpEnvironments.choose(runner.environment(doc), files.names());
        envButton.setText(env.isEmpty() ? "No environment" : "● " + env);
        envButton.getStyleClass().remove("env-active");
        if (!env.isEmpty()) {
            envButton.getStyleClass().add("env-active");
        }
        if (!files.problems().isEmpty()) {
            status("⚠ " + String.join("; ", files.problems()));
        }
    }

    private void fillEnvMenu() {
        envButton.getItems().clear();
        HttpDocument doc = currentDoc();
        if (doc == null) {
            return;
        }
        var none = new MenuItem("No environment");
        none.setOnAction(e -> setEnvironment(doc, ""));
        envButton.getItems().add(none);
        for (String name : runner.envFiles(doc).names()) {
            var item = new MenuItem(name);
            item.setOnAction(e -> setEnvironment(doc, name));
            envButton.getItems().add(item);
        }
        envButton.getItems().add(new SeparatorMenuItem());
        var edit = new MenuItem("Edit environments…    Ctrl+Shift+E");
        edit.setOnAction(e -> editEnvironments());
        envButton.getItems().add(edit);
    }

    private void editEnvironments() {
        HttpDocument doc = currentDoc();
        Path dir = doc != null ? runner.envDir(doc) : workspace != null ? workspace.root() : null;
        if (dir == null) {
            return;
        }
        if (Dialogs.editEnvironments(stage, dir)) {
            updateEnvButton();
            status("Saved environments in " + dir);
        }
    }

    // ----------------------------------------------------------------------------------------------- misc

    private void toggleSidebar() {
        sidebarVisible = !sidebarVisible;
        if (sidebarVisible) {
            outer.getItems().addFirst(sidebar);
            outer.setDividerPositions(state.sidebarDivider);
        } else {
            state.sidebarDivider = outer.getDividerPositions()[0];
            outer.getItems().remove(sidebar);
        }
    }

    private void openSettings() {
        new SettingsWindow(stage, state, commands, new SettingsWindow.Hooks() {
            @Override
            public void themeChanged() {
                applyTheme();
            }

            @Override
            public void codeFontChanged() {
                applyCodeFont();
            }

            @Override
            public void responseViewChanged() {
                responsePane.setWrap(state.wrapResponse);
                responsePane.setLineNumbers(state.lineNumbers);
            }

            @Override
            public void historyPlaceChanged() {
                history.moveTo(History.configDir(state));
                HttpDocument doc = currentDoc();
                if (doc != null) {
                    open(doc, requestPane.index());
                }
                status("History is now kept in " + history.folder());
            }
        }).show();
    }

    private String codeFontSheet;

    /** The code font size, as a stylesheet of its own (CSS has no numeric variables). */
    private void applyCodeFont() {
        if (codeFontSheet != null) {
            scene.getStylesheets().remove(codeFontSheet);
        }
        String css = ".mono, .mono .text, .mono .table-cell, .code-area, .response-body .text, .response-body .lineno, "
                + ".url-field { -fx-font-size: " + state.codeFontSize + "px; }";
        codeFontSheet = "data:text/css;base64,"
                + java.util.Base64.getEncoder().encodeToString(css.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        scene.getStylesheets().add(codeFontSheet);
    }

    private void applyTheme() {
        Application.setUserAgentStylesheet(state.darkMode
                ? new PrimerDark().getUserAgentStylesheet()
                : new PrimerLight().getUserAgentStylesheet());
        scene.getRoot().getStyleClass().removeAll("dark", "light");
        scene.getRoot().getStyleClass().add(state.darkMode ? "dark" : "light");
    }

    private void status(String text) {
        statusLeft.setText(text);
        statusFade.playFromStart();
    }

    private void shutdown() {
        saveAll();
        if (sidebarVisible && outer.getDividerPositions().length > 0) {
            state.sidebarDivider = outer.getDividerPositions()[0];
        }
        if (inner.getDividerPositions().length > 0) {
            state.editorDivider = inner.getDividerPositions()[0];
        }
        state.windowWidth = stage.getWidth();
        state.windowHeight = stage.getHeight();
        state.save();
        runner.shutdown();
        history.shutdown();
    }
}
