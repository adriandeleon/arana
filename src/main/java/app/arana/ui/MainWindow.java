package app.arana.ui;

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
import javafx.scene.control.Hyperlink;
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

import app.arana.doc.FolderWatcher;
import app.arana.doc.HttpDocument;
import app.arana.doc.Sections;
import app.arana.doc.Workspace;
import app.arana.run.AppState;
import app.arana.run.History;
import app.arana.run.Io;
import app.arana.run.Runner;
import app.arana.ui.CommandRules.Rule;
import atlantafx.base.theme.Styles;
import com.editora.http.CurlExport;
import com.editora.http.CurlImport;
import com.editora.http.HttpEnvironments;
import com.editora.http.HttpExchange;
import com.editora.http.HttpLayout;
import com.editora.http.history.HistoryEntries;
import com.editora.http.history.HttpHistory;
import org.jspecify.annotations.Nullable;
import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.material2.Material2MZ;

import static app.arana.i18n.Catalog.tr;
import static app.arana.ui.Commands.when;

/** Arana's window: sidebar, request, response, command palette — and every command, each with a shortcut. */
public final class MainWindow {

    private final Stage stage;
    private final AppState state;
    private final Commands commands = new Commands();
    private final Sidebar sidebar = new Sidebar();
    private final RequestPane requestPane = new RequestPane();
    private final ResponsePane responsePane = new ResponsePane();
    /** The command palette, built the first time it opens (PERF-14). */
    private @Nullable CommandPalette palette;

    private final Runner runner;
    private final History history;
    private final MenuButton envButton = new MenuButton();
    private final Label workspaceLabel = new Label();
    /** The echo area: a click, or a screen reader's activation, opens the Message Log (WIN-16, ACC-02). */
    private final Label statusLeft = new Label() {
        @Override
        public void executeAccessibleAction(javafx.scene.AccessibleAction action, @Nullable Object... parameters) {
            if (action == javafx.scene.AccessibleAction.FIRE) {
                commands.run("view.messageLog");
            } else {
                super.executeAccessibleAction(action, parameters);
            }
        }
    };

    private final Label statusRight = new Label();
    private final SplitPane outer;
    private final SplitPane inner;
    private final PauseTransition autosave = new PauseTransition(Duration.millis(400));
    private final PauseTransition statusFade = new PauseTransition(Duration.seconds(4));
    /** Every echo message of this session, newest first (DIAG-01); the status bar's left side opens it (WIN-16). */
    private final MessageLog messageLog = new MessageLog();

    private final OverlayHost overlays;
    /** The Message Log's card, built the first time it opens (PERF-14). */
    private @Nullable MessageLogView messageLogView;

    private @Nullable DebugLogWindow debugLogWindow;
    private final UpdateCoordinator updates;
    /** The status bar's notice of a newer release, which opens its page (DIAG-09). */
    private final Hyperlink updateLink = new Hyperlink();

    private final Runnable updateListener = this::showUpdateNotice;
    /** The most responses kept in memory for reopening requests (PERF-11); older ones come back from history. */
    static final int MAX_KEPT_RESPONSES = 30;

    private final Map<String, Shown> lastExchange = new java.util.LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Shown> eldest) {
            return size() > MAX_KEPT_RESPONSES;
        }
    };
    private final FxBatcher<Path> diskEvents = new FxBatcher<>(this::onDiskChanges);
    private final javafx.beans.property.StringProperty nodeDetection =
            new javafx.beans.property.SimpleStringProperty("");
    private @Nullable FolderWatcher watcher;
    /** The open folder's project root (its VCS root), worked out off the FX thread when it opens. */
    private volatile @Nullable Path projectRoot;
    /** Counts folders asked for, so a slow scan of an earlier one is never shown over a later one. */
    private long openGeneration;
    /** Counts Reloads, so only the newest one's reads are applied. */
    private long reloadGeneration;
    /** The zoom whose sheets are being built off the FX thread; {@code zoomGeneration} drops a superseded one. */
    private @Nullable Integer zoomPending;

    private long zoomGeneration;
    /** A quit has started and is asking or checking the files: another quit request waits for its answer. */
    private boolean quitAsked;

    private boolean quitting;
    private final Map<HttpDocument, Runnable> docListeners = new HashMap<>();
    private final Map<HttpDocument, String> sidebarShape = new HashMap<>();

    private @Nullable Workspace workspace;
    private Runner.@Nullable Running running;
    private boolean sidebarVisible = true;
    private final Scene scene;

    private record Shown(HttpExchange exchange, LocalTime at) {}

    public MainWindow(Stage stage, AppState state) {
        this.stage = stage;
        this.state = state;
        this.history = new History(History.configDir(state));
        history.setOnProblem(this::warn);
        this.runner = new Runner(
                state,
                new Runner.Prompts() {
                    @Override
                    public Runner.Answer secrets(Path folder, List<String> reads, List<String> hosts) {
                        return Dialogs.secrets(stage, folder, reads, hosts);
                    }

                    @Override
                    public Runner.Answer scripts(Path folder) {
                        return Dialogs.scripts(stage, folder);
                    }
                },
                () -> projectRoot,
                history);

        inner = new SplitPane(requestPane, responsePane);
        inner.setOrientation(Orientation.HORIZONTAL);
        inner.setDividerPositions(state.editorDivider);
        outer = new SplitPane(sidebar, inner);
        outer.setDividerPositions(state.sidebarDivider);
        SplitPane.setResizableWithParent(sidebar, false);
        if (!state.sidebarVisible) { // TABS-15: hidden as it was left
            sidebarVisible = false;
            outer.getItems().remove(sidebar);
        }

        var main = new BorderPane(outer);
        topArea = new javafx.scene.layout.VBox(topBar());
        main.setTop(topArea);
        statusBarNode = statusBar();
        main.setBottom(statusBarNode);
        root = new StackPane(main);
        overlays = new OverlayHost(root);
        updates = new UpdateCoordinator(state, this::echo);
        scene = Fonts.style(new Scene(root, state.windowWidth, state.windowHeight));
        scene.focusOwnerProperty().addListener((obs, was, now) -> {
            if (now != null && isInside(now, inner)) {
                lastContentFocus = now;
            }
        });
        Appearance.setFactor(state.uiZoom);
        scene.getStylesheets().add(Appearance.appSheet(state.uiZoom)); // at the UI zoom (WIN-12)

        registerCommands();
        // The chords: the keymap chosen, then the user's own bindings (KBD-09, KBD-11).
        commands.setBindings(keybindings());
        commands.setOnPrefix(this::showPrefix);
        // The menu bar, built from the registry once every command exists (MENU-01). On Windows and Linux it sits in
        // the title bar (WIN-03): the stage style is fixed before the window first shows, so this is decided once.
        menuBar = AppMenus.build(commands, java.util.Arrays.asList(RequestPane.CONTENT_TYPES));
        headerBar = titleBarMenusUnavailable() == null && state.titleBarMenus ? buildHeaderBar(menuBar) : null;
        if (headerBar != null && !stage.isShowing()) {
            stage.initStyle(javafx.stage.StageStyle.EXTENDED);
            topArea.getChildren().addFirst(headerBar);
            stage.fullScreenProperty().addListener((o, was, full) -> placeHeaderBar(full));
        } else {
            topArea.getChildren().addFirst(menuBar);
        }
        if (settingsButton != null) {
            Icons.name(settingsButton, Icons.commandName(commands, "settings.open"));
        }
        commands.setSuspended(() -> paletteOpen() || overlays.isShowing());
        commands.setYield(FindBar::ownsKey); // Enter and Esc in a find field step and close the bar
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
        statusFade.setOnFinished(e -> {
            statusLeft.setText("");
            statusLeft.getStyleClass().removeAll("warning", "error");
        });
        updates.addListener(updateListener);
        requestPane.setCommands(commands);
        responsePane.setCommands(commands);
        paletteChord.setText(Icons.chord(commands, "palette.show"));
        if (palette != null) {
            palette.rebind(commands.bindings()); // PAL-09: its moves, its help key and its rows' chips
        }
        statusRight.setText(hints());
        requestPane.setOnUndoable(what -> status(tr(
                "status.undoable",
                what,
                commands.byId("edit.undo").map(c -> c.shortcutText()).orElse(""))));

        stage.setTitle("Arana");
        AppIcons.apply(stage);
        stage.setScene(scene);
        // The window's close request is the quit method (WIN-13): macOS's Quit arrives here too.
        stage.setOnCloseRequest(e -> {
            e.consume();
            quit();
        });
        // ICON-16: while the theme follows the system, a change of the system's scheme re-applies it.
        schemeListener = (obs, old, scheme) -> {
            if (AppState.THEME_SYSTEM.equals(state.theme)) {
                applyTheme();
            }
        };
        Platform.getPreferences()
                .colorSchemeProperty()
                .addListener(new javafx.beans.value.WeakChangeListener<>(schemeListener));
        // ACC-09: Windows' high-contrast mode switches to the high-contrast theme while it is on, and back.
        contrastListener = change -> {
            if (Appearance.WINDOWS_HIGH_CONTRAST.equals(change.getKey())) {
                applyTheme();
            }
        };
        Platform.getPreferences().addListener(new javafx.collections.WeakMapChangeListener<>(contrastListener));
        applyTheme();
        applyCodeFont();
        applyStatusBar();
        responsePane.setWrap(state.wrapResponse);
        responsePane.setLineNumbers(state.lineNumbers);
    }

    /** Re-applies a theme that follows the system; held here, listened to weakly, so a closed window goes. */
    private final javafx.beans.value.ChangeListener<javafx.application.ColorScheme> schemeListener;

    /** Follows Windows' high-contrast mode (ACC-09); held here for the same reason. */
    private final javafx.collections.MapChangeListener<String, Object> contrastListener;

    /** The title bar with the menus in it, or null when the window keeps the system's (WIN-03). */
    private final javafx.scene.layout.@Nullable HeaderBar headerBar;

    private final Node statusBarNode;

    /**
     * Why the menus can't sit in the title bar here, or null when they can: macOS keeps them in the system menu bar,
     * and a platform without JavaFX's extended window would draw the header as a second row under its own title bar.
     */
    static @Nullable String titleBarMenusUnavailable() {
        if (app.arana.Os.isMac() || !Platform.isSupported(javafx.application.ConditionalFeature.EXTENDED_WINDOW)) {
            return app.arana.i18n.Catalog.text("unavailable." + titleBarMenusReason());
        }
        return null;
    }

    /** The catalog's name for why the menus can't sit in the title bar here. */
    static String titleBarMenusReason() {
        return app.arana.Os.isMac() ? "titleBarMac" : "titleBarUnsupported";
    }

    /**
     * The title bar: the menus on the left, the window title in the middle. Its background drags the window and its
     * controls don't; the title drags too, since a title bar you can't drag by its title is a trap.
     */
    private javafx.scene.layout.HeaderBar buildHeaderBar(javafx.scene.control.MenuBar menuBar) {
        var bar = new javafx.scene.layout.HeaderBar();
        bar.getStyleClass().add("header-bar");
        bar.setLeft(menuBar);
        var title = new Label();
        title.getStyleClass().add("header-title");
        title.textProperty().bind(stage.titleProperty());
        javafx.scene.layout.HeaderBar.setDragType(title, javafx.scene.layout.HeaderDragType.DRAGGABLE);
        bar.setCenter(title);
        return bar;
    }

    /** The menu bar, built again when the chords change: its rows show them. */
    private javafx.scene.control.MenuBar menuBar;

    /** Full screen has no title bar: the menus become an ordinary row, and go back on the way out. */
    private void placeHeaderBar(boolean fullScreen) {
        var header = headerBar;
        if (header == null) {
            return;
        }
        if (fullScreen) {
            header.setLeft(null);
            topArea.getChildren().set(0, menuBar);
        } else {
            topArea.getChildren().set(0, header);
            header.setLeft(menuBar);
        }
        javafx.scene.layout.HeaderBar.setSystemButtonHeight(
                stage, fullScreen ? 0 : javafx.scene.layout.HeaderBar.USE_DEFAULT_SIZE);
    }

    javafx.scene.layout.@Nullable HeaderBar headerBar() {
        return headerBar;
    }

    Node statusBarNode() {
        return statusBarNode;
    }

    /** Shows or hides the status bar (WIN-01); the messages still reach the Message Log. */
    private void applyStatusBar() {
        statusBarNode.setVisible(state.showStatusBar);
        statusBarNode.setManaged(state.showStatusBar);
    }

    /**
     * Sets the UI zoom (WIN-12): the scaled sheets are built off the FX thread, then the theme, every window's sheet
     * and the sizes bound to the zoom switch at once. Saved with the settings.
     */
    void zoom(int percent) {
        int next = AppState.clampUiZoom(percent);
        if (next == zoomGoal()) {
            return;
        }
        // The latest choice wins: one still being built is dropped when it lands (gotchas: Io.then).
        zoomPending = next;
        long generation = ++zoomGeneration;
        Io.then(
                () -> {
                    Appearance.prepare(next);
                    return next;
                },
                p -> {
                    if (generation == zoomGeneration) {
                        zoomPending = null;
                        applyZoom(p);
                    }
                },
                e -> {
                    if (generation == zoomGeneration) {
                        zoomPending = null;
                        say("status.zoomFailed", e.getMessage());
                    }
                });
    }

    /** The zoom being built if there is one, else the one shown: what the next step in or out starts from. */
    int zoomGoal() {
        Integer pending = zoomPending;
        return pending != null ? pending : state.uiZoom;
    }

    /** Switches to {@code percent} now; {@link #zoom} builds the sheets first. FX thread. */
    void applyZoom(int percent) {
        String oldApp = Appearance.appSheet(state.uiZoom);
        state.uiZoom = AppState.clampUiZoom(percent);
        state.saveSoon();
        Appearance.setFactor(state.uiZoom);
        Appearance.swap(oldApp, Appearance.appSheet(state.uiZoom));
        applyTheme();
        applyCodeFont();
        if (settingsWindow != null) {
            settingsWindow.reload();
        }
        say("status.zoom", state.uiZoom);
    }

    /** Builds the scaled sheets for the saved zoom before the window exists: off the FX thread, at start-up. */
    public static void prepare(AppState state) {
        Appearance.prepare(state.uiZoom);
    }

    private List<CommandPalette.Item> themeItems() {
        List<CommandPalette.Item> out = new ArrayList<>();
        for (String theme : AppState.THEMES) {
            out.add(new CommandPalette.Item(
                            tr("palette.kind.theme"),
                            Appearance.label(theme),
                            theme.equals(state.theme) ? tr("palette.current") : "",
                            "",
                            null,
                            () -> setTheme(theme))
                    .current(theme.equals(state.theme)));
        }
        return out;
    }

    private List<CommandPalette.Item> zoomItems() {
        List<CommandPalette.Item> out = new ArrayList<>();
        for (int level : Appearance.levels()) {
            out.add(new CommandPalette.Item(
                            tr("palette.kind.zoom"),
                            tr("zoom.level", level),
                            level == state.uiZoom
                                    ? tr("palette.current")
                                    : level == AppState.DEFAULT_UI_ZOOM ? tr("palette.default") : "",
                            "",
                            null,
                            () -> zoom(level))
                    .current(level == state.uiZoom));
        }
        return out;
    }

    void setTheme(String theme) {
        state.theme = theme;
        state.saveSoon();
        applyTheme();
        say("status.theme", Appearance.label(theme));
    }

    /** The command registry, for the FX tests. */
    Commands commands() {
        return commands;
    }

    // ------------------------------------------------------------------------------------------ for the tests

    /** Opens request {@code index} of the workspace's file {@code file}, as the sidebar would. */
    void openRequest(Path file, int index) {
        Workspace ws = java.util.Objects.requireNonNull(workspace, "no folder is open");
        HttpDocument doc = java.util.Objects.requireNonNull(ws.get(file), "no " + file);
        open(doc, index);
        sidebar.select(doc, index);
    }

    /** Runs the palette's first row. */
    void paletteRunFirst() {
        palette().runFirst();
    }

    /** Runs the palette's row titled {@code title}. */
    void paletteRunTitled(String title) {
        palette().runTitled(title);
    }

    /** The environment chosen for the open file. */
    String chosenEnvironment() {
        HttpDocument doc = currentDoc();
        return doc == null ? "" : runner.environment(doc);
    }

    /** Fills the environment button's menu, as opening it does. */
    void fillEnvironmentMenu() {
        fillEnvMenu();
    }

    /** What the folder watcher hands over when files change on disk. */
    void onDiskChangesForTest(List<Path> changed) {
        onDiskChanges(changed);
    }

    boolean paletteOpenForTest() {
        return paletteOpen();
    }

    void paletteHideForTest() {
        palette().hide();
    }

    /** Whether the workspace has a document for {@code path}. */
    boolean workspaceHas(Path path) {
        Workspace ws = workspace;
        return ws != null && ws.get(path) != null;
    }

    /** The workspace's document for {@code path}. */
    HttpDocument workspaceDocument(Path path) {
        Workspace ws = java.util.Objects.requireNonNull(workspace, "no folder is open");
        return java.util.Objects.requireNonNull(ws.get(path), "no " + path);
    }

    RequestPane requestPane() {
        return requestPane;
    }

    ResponsePane responsePane() {
        return responsePane;
    }

    /** The Message Log's card, built on first use. */
    MessageLogView messageLogView() {
        MessageLogView view = messageLogView;
        if (view == null) {
            view = new MessageLogView(messageLog, overlays, commands);
            messageLogView = view;
        }
        return view;
    }

    /** The command palette, built on first use and put above the window's content (PERF-14). */
    private CommandPalette palette() {
        CommandPalette p = palette;
        if (p == null) {
            p = new CommandPalette(this::commandItems, this::requestItems, this::environmentItems);
            p.setHistory(this::historyItems);
            // PAL-08: the help key opens the command's row on the website's keybindings page.
            p.setHelp(id -> openUrl.accept(app.arana.AppInfo.commandDocs(id))); // PAL-08
            p.rebind(commands.bindings());
            root.getChildren().add(1, p); // above the window, below any overlay card
            palette = p;
        }
        return p;
    }

    private boolean paletteOpen() {
        return palette != null && palette.isOpen();
    }

    /** What the start-up test reads: whether the palette has been built. */
    boolean paletteBuilt() {
        return palette != null;
    }

    boolean messageLogBuilt() {
        return messageLogView != null;
    }

    private final StackPane root;

    UpdateCoordinator updates() {
        return updates;
    }

    Hyperlink updateLink() {
        return updateLink;
    }

    Label echoArea() {
        return statusLeft;
    }

    /** Brings the window up: a second launch handed its folder here (CLI-07). */
    public void bringToFront() {
        stage.setIconified(false);
        stage.toFront();
        stage.requestFocus();
    }

    public void show() {
        app.arana.DebugLog.onUncaught(this::uncaught);
        place();
        stage.show();
        if (app.arana.Os.isMac() && !appMenuInstalled) {
            // macOS: About and Settings in the application menu (ABOUT-01, WIN-15), Settings' chord in its title.
            appMenuInstalled = true;
            String done = MacAppMenu.install(
                    tr("command.help.about"),
                    () -> commands.run("help.about"),
                    () -> {
                        String chord = Icons.chord(commands, "settings.open");
                        String title = tr("command.settings.open");
                        return chord.isEmpty() ? title : title + "   " + chord;
                    },
                    () -> commands.run("settings.open"));
            java.util.logging.Logger.getLogger(MainWindow.class.getName()).fine("Application menu: " + done);
        }
        afterFirstFrame(updates::scheduleStartupCheck);
    }

    /**
     * WIN-08: puts the window where it was, when that place is still on a screen (a monitor may have gone), and
     * maximizes it if it was.
     */
    private void place() {
        if (state.windowPlaced
                && !javafx.stage.Screen.getScreensForRectangle(
                                state.windowX, state.windowY, state.windowWidth, state.windowHeight)
                        .isEmpty()) {
            stage.setX(state.windowX);
            stage.setY(state.windowY);
        }
        stage.setMaximized(state.windowMaximized);
    }

    /** Whether macOS's application menu has About and Settings already: it is installed once. */
    private boolean appMenuInstalled;

    /** The time between the tour's steps: long enough for a send and a screenshot; the test runs it faster. */
    long tourStepMillis = 1100;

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
                () -> commands.run("palette.show"),
                () -> shot(dir, "4-palette"),
                () -> palette().hide(),
                () -> commands.run("request.tab.body"),
                () -> {
                    responsePane.select(ResponsePane.Section.BODY);
                    shot(dir, "4b-body");
                },
                () -> {
                    commands.run("find.show");
                    responsePane.bodyFind().field().setText("a");
                },
                () -> shot(dir, "4c-find-body"),
                () -> {
                    responsePane.bodyFind().close();
                    commands.run("request.tab.source");
                    commands.run("find.show");
                    requestPane.sourceFind().field().setText("http");
                },
                () -> shot(dir, "4d-find-source"),
                () -> {
                    requestPane.sourceFind().close();
                    commands.run("request.tab.body");
                },
                () -> commands.run("request.runAll"),
                () -> shot(dir, "5-run-all"),
                () -> commands.run("history.show"),
                () -> shot(dir, "6-history"),
                () -> palette().hide(),
                () -> commands.run("settings.open"),
                () -> shot(dir, "7-settings"),
                () -> {
                    if (settingsWindow != null) {
                        settingsWindow.search().setText("time");
                    }
                },
                () -> shot(dir, "7-settings-search"),
                () -> {
                    if (settingsWindow != null) {
                        settingsWindow.search().clear();
                        settingsWindow.sidebar().getSelectionModel().select(SettingsWindow.Page.BACKUP);
                    }
                },
                () -> shot(dir, "7-settings-backup"),
                () -> {
                    if (settingsWindow != null) {
                        settingsWindow.sidebar().getSelectionModel().select(SettingsWindow.Page.KEYBOARD);
                    }
                },
                () -> shot(dir, "7-settings-keyboard"),
                () -> closeOtherWindows(),
                () -> commands.run("help.about"),
                () -> shot(dir, "7b-about"),
                () -> closeOtherWindows(),
                () -> commands.run("help.pauta"),
                () -> shot(dir, "7c-pauta"),
                () -> closeOtherWindows(),
                () -> {
                    warn(tr("tour.sampleWarning"));
                    commands.run("view.messageLog");
                },
                () -> shot(dir, "7d-message-log"),
                () -> overlays.hide(),
                () -> commands.run("help.debugLog"),
                () -> shot(dir, "7e-debug-log"),
                () -> {
                    commands.run("debugLog.find");
                    debugLog().findBar().field().setText("INFO");
                },
                () -> shot(dir, "7e2-debug-log-find"),
                () -> closeOtherWindows(),
                () -> commands.run("help.reportProblem"),
                () -> shot(dir, "7f-report"),
                () -> closeOtherWindows(),
                () -> commands.run("help.doctor"),
                () -> shot(dir, "7g-doctor"),
                () -> {
                    for (var w : javafx.stage.Window.getWindows().stream().toList()) {
                        if (w != stage && w instanceof Stage s) {
                            s.close();
                        }
                    }
                    state.theme = AppState.THEME_LIGHT;
                    applyTheme();
                    commands.run("request.next");
                },
                () -> shot(dir, "8-light"),
                () -> zoom(130),
                () -> shot(dir, "9-zoom-130"),
                () -> zoom(AppState.DEFAULT_UI_ZOOM),
                this::quit);
        var timeline = new Timeline();
        for (int i = 0; i < steps.size(); i++) {
            Runnable step = steps.get(i);
            timeline.getKeyFrames().add(new KeyFrame(Duration.millis(1500 + i * tourStepMillis), e -> step.run()));
        }
        timeline.play();
    }

    private void closeOtherWindows() {
        for (var w : List.copyOf(javafx.stage.Window.getWindows())) {
            if (w != stage) {
                w.hide();
            }
        }
    }

    /** Takes a screenshot on the FX thread and writes it as PNG off it; {@code arana.tourScale} scales it. */
    private void shot(Path dir, String name) {
        {
            var target = javafx.stage.Window.getWindows().stream()
                    .filter(w -> w != stage && w.isShowing() && w instanceof Stage)
                    .map(w -> w.getScene())
                    .findFirst()
                    .orElse(scene);
            // -Darana.tourScale=2: the website's and the read-me's screenshots, at twice the pixels (DOCS-18).
            double scale = Math.max(1, Double.parseDouble(System.getProperty("arana.tourScale", "1")));
            var params = new javafx.scene.SnapshotParameters();
            params.setTransform(javafx.scene.transform.Transform.scale(scale, scale));
            var image = target.getRoot().snapshot(params, null);
            Io.run(() -> writePng(image, dir, name));
        }
    }

    private static void writePng(javafx.scene.image.WritableImage image, Path dir, String name) {
        try {
            Files.createDirectories(dir);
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
        Appearance.bind(workspaceLabel.maxWidthProperty(), 260);
        var search = new Button(tr("top.search"));
        search.getStyleClass().add("palette-launcher");
        search.setGraphic(new FontIcon(Material2MZ.SEARCH));
        var kbd = paletteChord;
        kbd.getStyleClass().add("kbd");
        search.setContentDisplay(javafx.scene.control.ContentDisplay.LEFT);
        var searchBox = new HBox(search);
        HBox.setHgrow(search, Priority.ALWAYS);
        search.setMaxWidth(Double.MAX_VALUE);
        search.setOnAction(e -> palette().show(CommandPalette.Mode.ALL));
        search.setFocusTraversable(false);
        var searchWrap = new StackPane(searchBox, kbd);
        StackPane.setAlignment(kbd, Pos.CENTER_RIGHT);
        StackPane.setMargin(kbd, new Insets(0, 8, 0, 0));
        // Fixed sizes follow the UI zoom (WIN-12).
        Appearance.bind(searchWrap.maxWidthProperty(), 520);
        Appearance.bind(searchWrap.minWidthProperty(), 260);
        Appearance.bind(searchWrap.prefWidthProperty(), 520);
        HBox.setHgrow(searchWrap, Priority.ALWAYS);
        envButton.getStyleClass().addAll("env-button", Styles.FLAT);
        envButton.setMinWidth(Region.USE_PREF_SIZE);
        envButton.setFocusTraversable(false);
        envButton.setOnShowing(e -> fillEnvMenu());
        // Settings, a click away; the theme is in it, in View and on Ctrl+Alt+T.
        var settings = new Button(null, new FontIcon(Material2MZ.SETTINGS));
        settings.getStyleClass().addAll(Styles.BUTTON_ICON, Styles.FLAT, "settings-button");
        settings.setFocusTraversable(false);
        settings.setOnAction(e -> commands.run("settings.open"));
        settingsButton = settings;
        var left = new HBox(10, brand, workspaceLabel);
        left.setAlignment(Pos.CENTER_LEFT);
        left.setMinWidth(Region.USE_PREF_SIZE);
        var spacer1 = new Region();
        var spacer2 = new Region();
        HBox.setHgrow(spacer1, Priority.ALWAYS);
        HBox.setHgrow(spacer2, Priority.ALWAYS);
        var bar = new HBox(10, left, spacer1, searchWrap, spacer2, envButton, settings);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(6, 10, 6, 12));
        bar.getStyleClass().add("top-bar");
        return bar;
    }

    private @Nullable Button settingsButton;

    /** The top bar's Settings button, for the tests. */
    @Nullable
    Button settingsButton() {
        return settingsButton;
    }

    private javafx.scene.layout.VBox topArea;
    /** How links to the web are opened (the application's host services). */
    private java.util.function.Consumer<String> openUrl = url -> {};

    /** What the end of the quit runs: the toolkit's exit; a test that quits a window keeps the toolkit up. */
    private Runnable onExit = Platform::exit;

    void setOnExit(Runnable onExit) {
        this.onExit = onExit;
    }

    public void setUrlOpener(java.util.function.Consumer<String> openUrl) {
        this.openUrl = openUrl;
    }

    /** The palette's chord beside the search box, read from the registry. */
    private final Label paletteChord = new Label();

    /** The status bar's reminder of the main chords, each read from the registry, never typed in. */
    private String hints() {
        var parts = new ArrayList<String>();
        for (String[] hint : new String[][] {
            {"palette.show", "hint.commands"},
            {"palette.requests", "hint.goTo"},
            {"request.send", "hint.send"},
            {"help.shortcuts", "hint.shortcuts"}
        }) {
            String chord = Icons.chord(commands, hint[0]);
            if (!chord.isEmpty()) {
                parts.add(chord + " " + tr(hint[1]));
            }
        }
        return String.join("  ·  ", parts);
    }

    private Node statusBar() {
        // The echo area (WIN-16): one line for the last message, errors in red and warnings in amber; a click opens
        // the Message Log.
        statusLeft.getStyleClass().addAll(Styles.TEXT_SMALL, "echo-area");
        statusLeft.setAccessibleRole(javafx.scene.AccessibleRole.BUTTON);
        statusLeft.setAccessibleHelp(tr("status.showLog"));
        Appearance.bind(statusLeft.minWidthProperty(), 220);
        statusLeft.setMaxWidth(Double.MAX_VALUE);
        statusLeft.setCursor(javafx.scene.Cursor.HAND);
        statusLeft.setTooltip(new javafx.scene.control.Tooltip(tr("status.showLog")));
        statusLeft.setOnMouseClicked(e -> commands.run("view.messageLog"));
        HBox.setHgrow(statusLeft, Priority.ALWAYS);
        statusRight.getStyleClass().addAll(Styles.TEXT_SMALL, Styles.TEXT_MUTED);
        updateLink.getStyleClass().addAll(Styles.TEXT_SMALL, "update-link");
        updateLink.setVisible(false);
        updateLink.setManaged(false);
        updateLink.setOnAction(e -> {
            var release = updates.latest();
            openUrl.accept(release == null || release.url().isBlank() ? app.arana.AppInfo.RELEASES : release.url());
        });
        var bar = new HBox(12, statusLeft, updateLink, statusRight);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(3, 12, 3, 12));
        bar.getStyleClass().add("status-bar");
        return bar;
    }

    private Node welcome() {
        var title = new Label(tr("welcome.title"));
        title.getStyleClass().add(Styles.TITLE_3);
        var text = new Label(workspace == null ? tr("welcome.noFolder") : tr("welcome.pick"));
        text.getStyleClass().add(Styles.TEXT_MUTED);
        var grid = shortcutGrid(List.of(
                "folder.open", "file.new", "request.new", "request.importCurl", "palette.requests", "palette.show"));
        var box = new VBox(12, title, text, grid);
        box.setAlignment(Pos.CENTER);
        return box;
    }

    private Node cheatSheet() {
        var title = new Label(tr("cheatSheet.title"));
        title.getStyleClass().add(Styles.TITLE_3);
        var grid = shortcutGrid(List.of(
                "request.send",
                "request.runAll",
                "palette.show",
                "palette.requests",
                "env.choose",
                "request.focusUrl",
                "request.cycleMethod",
                "request.next",
                "request.new",
                "request.duplicate",
                "request.rename",
                "response.copyCurl",
                "view.focusSidebar",
                "help.shortcuts"));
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
        c.add("request.send", "Request", this::send, rule(Rule.REQUEST));
        c.add("request.cancel", "Request", this::cancel, rule(Rule.SENDING));
        c.add("response.backToRunAll", "Response", responsePane::backToRunAll, rule(Rule.BACK_TO_RUN_ALL));
        c.add("request.runAll", "Request", this::runAll, rule(Rule.FILE_IDLE));
        c.add("palette.show", "General", () -> palette().show(CommandPalette.Mode.ALL));
        c.add("palette.commands", "General", () -> palette().show(CommandPalette.Mode.COMMANDS));
        c.add("palette.requests", "General", () -> palette().show(CommandPalette.Mode.REQUESTS));
        c.add("env.choose", "Environment", () -> palette().show(CommandPalette.Mode.ENVIRONMENTS), rule(Rule.FILE));
        c.add("env.edit", "Environment", this::editEnvironments, rule(Rule.FILE_OR_FOLDER));
        c.add("request.new", "Request", this::newRequest, rule(Rule.FOLDER));
        c.add("request.duplicate", "Request", this::duplicate, rule(Rule.REQUEST));
        c.add("request.rename", "Request", requestPane::startRename, rule(Rule.REQUEST));
        c.add("request.delete", "Request", this::deleteRequest, rule(Rule.REQUEST));
        c.add("request.moveUp", "Request", () -> move(-1), rule(Rule.REQUEST));
        c.add("request.moveDown", "Request", () -> move(1), rule(Rule.REQUEST));
        c.add("request.prev", "Request", () -> step(-1), rule(Rule.FOLDER));
        c.add("request.next", "Request", () -> step(1), rule(Rule.FOLDER));
        c.add("request.focusUrl", "Request", requestPane::focusUrl, rule(Rule.REQUEST));
        c.add("request.cycleMethod", "Request", requestPane::cycleMethod, rule(Rule.REQUEST));
        for (String m : Methods.ALL) {
            c.add("method." + m, "Method", () -> requestPane.setMethod(m), rule(Rule.REQUEST));
        }
        RequestPane.Section[] rs = RequestPane.Section.values();
        for (int i = 0; i < rs.length; i++) {
            RequestPane.Section s = rs[i];
            c.add("request.tab." + s.name().toLowerCase(), "Request", () -> requestPane.select(s), rule(Rule.REQUEST));
        }
        ResponsePane.Section[] ps = ResponsePane.Section.values();
        for (int i = 0; i < ps.length; i++) {
            ResponsePane.Section s = ps[i];
            c.add(
                    "response.tab." + s.name().toLowerCase(),
                    "Response",
                    () -> responsePane.select(s),
                    rule(Rule.RESPONSE));
        }
        c.add("response.copyCurl", "Response", this::copyCurl, rule(Rule.RESPONSE));
        c.add("response.saveBody", "Response", this::saveBody, rule(Rule.BODY_TO_SAVE));
        c.add("request.importCurl", "Request", this::importCurl, rule(Rule.FOLDER));
        c.add("file.new", "File", this::newFile, rule(Rule.FOLDER));
        c.add("file.save", "File", this::saveAllForced);
        c.add("file.reload", "File", this::reloadAll, rule(Rule.FOLDER));
        c.add("folder.open", "File", this::chooseFolder);
        c.add("tool.sidebar", "View", this::toggleSidebar);
        c.add("view.focusSidebar", "View", () -> {
            if (!sidebarVisible) {
                toggleSidebar();
            }
            sidebar.focus();
        });
        c.add("view.theme", "View", () -> setTheme(isDark() ? AppState.THEME_LIGHT : AppState.THEME_DARK));
        // KBD-09, KBD-11: the keymap, and the user's own shortcuts on top of it.
        c.add("settings.language", "Settings", () -> palette().pick(tr("language.pick"), languageItems()));
        c.add("settings.keymap", "Settings", () -> palette().pick(tr("keymap.pick"), keymapItems()));
        c.add("keyboard.rebind", "Settings", () -> palette().pick(tr("keyboard.rebindPick"), bindingItems(false)));
        c.add(
                "keyboard.reset",
                "Settings",
                () -> palette().pick(tr("keyboard.resetPick"), bindingItems(true)),
                rule(Rule.OWN_SHORTCUTS));
        c.add("settings.theme", "Settings", () -> palette().pick(tr("theme.pick"), themeItems()));
        // WIN-12: the UI zoom. Ctrl+= and Ctrl+- stay free for a zoom of the response text (WIN-09).
        c.add("view.uiZoomIn", "View", () -> zoom(Appearance.in(zoomGoal())), rule(Rule.UI_ZOOM_IN));
        c.add("view.uiZoomOut", "View", () -> zoom(Appearance.out(zoomGoal())), rule(Rule.UI_ZOOM_OUT));
        c.add("view.uiZoomReset", "View", () -> zoom(AppState.DEFAULT_UI_ZOOM), rule(Rule.UI_ZOOM_RESET));
        c.add("settings.uiZoom", "Settings", () -> palette().pick(tr("zoom.pick"), zoomItems()));
        // WIN-09: the text's own zoom, the code font size every editor and the response body use, from the keyboard.
        c.add("view.textZoomIn", "View", () -> setCodeFontSize(state.codeFontSize + 1), rule(Rule.TEXT_ZOOM_IN));
        c.add("view.textZoomOut", "View", () -> setCodeFontSize(state.codeFontSize - 1), rule(Rule.TEXT_ZOOM_OUT));
        c.add(
                "view.textZoomReset",
                "View",
                () -> setCodeFontSize(AppState.DEFAULT_CODE_FONT),
                rule(Rule.TEXT_ZOOM_RESET));
        c.add("view.statusBar", "View", () -> {
            state.showStatusBar = !state.showStatusBar;
            state.saveSoon();
            applyStatusBar();
            status(tr(state.showStatusBar ? "status.statusBarShown" : "status.statusBarHidden"));
        });
        c.add(
                "view.titleBarMenus",
                "View",
                () -> {
                    state.titleBarMenus = !state.titleBarMenus;
                    state.saveSoon();
                    status(tr(state.titleBarMenus ? "status.menusIn" : "status.menusBelow"));
                },
                when(() -> titleBarMenusUnavailable() == null, MainWindow::titleBarMenusReason));
        c.add("history.show", "History", () -> palette().show(CommandPalette.Mode.HISTORY), rule(Rule.FILE));
        c.add("history.clear", "History", this::clearHistory, rule(Rule.FILE));
        c.add("settings.open", "General", this::openSettings);
        // ACC-06: the keys move from area to area: the sidebar, the request, the response, and round.
        c.add("view.nextArea", "View", () -> focusArea(1));
        c.add("view.previousArea", "View", () -> focusArea(-1));
        // PAL-06, QOPEN-06: the keymap's line and page moves in the palette and pickers' lists, which read them from
        // the keymap; as commands they can be rebound, and run nowhere else, so they are always greyed here.
        for (String move : List.of("nav.lineDown", "nav.lineUp", "nav.pageDown", "nav.pageUp")) {
            c.add(move, "General", () -> {}, rule(Rule.LISTS_ONLY));
        }
        // DOCS-08: the keyboard reference is the keybinding editor, searchable, every command with its category and
        // key.
        c.add("help.shortcuts", "Help", () -> openSettingsAt(SettingsWindow.Page.KEYBOARD));
        // About and the Pauta window (ABOUT-01, PWIN-01), and the pages their links open: each a command, so the
        // palette reaches them (KBD-01, PWIN-04).
        c.add("help.about", "Help", () -> new AboutDialog(commands, environment(), stage, updates).show());
        c.add("help.pauta", "Help", () -> new PautaWindow(commands, openUrl, stage).show());
        c.add("help.pautaRules", "Help", () -> openUrl.accept(app.arana.AppInfo.pautaUrl()));
        c.add("help.pautaDocs", "Help", () -> openUrl.accept(app.arana.AppInfo.PAUTA_DOCS));
        c.add("help.copyDetails", "Help", () -> copyText(environment(), tr("status.copiedDetails")));
        c.add(
                "help.copyPauta",
                "Help",
                () -> copyText(
                        PautaWindow.markdown(app.arana.PautaConformance.exceptions()), tr("status.copiedPauta")));
        c.add("help.license", "Help", () -> openUrl.accept(app.arana.AppInfo.LICENSE));
        c.add("help.documentation", "Help", () -> openUrl.accept(app.arana.AppInfo.DOCUMENTATION)); // DOCS-06
        // Diagnostics (DIAG-01, DIAG-03, DIAG-06, DIAG-10): each a command, in the palette and the Help menu.
        c.add("help.checkForUpdates", "Help", () -> updates.checkNow(true));
        c.add("view.messageLog", "Help", () -> messageLogView().show());
        c.add("messageLog.copy", "Message Log", () -> {
            var listed = messageLogView().listed();
            copyText(MessageLogView.asText(listed), tr("status.copiedMessages", listed.size()));
        });
        c.add("messageLog.clear", "Message Log", () -> {
            messageLog.clear();
            if (messageLogView != null) {
                messageLogView.refresh();
            }
        });
        c.add("help.debugLog", "Help", () -> debugLog().show());
        // DIAG-07: the Doctor checks Node.js, Java and the folders Arana reads and writes, off the FX thread.
        c.add("help.doctor", "Help", () -> {
            String nodePath = state.nodePath;
            java.nio.file.Path config = app.arana.run.AppState.configDir();
            java.nio.file.Path historyDir = history.folder();
            java.nio.file.Path folder = workspace == null ? null : workspace.root();
            new DoctorWindow(() -> app.arana.run.Doctor.run(nodePath, config, historyDir, folder), openUrl, stage)
                    .show();
        });
        // FIND-04: Find opens the bar over the text in hand, or steps to the next match when it is open.
        c.add("find.show", "Edit", this::find, rule(Rule.TEXT));
        c.add("find.next", "Edit", () -> step(true), rule(Rule.FIND_OPEN));
        c.add("find.previous", "Edit", () -> step(false), rule(Rule.FIND_OPEN));
        c.add("debugLog.refresh", "Debug Log", () -> debugLog().refresh(), rule(Rule.DEBUG_LOG));
        c.add("debugLog.copy", "Debug Log", () -> debugLog().copy(), rule(Rule.DEBUG_LOG));
        c.add("debugLog.clear", "Debug Log", () -> debugLog().clear(), rule(Rule.DEBUG_LOG));
        c.add("debugLog.export", "Debug Log", () -> debugLog().export(), rule(Rule.DEBUG_LOG));
        c.add(
                "debugLog.find",
                "Debug Log", // the window binds Ctrl+F itself: these chords do not reach its scene
                () -> debugLog().find(),
                rule(Rule.DEBUG_LOG));
        c.add(
                "help.reportProblem",
                "Help",
                () -> new ReportProblemWindow(state, environment(), stage, openUrl, this::echo).show());
        c.add("help.homepage", "Help", () -> openUrl.accept(app.arana.AppInfo.HOMEPAGE));
        c.add("help.releases", "Help", () -> openUrl.accept(app.arana.AppInfo.RELEASES));
        // The Body tab's buttons and rows, the rows of the header and param tables, and the Settings buttons:
        // each is a command, so the keys and the palette reach what the mouse does (KBD-01).
        c.add("request.formatJson", "Request", requestPane::formatJson, rule(Rule.REQUEST));
        c.add("request.bodyFromFile", "Request", requestPane::chooseBodyFile, rule(Rule.BODY_FROM_FILE));
        for (String[] t : RequestPane.CONTENT_TYPES) {
            c.add("request.contentType." + t[0], "Request", () -> requestPane.setContentType(t[2]), rule(Rule.REQUEST));
        }
        c.add("request.removeRow", "Request", requestPane::removeFocusedRow, rule(Rule.ROW));
        c.add("request.toggleRow", "Request", requestPane::toggleFocusedRow, rule(Rule.ROW));
        c.add("edit.undo", "Edit", this::undo, rule(Rule.UNDO));
        // SET-06: every setting the Settings window shows has a command that flips it or asks for its value.
        c.add("settings.codeFontSize", "Settings", this::askCodeFontSize);
        c.add("view.wrapResponse", "View", () -> {
            state.wrapResponse = !state.wrapResponse;
            state.saveSoon();
            applyResponseView();
            status(tr(state.wrapResponse ? "status.wrapOn" : "status.wrapOff"));
        });
        c.add("view.lineNumbers", "View", () -> {
            state.lineNumbers = !state.lineNumbers;
            state.saveSoon();
            applyResponseView();
            status(tr(state.lineNumbers ? "status.lineNumbersOn" : "status.lineNumbersOff"));
        });
        c.add("settings.scriptTimeout", "Settings", this::askScriptTimeout);
        c.add("history.share", "History", () -> {
            state.shareHistoryWithEditora = !state.shareHistoryWithEditora;
            state.saveSoon();
            moveHistory();
        });
        c.add("settings.checkForUpdates", "Settings", () -> {
            state.checkForUpdates = !state.checkForUpdates;
            state.saveSoon();
            status(tr(state.checkForUpdates ? "status.updateChecksOn" : "status.updateChecksOff"));
        });
        c.add("config.export", "Settings", this::exportSettings);
        c.add("config.import", "Settings", this::importSettings);
        c.add("node.choose", "Settings", this::chooseNode);
        c.add("node.detect", "Settings", this::detectNode);
        c.add(
                "trust.remove",
                "Settings",
                () -> palette().pick(tr("trust.pick"), trustedFolderItems()),
                rule(Rule.TRUSTED));
        c.add("app.quit", "General", this::quit);
    }

    private boolean lastRunAll;

    private List<CommandPalette.Item> commandItems() {
        List<CommandPalette.Item> out = new ArrayList<>();
        // PAL-02: every registered command, with its description; one that can't run now is greyed, with why.
        for (var c : commands.all()) {
            out.add(new CommandPalette.Item(
                    c.category(),
                    c.title(),
                    "",
                    c.shortcutText(),
                    null,
                    c.action(),
                    c.description(),
                    c.isEnabled() ? null : c.whyNot(),
                    c.id(), // KBD-06: found by the words of its id; PAL-08: the help key opens its page
                    false));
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
                        tr("category.request"),
                        Sections.title(l),
                        workspace.relative(doc) + "  " + l.request().url(),
                        "",
                        l.request().method(),
                        () -> {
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
        out.add(new CommandPalette.Item(
                        tr("palette.kind.environment"),
                        tr("env.none"),
                        current.isEmpty() ? tr("palette.currentMark") : "",
                        "",
                        null,
                        () -> setEnvironment(doc, ""))
                .current(current.isEmpty()));
        for (String name : envNames(doc)) {
            out.add(new CommandPalette.Item(
                            tr("palette.kind.environment"),
                            name,
                            name.equals(current) ? tr("palette.currentMark") : "",
                            "",
                            null,
                            () -> setEnvironment(doc, name))
                    .current(name.equals(current)));
        }
        out.add(new CommandPalette.Item(
                tr("palette.kind.environment"),
                tr("env.edit"),
                "http-client.env.json",
                Icons.chord(commands, "env.edit"),
                null,
                this::editEnvironments));
        return out;
    }

    // ------------------------------------------------------------------------------------------- workspace

    /** Opens {@code folder} with {@code file}'s first request open, as a launch that names the file asks (CLI-06). */
    public void openFolderAt(Path folder, Path file) {
        state.lastRequestFile = file.toAbsolutePath().normalize().toString();
        state.lastRequestIndex = 0;
        openFolder(folder);
    }

    /** Opens {@code folder}: its files are read off the FX thread, then shown; a watcher follows its changes. */
    public void openFolder(Path folder) {
        saveAll();
        say("status.opening", folder.getFileName());
        long generation = ++openGeneration;
        Io.then(
                () -> {
                    var ws = new Workspace(folder);
                    ws.scan();
                    Path root = Runner.projectRootFor(folder);
                    return java.util.Map.entry(ws, root);
                },
                opened -> {
                    if (generation != openGeneration) {
                        return; // another folder was asked for since: that one wins (PERF-03)
                    }
                    projectRoot = opened.getValue();
                    showWorkspace(opened.getKey());
                    opened.getKey().problems().forEach(problem -> warn("⚠ " + problem)); // PERF-12
                },
                e -> Dialogs.error(stage, tr("folder.openTitle"), tr("folder.readFailed", folder, e.getMessage())));
    }

    private void showWorkspace(Workspace ws) {
        docListeners.forEach(HttpDocument::removeListener);
        docListeners.clear();
        sidebarShape.clear();
        lastExchange.clear();
        runner.forgetFolder();
        history.forgetFolder();
        if (watcher != null) {
            watcher.close();
            watcher = null;
        }
        workspace = ws;
        ws.documents().forEach(this::watch);
        Path folder = ws.root();
        Io.run(() -> {
            try {
                var w = new FolderWatcher(folder, diskEvents::offer);
                Platform.runLater(() -> {
                    if (workspace == ws && !quitting) {
                        watcher = w;
                    } else {
                        w.close();
                    }
                });
            } catch (java.io.IOException e) {
                Platform.runLater(() -> say("status.cannotWatch", folder, e.getMessage()));
            }
        });
        state.rememberFolder(folder);
        state.saveSoon();
        workspaceLabel.setText(ws.name());
        workspaceLabel.setTooltip(new javafx.scene.control.Tooltip(ws.root().toString()));
        updateTitle();
        sidebar.setWorkspace(ws);
        requestPane.setEmptyState(welcome());
        status("");
        // Reopen the last request, else the first one.
        HttpDocument reopen = null;
        int index = -1;
        for (HttpDocument d : ws.documents()) {
            if (d.path().toString().equals(state.lastRequestFile) && d.request(state.lastRequestIndex) != null) {
                reopen = d;
                index = state.lastRequestIndex;
            }
        }
        if (reopen == null
                && !ws.documents().isEmpty()
                && !ws.documents().getFirst().requests().isEmpty()) {
            reopen = ws.documents().getFirst();
            index = 0;
        }
        if (reopen != null) {
            open(reopen, index);
            sidebar.reveal(reopen, index); // after the queued rebuild of the tree, not against the old one
        } else {
            requestPane.show(null, -1);
            updateEnvButton();
        }
        if (tourDir != null) {
            runTour(tourDir);
            tourDir = null;
        }
    }

    private @Nullable Path tourDir;

    /** Runs the tour once the folder is shown (it is read in the background). */
    public void tourWhenOpen(Path dir) {
        if (workspace != null) {
            runTour(dir);
        } else {
            tourDir = dir;
        }
    }

    /**
     * A command's gate from its rule (QUAL-05): {@link CommandRules} decides from what this window answers, and gives
     * the reason when the command can't run.
     */
    private Commands.Gate rule(Rule rule) {
        return when(() -> CommandRules.why(rule, rules) == null, () -> {
            String why = CommandRules.why(rule, rules);
            return why == null ? "" : why;
        });
    }

    /** What {@link CommandRules} asks about this window, each answer read when a rule needs it. */
    private final CommandRules.Context rules = new CommandRules.Context() {
        @Override
        public boolean folderOpen() {
            return workspace != null;
        }

        @Override
        public boolean fileOpen() {
            return currentDoc() != null;
        }

        @Override
        public boolean requestOpen() {
            return hasRequest();
        }

        @Override
        public boolean sending() {
            return running != null;
        }

        @Override
        public boolean responseShown() {
            return responsePane.shown() != null;
        }

        @Override
        public boolean responseFailed() {
            var shown = responsePane.shown();
            return shown != null && shown.result().failed();
        }

        @Override
        public boolean showingRunAll() {
            return responsePane.isShowingRunAll();
        }

        @Override
        public boolean runAllDone() {
            return lastRunAll;
        }

        @Override
        public boolean graphQlRequest() {
            return requestPane.isGraphQl();
        }

        @Override
        public boolean rowFocused() {
            return requestPane.hasFocusedRow();
        }

        @Override
        public boolean findBarOpen() {
            return openFindBar() != null;
        }

        @Override
        public boolean textToFind() {
            return findTarget() != null;
        }

        @Override
        public boolean debugLogOpen() {
            return MainWindow.this.debugLogOpen();
        }

        @Override
        public boolean undoable() {
            HttpDocument doc = currentDoc();
            return doc != null && doc.undoLabel().isPresent();
        }

        @Override
        public int uiZoom() {
            return state.uiZoom;
        }

        @Override
        public double codeFontSize() {
            return state.codeFontSize;
        }

        @Override
        public boolean ownShortcuts() {
            return !state.keybindings.isEmpty();
        }

        @Override
        public boolean trustedFolders() {
            return !state.trustedFolders.isEmpty();
        }
    };

    /** TABS-10: the window's title names the open file, its folder and the app, with ● while the file is unsaved. */
    void updateTitle() {
        Workspace ws = workspace;
        HttpDocument doc = currentDoc();
        String title = ws == null
                ? app.arana.AppInfo.NAME
                : doc == null
                        ? tr("window.title", ws.name())
                        : tr("window.titleFile", doc.isDirty() ? "● " : "", doc.fileName(), ws.name());
        if (!title.equals(stage.getTitle())) {
            stage.setTitle(title);
        }
    }

    private void watch(HttpDocument doc) {
        Runnable l = () -> {
            refreshSidebarIfShapeChanged(doc);
            if (doc.isDirty()) {
                autosave.playFromStart();
            }
            updateTitle();
        };
        doc.addListener(l);
        docListeners.put(doc, l);
        sidebarShape.put(doc, shape(doc));
    }

    private static String shape(HttpDocument doc) {
        var sb = new StringBuilder();
        for (HttpLayout.Layout l : doc.requests()) {
            sb.append(l.request().method())
                    .append(' ')
                    .append(Sections.title(l))
                    .append('\n');
        }
        return sb.toString();
    }

    /** Refreshes the sidebar when {@code doc}'s requests (methods, titles, count) changed: only that file is looked at. */
    private void refreshSidebarIfShapeChanged(HttpDocument doc) {
        String s = shape(doc);
        if (!s.equals(sidebarShape.get(doc))) {
            sidebarShape.put(doc, s);
            sidebar.requestRefresh();
        }
    }

    private void refreshSidebarIfShapeChanged() {
        HttpDocument doc = currentDoc();
        if (doc != null) {
            refreshSidebarIfShapeChanged(doc);
        }
    }

    /**
     * Files that changed on disk, from the watcher (in batches, PERF-07): a new .http file is read and added, a
     * deleted one dropped, a changed one read again unless it has unsaved edits here, and a changed env file makes
     * every file's environments read again. All reading happens off the FX thread.
     */
    private void onDiskChanges(List<Path> changed) {
        Workspace ws = workspace;
        if (ws == null || quitting) {
            return;
        }
        requestPane.flushEdits();
        boolean envChanged = false;
        for (Path p : new java.util.LinkedHashSet<>(changed)) {
            if (Workspace.isEnvFile(p)) {
                envChanged = true;
                continue;
            }
            if (!Workspace.isRequestFile(p)) {
                continue;
            }
            Path path = p.toAbsolutePath().normalize();
            HttpDocument doc = ws.get(path);
            if (doc != null && doc.isDirty()) {
                Io.then(
                        () -> HttpDocument.Stamp.of(path),
                        now -> {
                            if (doc.differsFrom(now) && doc.isDirty()) {
                                warn(changedBoth(doc.fileName()));
                            }
                        },
                        e -> {});
                continue;
            }
            Io.then(
                    // One read, laid out there too: the FX thread only swaps it in (PERF-01).
                    () -> java.nio.file.Files.isRegularFile(path) ? HttpDocument.DiskText.read(path) : null,
                    disk -> {
                        if (workspace != ws) {
                            return;
                        }
                        HttpDocument known = ws.get(path);
                        if (disk == null) {
                            if (known != null && !known.isDirty()) {
                                ws.remove(known);
                                Runnable l = docListeners.remove(known);
                                if (l != null) {
                                    known.removeListener(l);
                                }
                                sidebar.requestRefresh();
                            }
                        } else if (known == null) {
                            HttpDocument added = HttpDocument.of(path, disk); // read and laid out off the FX thread
                            ws.add(added);
                            watch(added);
                            sidebar.requestRefresh();
                        } else if (!known.isDirty() && known.differsFrom(disk.stamp())) {
                            known.applyDisk(disk);
                            say("status.reloadedChanged", known.fileName());
                        }
                    },
                    e -> {});
        }
        if (envChanged) {
            runner.forgetEnvironments();
            updateEnvButton();
        }
    }

    /**
     * Saves every file with unsaved edits, off the FX thread (PERF-01). A file that changed on disk since it was
     * read is not written over: the user is told, and decides with Reload or Save.
     */
    private void saveAll() {
        requestPane.flushEdits();
        if (workspace == null) {
            return;
        }
        for (HttpDocument d : workspace.documents()) {
            if (!d.isDirty()) {
                continue;
            }
            var job = d.saveJob();
            Io.then(
                    () -> HttpDocument.Stamp.of(d.path()),
                    now -> {
                        if (d.differsFrom(now)) { // a file that is gone has no stamp (size -1): it is written again
                            warn(changedBoth(d.fileName()));
                            return;
                        }
                        Io.then(
                                job::write,
                                stamp -> {
                                    d.saved(job, stamp);
                                    sidebar.refreshMarks(); // the unsaved mark goes; the tree's shape is the same
                                    updateTitle();
                                },
                                e -> say("status.saveFailed", d.fileName(), e.getMessage()));
                    },
                    e -> {});
        }
    }

    /** The message for a file changed both on disk and here, with the reload and save chords from the registry. */
    private String changedBoth(String file) {
        return tr(
                "status.changedBoth",
                file,
                Icons.commandName(commands, "file.reload"),
                Icons.commandName(commands, "file.save"));
    }

    /** Ctrl+S: saves every file, keeping this app's version of a file that also changed on disk. */
    private void saveAllForced() {
        requestPane.flushEdits();
        if (workspace == null) {
            return;
        }
        for (HttpDocument d : workspace.documents()) {
            if (!d.isDirty()) {
                continue;
            }
            Io.then(
                    () -> HttpDocument.Stamp.of(d.path()),
                    now -> {
                        // Writing over a file another program changed throws its changes away: ask first (CONF-01).
                        if (d.differsFrom(now) && !Dialogs.confirm(stage, Questions.replaceOnDisk(d.fileName()))) {
                            return;
                        }
                        var job = d.saveJob();
                        Io.then(
                                job::write,
                                stamp -> {
                                    d.saved(job, stamp);
                                    sidebar.refreshMarks();
                                    updateTitle();
                                    say("status.saved", d.fileName());
                                },
                                e -> say("status.saveFailed", d.fileName(), e.getMessage()));
                    },
                    e -> {});
        }
    }

    /** Reads every file again from disk. Unsaved edits are lost, so the user is asked first when there are any (CONF-01). */
    private void reloadAll() {
        requestPane.flushEdits();
        Workspace ws = workspace;
        if (ws == null) {
            return;
        }
        List<HttpDocument> dirty =
                ws.documents().stream().filter(HttpDocument::isDirty).toList();
        if (!dirty.isEmpty()
                && !Dialogs.confirm(
                        stage,
                        Questions.reload(
                                dirty.stream().map(HttpDocument::fileName).toList()))) {
            return;
        }
        long generation = ++reloadGeneration;
        for (HttpDocument d : ws.documents()) {
            Path path = d.path();
            String asked = d.text();
            Io.then(
                    () -> HttpDocument.DiskText.read(path),
                    disk -> {
                        // Only the newest Reload's reads apply (PERF-03), and never over edits typed after it was asked
                        // for.
                        if (generation == reloadGeneration && (d.text().equals(asked) || !d.isDirty())) {
                            d.applyDisk(disk);
                        }
                    },
                    e -> {});
        }
        say("status.reloaded");
    }

    private void chooseFolder() {
        var chooser = new DirectoryChooser();
        chooser.setTitle(tr("chooser.openFolder"));
        if (workspace != null) {
            chooser.setInitialDirectory(workspace.root().toFile());
        }
        var dir = Choosers.folder(chooser, stage);
        if (dir != null) {
            openFolder(dir.toPath());
        }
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
        updateTitle();
        // The response view is drawn once: from memory, else from the history once it is loaded (PERF-06).
        boolean historyLoaded = history.get(doc) != null;
        if (running == null) {
            Shown s = lastExchange.get(key(doc, index));
            if (s != null) {
                responsePane.showExchange(s.exchange(), s.at());
            } else if (!(historyLoaded && showSaved(doc, index)) && !responsePane.isShowingRunAll()) {
                responsePane.showEmpty(cheatSheet());
            }
        }
        history.load(doc, h -> {
            updateEnvButton();
            if (!historyLoaded
                    && running == null
                    && currentDoc() == doc
                    && requestPane.index() == index
                    && lastExchange.get(key(doc, index)) == null
                    && !responsePane.isShowingRunAll()) {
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
        HttpHistory.Response r =
                history.latest(doc, l.name(), index, l.request().method());
        if (r == null) {
            return false;
        }
        showStored(r);
        return true;
    }

    /** Which stored response is being restored; a send, or a later restore, makes an earlier one stale. */
    private long storedGeneration;

    /** Shows a stored response: rebuilt from the history off the FX thread (its body can be 1 MB, PERF-01). */
    private void showStored(HttpHistory.Response r) {
        long mine = ++storedGeneration;
        Io.then(
                () -> HistoryEntries.fromStored(r),
                back -> {
                    if (mine != storedGeneration || running != null) {
                        return; // a newer response is on its way
                    }
                    LocalTime at = java.time.Instant.ofEpochMilli(r.at())
                            .atZone(java.time.ZoneId.systemDefault())
                            .toLocalTime();
                    responsePane.showExchange(back.exchange(), at, "from history ·");
                },
                e -> say("status.cannotShowStored", e.getMessage()));
    }

    private List<CommandPalette.Item> historyItems() {
        List<CommandPalette.Item> out = new ArrayList<>();
        HttpDocument doc = currentDoc();
        History.FileHistory h = doc == null ? null : history.get(doc);
        if (doc == null || h == null) {
            return out;
        }
        var fmt = java.time.format.DateTimeFormatter.ofPattern("MMM d HH:mm:ss");
        for (HttpHistory.Response r : h.responses) {
            String when = java.time.Instant.ofEpochMilli(r.at())
                    .atZone(java.time.ZoneId.systemDefault())
                    .format(fmt);
            String state = r.error() != null && !r.error().isBlank() ? "ERR" : String.valueOf(r.status());
            String title = state + "  " + (r.name() != null ? r.name() : r.method() + " " + r.url());
            String env = r.environment() == null || r.environment().isEmpty() ? "" : "  · " + r.environment();
            out.add(new CommandPalette.Item(
                    tr("palette.kind.history"),
                    title,
                    tr("history.detail", when, env, r.elapsedMs()),
                    "",
                    r.method(),
                    () -> {
                        if (r.requestIndex() >= 0 && doc.request(r.requestIndex()) != null) {
                            requestPane.show(doc, r.requestIndex());
                            sidebar.select(doc, r.requestIndex());
                        }
                        showStored(r);
                    }));
        }
        if (out.isEmpty()) {
            out.add(new CommandPalette.Item(
                    tr("palette.kind.history"), tr("history.none", doc.fileName()), "", "", null, () -> {}));
        }
        return out;
    }

    private void clearHistory() {
        HttpDocument doc = currentDoc();
        if (doc == null || !Dialogs.confirm(stage, Questions.clearHistory(doc.fileName()))) {
            return;
        }
        history.clear(doc);
        lastExchange.keySet().removeIf(k -> k.startsWith(doc.path() + "#"));
        responsePane.showEmpty(cheatSheet());
        say("status.historyCleared", doc.fileName());
    }

    private static String key(HttpDocument doc, int index) {
        HttpLayout.Layout l = doc.request(index);
        String name = l == null ? null : l.name();
        return doc.path() + "#" + (name != null ? name : String.valueOf(index));
    }

    /** Opens the next ({@code +1}) or previous ({@code -1}) request, across files: only the neighbours are looked at. */
    private void step(int delta) {
        if (workspace == null) {
            return;
        }
        List<HttpDocument> docs = workspace.documents();
        if (docs.isEmpty()) {
            return;
        }
        HttpDocument doc = currentDoc();
        int d = doc == null ? -1 : docs.indexOf(doc);
        int i = doc == null ? -1 : requestPane.index();
        if (doc != null
                && d >= 0
                && i + delta >= 0
                && i + delta < doc.requests().size()) {
            open(doc, i + delta);
            sidebar.select(doc, i + delta);
            return;
        }
        // Into the next (or previous) file that has requests, wrapping around.
        for (int k = 1; k <= docs.size(); k++) {
            HttpDocument next = docs.get(Math.floorMod((d < 0 ? (delta > 0 ? -1 : 0) : d) + delta * k, docs.size()));
            int n = next.requests().size();
            if (n > 0) {
                int at = delta > 0 ? 0 : n - 1;
                open(next, at);
                sidebar.select(next, at);
                return;
            }
        }
    }

    private void send() {
        requestPane.flushEdits();
        HttpDocument doc = currentDoc();
        int index = requestPane.index();
        if (doc == null || doc.request(index) == null || running != null) {
            return;
        }
        saveAll();
        HttpLayout.Layout layout = java.util.Objects.requireNonNull(doc.request(index));
        String title = Sections.title(layout);
        String k = key(doc, index);
        long at = System.currentTimeMillis();
        storedGeneration++; // a saved response still being restored must not cover this one
        String env = runner.environment(doc);
        responsePane.showRunning(tr("send.sending", title));
        requestPane.setRunning(true);
        lastRunAll = false;
        try {
            // The request is parsed off the FX thread (PERF-01); the history gets what was sent.
            running = runner.run(doc, index, (parsed, ex) -> {
                running = null;
                requestPane.setRunning(false);
                Shown s = new Shown(ex, LocalTime.now());
                lastExchange.put(k, s);
                history.record(doc, ex, parsed, index, at, env);
                if (currentDoc() == doc && key(doc, requestPane.index()).equals(k)) {
                    responsePane.showExchange(ex, s.at());
                } else {
                    echo(
                            tr(ex.result().failed() ? "status.finishedFailed" : "status.finishedOk", title),
                            ex.result().failed() ? MessageLog.Severity.WARNING : MessageLog.Severity.INFO);
                }
            });
        } catch (RuntimeException e) {
            running = null;
            requestPane.setRunning(false);
            responsePane.showEmpty(new Label(tr("send.failed", e.getMessage())));
        }
    }

    private void runAll() {
        requestPane.flushEdits();
        HttpDocument doc = currentDoc();
        if (doc == null || running != null || doc.requests().isEmpty()) {
            return;
        }
        saveAll();
        int n = doc.requests().size();
        long start = System.currentTimeMillis();
        storedGeneration++;
        String env = runner.environment(doc);
        requestPane.setRunning(true);
        responsePane.showRunning(tr("runAll.running", 1, n, doc.fileName()));
        var progress = new FxBatcher<Integer>(started -> {
            if (running != null) {
                int i = started.getLast(); // only the newest matters
                responsePane.showRunning(tr("runAll.running", i + 1, n, doc.fileName()));
            }
        });
        running = runner.runAll(doc, progress::offer, (parsed, exchanges) -> {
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
            boolean takeFocus = !paletteOpen() && stage.isFocused();
            responsePane.showRunAll(
                    doc.fileName(), exchanges, titles, System.currentTimeMillis() - start, takeFocus, ex -> {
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
            ensureFile("requests.http", this::appendNewRequest);
        } else {
            appendNewRequest(doc);
        }
    }

    private void appendNewRequest(HttpDocument doc) {
        int i = doc.appendRequest(HttpDocument.newRequestLines(tr("request.newName"), "GET", "https://"));
        open(doc, i);
        sidebar.reveal(doc, i);
        requestPane.focusUrl();
    }

    private void duplicate() {
        HttpDocument doc = currentDoc();
        HttpLayout.Layout l = doc == null ? null : doc.request(requestPane.index());
        if (doc == null || l == null) {
            return;
        }
        int i = doc.duplicateRequest(requestPane.index(), Sections.title(l) + " (copy)");
        open(doc, i);
        sidebar.reveal(doc, i);
        requestPane.focusUrl();
    }

    private void deleteRequest() {
        HttpDocument doc = currentDoc();
        int index = requestPane.index();
        HttpLayout.Layout l = doc == null ? null : doc.request(index);
        if (doc == null || l == null) {
            return;
        }
        if (!Dialogs.confirm(stage, Questions.deleteRequest(Sections.title(l), doc.fileName()))) {
            return;
        }
        doc.deleteRequest(index);
        int next = Math.min(index, doc.requests().size() - 1);
        if (next >= 0) {
            open(doc, next);
            sidebar.reveal(doc, next);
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
        open(doc, to);
        sidebar.reveal(doc, to);
    }

    private void newFile() {
        if (workspace == null) {
            return;
        }
        Dialogs.ask(stage, tr("file.newTitle"), tr("file.newPrompt"), "requests.http")
                .ifPresent(name -> {
                    String n = name.endsWith(".http") || name.endsWith(".rest") ? name : name + ".http";
                    ensureFile(n, doc -> {
                        if (doc.requests().isEmpty()) {
                            appendNewRequest(doc);
                        } else {
                            open(doc, 0);
                            sidebar.reveal(doc, 0);
                        }
                    });
                });
    }

    /** Finds or creates {@code name} in the folder (written off the FX thread), then hands it to {@code then}. */
    private void ensureFile(String name, java.util.function.Consumer<HttpDocument> then) {
        if (workspace == null) {
            return;
        }
        Workspace ws = workspace;
        Path p = ws.root().resolve(name).normalize();
        if (!p.startsWith(ws.root())) {
            return;
        }
        HttpDocument known = ws.get(p);
        if (known != null) {
            then.accept(known);
            return;
        }
        Io.then(
                () -> {
                    if (java.nio.file.Files.exists(p)) {
                        return HttpDocument.load(p);
                    }
                    HttpDocument created = HttpDocument.create(p, "");
                    var job = created.saveJob();
                    created.saved(job, job.write());
                    return created;
                },
                doc -> {
                    if (workspace != ws) {
                        return;
                    }
                    HttpDocument again = ws.get(p);
                    if (again == null) {
                        ws.add(doc);
                        watch(doc);
                        sidebar.requestRefresh();
                        again = doc;
                    }
                    then.accept(again);
                },
                e -> Dialogs.error(stage, tr("file.newErrorTitle"), tr("file.createFailed", p, e.getMessage())));
    }

    /** The longest curl command Import takes from the clipboard. */
    static final int MAX_CURL_CHARS = 1024 * 1024;

    private void importCurl() {
        String text = Clipboard.getSystemClipboard().getString();
        if (text == null || !text.strip().startsWith("curl")) {
            warn(tr("curl.none"));
            return;
        }
        if (text.length() > MAX_CURL_CHARS) {
            warn(tr("curl.tooLarge", MAX_CURL_CHARS / 1024));
            return; // PERF-12: what won't fit in a .http request isn't read in
        }
        Io.then(
                () -> CurlImport.toHttpRequest(text),
                request -> {
                    if (currentDoc() == null) {
                        ensureFile("requests.http", d -> appendImported(d, request));
                    } else {
                        appendImported(currentDoc(), request);
                    }
                },
                e -> fail(tr("curl.readFailed", e.getMessage())));
    }

    private void appendImported(HttpDocument doc, String request) {
        List<String> lines = new ArrayList<>();
        lines.add("### Imported from cURL");
        lines.addAll(List.of(request.strip().split("\n", -1)));
        lines.add("");
        int i = doc.appendRequest(lines);
        open(doc, i);
        sidebar.reveal(doc, i);
        status(tr("curl.imported", doc.fileName()));
    }

    private void copyCurl() {
        HttpExchange ex = responsePane.shown();
        if (ex == null) {
            return;
        }
        // The command quotes the whole request body: built off the FX thread (PERF-01), copied on it.
        Io.then(
                () -> CurlExport.toCurl(ex),
                curl -> {
                    var content = new ClipboardContent();
                    content.putString(curl);
                    Clipboard.getSystemClipboard().setContent(content);
                    status(tr("curl.copied"));
                },
                e -> fail(tr("curl.copyFailed", e.getMessage())));
    }

    private void saveBody() {
        HttpExchange ex = responsePane.shown();
        if (ex == null || ex.result().failed()) {
            return;
        }
        var chooser = new FileChooser();
        chooser.setTitle(tr("chooser.saveBody"));
        chooser.setInitialFileName("response"
                + com.editora.http.HttpResponseFormat.extensionFor(ex.result().contentType()));
        HttpDocument doc = currentDoc();
        if (doc != null) {
            chooser.setInitialDirectory(doc.folder().toFile());
        }
        var file = Choosers.save(chooser, stage);
        if (file == null) {
            return;
        }
        byte[] raw = ex.result().rawBody();
        String text = ex.result().body();
        Io.then(
                // Encoding a body of up to 50 MB is work for the background thread too (PERF-01).
                () -> Files.write(
                        file.toPath(), raw != null ? raw : text.getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                done -> say("status.saved", file.getName()),
                e -> Dialogs.error(stage, tr("response.saveTitle"), String.valueOf(e.getMessage())));
    }

    // ----------------------------------------------------------------------------------------- environments

    private void setEnvironment(HttpDocument doc, String env) {
        runner.setEnvironment(doc, env);
        updateEnvButton();
        status(env.isEmpty() ? tr("env.none") : tr("status.environment", env));
    }

    private void updateEnvButton() {
        HttpDocument doc = currentDoc();
        if (doc == null) {
            envButton.setText(tr("env.none"));
            envButton.setDisable(true);
            return;
        }
        envButton.setDisable(false);
        var files = runner.cachedEnv(doc);
        if (files == null) {
            runner.loadEnv(doc, () -> {
                if (currentDoc() == doc && runner.cachedEnv(doc) != null) {
                    updateEnvButton();
                }
            });
            return;
        }
        String env = HttpEnvironments.choose(runner.environment(doc), files.names());
        envButton.setText(env.isEmpty() ? tr("env.none") : "● " + env);
        envButton.getStyleClass().remove("env-active");
        if (!env.isEmpty()) {
            envButton.getStyleClass().add("env-active");
        }
        if (!files.problems().isEmpty()) {
            warn("⚠ " + String.join("; ", files.problems()));
        }
    }

    private List<String> envNames(HttpDocument doc) {
        var files = runner.cachedEnv(doc);
        return files == null ? List.of() : files.names();
    }

    private void fillEnvMenu() {
        envButton.getItems().clear();
        HttpDocument doc = currentDoc();
        if (doc == null) {
            return;
        }
        var none = new MenuItem(tr("env.none"));
        none.setOnAction(e -> setEnvironment(doc, ""));
        envButton.getItems().add(none);
        for (String name : envNames(doc)) {
            var item = new MenuItem(name);
            item.setOnAction(e -> setEnvironment(doc, name));
            envButton.getItems().add(item);
        }
        envButton.getItems().add(new SeparatorMenuItem());
        // A row like the menu bar's: title, then the chord in the keyboard color from the registry (MENU-15).
        envButton.getItems().add(AppMenus.row(commands, "env.edit", tr("env.edit")));
    }

    /** Edits the env files: read, checked and written off the FX thread, shown in the dialog on it. */
    private void editEnvironments() {
        HttpDocument doc = currentDoc();
        Path root = workspace == null ? null : workspace.root();
        if (doc == null && root == null) {
            return;
        }
        Io.then(
                () -> Dialogs.EnvTexts.read(doc != null ? runner.envDir(doc) : Objects.requireNonNull(root)),
                current -> Dialogs.editEnvironments(stage, current)
                        .ifPresent(edited -> Io.then(
                                () -> {
                                    edited.write();
                                    return edited.dir();
                                },
                                dir -> {
                                    runner.forgetEnvironments();
                                    updateEnvButton();
                                    status(tr("env.saved", dir));
                                },
                                e -> Dialogs.error(stage, tr("env.title"), tr("env.saveFailed", e.getMessage())))),
                e -> Dialogs.error(stage, tr("env.title"), tr("env.readFailed", e.getMessage())));
    }

    // ----------------------------------------------------------------------------------------------- misc

    private void toggleSidebar() {
        sidebarVisible = !sidebarVisible;
        if (sidebarVisible) {
            outer.getItems().addFirst(sidebar);
            outer.setDividerPositions(state.sidebarDivider);
        } else {
            state.sidebarDivider = outer.getDividerPositions()[0];
            // TABS-19: hiding the sidebar while it has the keys gives them back to where they were in the content.
            Node owner = scene.getFocusOwner();
            boolean hadFocus = owner != null && isInside(owner, sidebar);
            outer.getItems().remove(sidebar);
            if (hadFocus) {
                Node back = lastContentFocus;
                if (back != null && back.getScene() == scene && isInside(back, inner)) {
                    back.requestFocus();
                } else {
                    requestPane.requestFocus();
                }
            }
        }
        state.sidebarVisible = sidebarVisible; // TABS-15
        state.saveSoon();
    }

    /** Moves the keys {@code step} areas on: the sidebar (while it shows), the request, the response (ACC-06). */
    private void focusArea(int step) {
        List<Node> areas = new ArrayList<>();
        if (sidebarVisible) {
            areas.add(sidebar);
        }
        areas.add(requestPane);
        areas.add(responsePane);
        Node owner = scene.getFocusOwner();
        int current = -1;
        for (int i = 0; i < areas.size(); i++) {
            if (owner != null && isInside(owner, areas.get(i))) {
                current = i;
            }
        }
        Node next = areas.get(CommandRules.nextArea(current, areas.size(), step));
        if (next == sidebar) {
            sidebar.focus();
        } else if (next == requestPane) {
            requestPane.focusUrl();
        } else {
            responsePane.focusContent();
        }
    }

    /** The content's last focus owner, outside the sidebar: where keys go back to when it hides (TABS-19). */
    private @Nullable Node lastContentFocus;

    private static boolean isInside(Node node, Node ancestor) {
        for (Node n = node; n != null; n = n.getParent()) {
            if (n == ancestor) {
                return true;
            }
        }
        return false;
    }

    /** The Settings window while it is open, so an import can show what it changed. */
    private @Nullable SettingsWindow settingsWindow;

    /** Settings, open at {@code page}: brought forward when it is open already. */
    private void openSettingsAt(SettingsWindow.Page page) {
        if (settingsWindow == null) {
            openSettings();
        }
        SettingsWindow window = settingsWindow;
        if (window != null) {
            window.sidebar().getSelectionModel().select(page);
            window.stage().toFront();
        }
    }

    private void openSettings() {
        var window = new SettingsWindow(stage, state, commands, new SettingsWindow.Hooks() {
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
                applyResponseView();
            }

            @Override
            public javafx.beans.property.StringProperty nodeDetection() {
                return nodeDetection;
            }

            @Override
            public boolean removeTrusted(String folder) {
                return MainWindow.this.removeTrusted(folder);
            }

            @Override
            public void historyPlaceChanged() {
                moveHistory();
            }

            @Override
            public void zoomChanged(int percent) {
                zoom(percent);
            }

            @Override
            public void statusBarChanged() {
                applyStatusBar();
            }

            @Override
            public void keymapChanged(String id) {
                setKeymap(id);
            }

            @Override
            public void rebind(String id) {
                MainWindow.this.rebind(id);
            }

            @Override
            public void resetBinding(String id) {
                MainWindow.this.resetBinding(id);
            }
        });
        settingsWindow = window;
        window.stage().showingProperty().addListener((obs, was, showing) -> {
            if (!showing && settingsWindow == window) {
                settingsWindow = null;
            }
        });
        window.show();
    }

    @Nullable
    SettingsWindow settingsWindow() {
        return settingsWindow;
    }

    private void applyResponseView() {
        responsePane.setWrap(state.wrapResponse);
        responsePane.setLineNumbers(state.lineNumbers);
    }

    /** History moves with the sharing setting: Editora's folder or Arana's own. */
    private void moveHistory() {
        history.moveTo(History.configDir(state));
        HttpDocument doc = currentDoc();
        if (doc != null) {
            open(doc, requestPane.index());
        }
        say("status.historyFolder", history.folder());
    }

    /** The window a chooser or a question belongs to: the focused one (Settings, when it is open), else this one. */
    private javafx.stage.Window focusedWindow() {
        return javafx.stage.Window.getWindows().stream()
                .filter(javafx.stage.Window::isFocused)
                .findFirst()
                .orElse(stage);
    }

    /** {@code settings.codeFontSize}: asks for the size (SET-06); a value out of range changes nothing. */
    private void askCodeFontSize() {
        String now = state.codeFontSize == Math.rint(state.codeFontSize)
                ? String.valueOf((long) state.codeFontSize)
                : String.valueOf(state.codeFontSize);
        Dialogs.ask(focusedWindow(), tr("codeFont.title"), tr("codeFont.prompt"), now)
                .ifPresent(typed -> {
                    Double v = SettingsWindow.parse(typed, AppState.MIN_CODE_FONT, AppState.MAX_CODE_FONT, false);
                    if (v == null) {
                        warn(tr("codeFont.invalid", typed));
                        return;
                    }
                    state.codeFontSize = v;
                    state.saveSoon();
                    applyCodeFont();
                    status(tr("codeFont.set", typed));
                });
    }

    /** Sets the code font size, the text's zoom (WIN-09), within its range, and says so. */
    private void setCodeFontSize(double size) {
        state.codeFontSize = Math.max(AppState.MIN_CODE_FONT, Math.min(AppState.MAX_CODE_FONT, Math.rint(size)));
        state.saveSoon();
        applyCodeFont();
        status(tr("codeFont.set", (long) state.codeFontSize));
    }

    /** {@code settings.scriptTimeout}: asks for the seconds (SET-06); a value out of range changes nothing. */
    private void askScriptTimeout() {
        Dialogs.ask(
                        focusedWindow(),
                        tr("scriptTimeout.title"),
                        tr("scriptTimeout.prompt"),
                        String.valueOf(state.scriptTimeoutSeconds))
                .ifPresent(typed -> {
                    Double v =
                            SettingsWindow.parse(typed, AppState.MIN_SCRIPT_TIMEOUT, AppState.MAX_SCRIPT_TIMEOUT, true);
                    if (v == null) {
                        warn(tr("scriptTimeout.invalid", typed));
                        return;
                    }
                    state.scriptTimeoutSeconds = v.intValue();
                    state.saveSoon();
                    status(tr("scriptTimeout.set", state.scriptTimeoutSeconds));
                });
    }

    /** {@code config.export}: the config folder to a timestamped .zip the user names (SET-12), written off FX. */
    private void exportSettings() {
        var chooser = new FileChooser();
        chooser.setTitle(tr("chooser.exportSettings"));
        chooser.setInitialFileName(app.arana.run.ConfigBackup.defaultName(java.time.LocalDateTime.now()));
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(tr("chooser.zip"), "*.zip"));
        var file = Choosers.save(chooser, focusedWindow());
        if (file == null) {
            return;
        }
        Path zip = file.toPath();
        Io.then(
                () -> {
                    state.save(); // what the export holds is what is set now
                    return app.arana.run.ConfigBackup.export(AppState.configDir(), zip);
                },
                n -> status(tr("settings.exported", zip.getFileName())),
                e -> fail(tr("settings.exportFailed", e.getMessage())));
    }

    /** {@code config.import}: reads an export off FX, asks which parts to take, then applies them here (SET-12). */
    private void importSettings() {
        var chooser = new FileChooser();
        chooser.setTitle(tr("chooser.importSettings"));
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(tr("chooser.zip"), "*.zip"));
        var file = Choosers.open(chooser, focusedWindow());
        if (file != null) {
            importSettings(file.toPath());
        }
    }

    void importSettings(Path zip) {
        String name = String.valueOf(zip.getFileName());
        Io.then(
                () -> app.arana.run.ConfigBackup.read(zip),
                scan -> {
                    if (scan.available().isEmpty()) {
                        warn(tr("settings.importEmpty", name));
                        return;
                    }
                    applyImport(scan, Dialogs.importParts(focusedWindow(), name, scan.available()), name);
                },
                e -> warn(tr("settings.importFailed", name, e.getMessage())));
    }

    /** Copies the chosen parts into the running app and shows them: theme, font, views, history, Settings. */
    void applyImport(
            app.arana.run.ConfigBackup.Scan scan, java.util.Set<app.arana.run.ConfigBackup.Part> parts, String name) {
        if (parts.isEmpty()) {
            return;
        }
        boolean shared = state.shareHistoryWithEditora;
        int zoomHere = state.uiZoom;
        app.arana.run.ConfigBackup.apply(scan.state(), state, parts);
        // A new zoom goes through zoom(), which scales the sheets off the FX thread first (PERF-01).
        int zoomThere = state.uiZoom;
        state.uiZoom = zoomHere;
        zoom(zoomThere);
        state.saveSoon();
        applyTheme();
        applyCodeFont();
        applyResponseView();
        if (shared != state.shareHistoryWithEditora) {
            moveHistory();
        }
        if (settingsWindow != null) {
            settingsWindow.reload();
        }
        status(tr("settings.imported", parts.size(), name));
    }

    private String codeFontSheet;

    /** The code font size, as a stylesheet of its own (CSS has no numeric variables). */
    private void applyCodeFont() {
        if (codeFontSheet != null) {
            scene.getStylesheets().remove(codeFontSheet);
        }
        String css = ".mono, .mono .text, .mono .table-cell, .code-area, .response-body .text, .response-body .lineno, "
                + ".url-field { -fx-font-size: " + state.codeFontSize * state.uiZoom / 100.0 + "px; }";
        codeFontSheet = "data:text/css;base64,"
                + java.util.Base64.getEncoder().encodeToString(css.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        scene.getStylesheets().add(codeFontSheet);
    }

    /** The bindings in effect: the keymap chosen, then the user's own on top (KBD-11). */
    private app.arana.keys.Keybindings keybindings() {
        return new app.arana.keys.Keybindings(
                app.arana.keys.Keymap.load(state.keymap), state.keybindings, app.arana.Os.isMac());
    }

    /**
     * Applies a change of keymap or of the user's bindings at once: the registry dispatches the new chords, and what
     * shows chords (the menus, the palette hint, the status bar's hints, the buttons' tooltips) reads them again.
     */
    void applyKeybindings() {
        commands.setBindings(keybindings());
        MacAppMenu.refresh(); // the Settings item's title shows the new chord
        var fresh = AppMenus.build(commands, java.util.Arrays.asList(RequestPane.CONTENT_TYPES));
        var header = headerBar;
        if (header != null && header.getLeft() == menuBar) {
            header.setLeft(fresh);
        } else {
            int at = topArea.getChildren().indexOf(menuBar);
            if (at >= 0) {
                topArea.getChildren().set(at, fresh);
            }
        }
        menuBar = fresh;
        paletteChord.setText(Icons.chord(commands, "palette.show"));
        statusRight.setText(hints());
        if (settingsButton != null) {
            Icons.name(settingsButton, Icons.commandName(commands, "settings.open"));
        }
        requestPane.setCommands(commands);
        responsePane.setCommands(commands);
        state.saveSoon();
        if (settingsWindow != null) {
            settingsWindow.reload();
        }
    }

    /** Picks the keymap the chords come from (KBD-09): the user's own bindings stay on top. */
    void setKeymap(String id) {
        state.keymap = id;
        applyKeybindings();
        say("status.keymap", app.arana.keys.Keymap.load(id).name());
    }

    /** Asks for new keys for command {@code id} and makes them the user's own binding (KBD-11). */
    void rebind(String id) {
        commands.byId(id).ifPresent(c -> {
            String chord = Dialogs.captureChord(focusedWindow(), id, c.title(), commands.bindings(), commands);
            if (chord == null) {
                return;
            }
            state.keybindings.put(id, chord);
            applyKeybindings();
            status(
                    chord.isEmpty()
                            ? c.title() + " has no shortcut now"
                            : c.title() + ": " + commands.bindings().label(id));
        });
    }

    /** Gives command {@code id} back the keymap's chord. */
    void resetBinding(String id) {
        if (state.keybindings.remove(id) != null) {
            applyKeybindings();
            status(commands.byId(id).map(Commands.Command::title).orElse(id) + ": the keymap's shortcut again");
        }
    }

    /** The languages to pick from: the system's, then each bundled one by its own name. */
    private List<CommandPalette.Item> languageItems() {
        List<CommandPalette.Item> out = new ArrayList<>();
        List<String> codes = new ArrayList<>();
        codes.add("");
        codes.addAll(app.arana.i18n.Catalog.available().keySet());
        for (String code : codes) {
            out.add(new CommandPalette.Item(
                            tr("language.kind"),
                            SettingsWindow.languageName(code),
                            code.equals(state.language) ? tr("palette.current") : "",
                            "",
                            null,
                            () -> {
                                state.language = code;
                                state.saveSoon();
                                status(tr("language.restart", SettingsWindow.languageName(code)));
                            })
                    .current(code.equals(state.language)));
        }
        return out;
    }

    private List<CommandPalette.Item> keymapItems() {
        List<CommandPalette.Item> out = new ArrayList<>();
        for (String id : app.arana.keys.Keymap.PRESETS) {
            out.add(new CommandPalette.Item(
                            tr("palette.kind.keymap"),
                            app.arana.keys.Keymap.load(id).name(),
                            id.equals(state.keymap) ? tr("palette.current") : "",
                            "",
                            null,
                            () -> setKeymap(id))
                    .current(id.equals(state.keymap)));
        }
        return out;
    }

    /** Every command, to pick one to change the shortcut of, or (with {@code changed}) one the user rebound. */
    private List<CommandPalette.Item> bindingItems(boolean changed) {
        List<CommandPalette.Item> out = new ArrayList<>();
        for (var c : commands.all()) {
            if (changed && !state.keybindings.containsKey(c.id())) {
                continue;
            }
            String id = c.id();
            out.add(new CommandPalette.Item(
                    c.category(),
                    c.title(),
                    "",
                    c.shortcutText(),
                    null,
                    changed ? () -> resetBinding(id) : () -> rebind(id)));
        }
        return out;
    }

    /** The keys of a chord typed so far ("C-x …"), in the echo area while the rest is awaited; nothing logged. */
    private void showPrefix(String prefix) {
        if (!prefix.isEmpty()) {
            statusFade.stop();
            statusLeft.getStyleClass().removeAll("warning", "error");
        }
        statusLeft.setText(prefix);
    }

    /** Whether the theme in effect is dark: the one chosen, or the system's when it follows the system. */
    boolean isDark() {
        return Appearance.isDark(theme(), Platform.getPreferences().getColorScheme());
    }

    /** The theme in effect: high contrast while Windows asks for it (ACC-09), else the one chosen. */
    String theme() {
        return Appearance.effective(state.theme, Appearance.systemHighContrast());
    }

    private void applyTheme() {
        boolean dark = isDark();
        Application.setUserAgentStylesheet(Appearance.userAgent(dark, state.uiZoom));
        Appearance.highContrast(AppState.THEME_HIGH_CONTRAST.equals(theme()), scene);
        scene.getRoot().getStyleClass().removeAll("dark", "light");
        scene.getRoot().getStyleClass().add(dark ? "dark" : "light");
        if (stage.getStyle() == javafx.stage.StageStyle.EXTENDED) {
            // The system's window buttons sit on our title bar: they must know whether it is light or dark.
            javafx.scene.layout.HeaderBar.setSystemColorScheme(
                    stage, dark ? javafx.application.ColorScheme.DARK : javafx.application.ColorScheme.LIGHT);
        }
    }

    /**
     * Posts the message {@code key} names, with the severity its key gives (MLOG-05): a {@code status.*} key whose
     * last word holds {@code fail} or {@code error} is an error, one with {@code cannot} or {@code invalid} a warning.
     */
    private void say(String key, @Nullable Object... args) {
        echo(tr(key, args), MessageLog.severityOf(key));
    }

    private void status(String text) {
        echo(text, MessageLog.Severity.INFO);
    }

    /** A warning the app has before the window is up, such as a shared config folder (CLI-08). */
    public void warnAtStart(String text) {
        warn(text);
    }

    private void warn(String text) {
        echo(text, MessageLog.Severity.WARNING);
    }

    private void fail(String text) {
        echo(text, MessageLog.Severity.ERROR);
    }

    /**
     * Every message for the user goes through here (WIN-16): the echo area shows it, styled by its severity, and the
     * Message Log keeps it (DIAG-01). It never takes the focus or waits for an answer.
     */
    void echo(String text, MessageLog.Severity severity) {
        statusLeft.setText(text);
        statusLeft.getStyleClass().removeAll("warning", "error");
        switch (severity) {
            case WARNING -> statusLeft.getStyleClass().add("warning");
            case ERROR -> statusLeft.getStyleClass().add("error");
            case INFO -> {}
        }
        messageLog.add(text, severity, LocalTime.now());
        MessageLogView view = messageLogView;
        if (view != null && view.isShowing()) {
            view.refresh();
        }
        statusFade.playFromStart();
    }

    /** The status bar's notice of a newer release (DIAG-09): its version, and a click opens its page. */
    private void showUpdateNotice() {
        var release = updates.latest();
        boolean show = updates.state() == UpdateCoordinator.State.AVAILABLE && release != null;
        updateLink.setText(release == null ? "" : app.arana.AppInfo.NAME + " " + release.version() + " is available");
        updateLink.setVisible(show);
        updateLink.setManaged(show);
    }

    /** Runs {@code work} once, after the window's first frame has been laid out (PERF-15). */
    public void afterFirstFrame(Runnable work) {
        var once = new Runnable() {
            boolean done;

            @Override
            public void run() {
                if (done) {
                    return;
                }
                done = true;
                Platform.runLater(() -> scene.removePostLayoutPulseListener(this));
                work.run();
            }
        };
        scene.addPostLayoutPulseListener(once);
    }

    private @Nullable Node focusOwner() {
        return stage.getScene() == null ? null : stage.getScene().getFocusOwner();
    }

    /**
     * Which find bar Find opens (FIND-04): the request's, for the text in hand, while the focus is in the request
     * pane; else the response's, for the tab showing, when a response is shown; else the request's. Null when there
     * is no text to search.
     */
    private @Nullable FindBar findTarget() {
        Node focus = focusOwner();
        if (hasRequest() && FindBar.within(focus, requestPane)) {
            FindBar here = requestPane.findBar(focus);
            if (here != null) {
                return here;
            }
        }
        if (responsePane.isShowingResult()) {
            return responsePane.findBar();
        }
        return hasRequest() ? requestPane.findBar(focus) : null;
    }

    private void find() {
        FindBar bar = findTarget();
        if (bar != null) {
            bar.openOrNext();
        }
    }

    /** The open find bar F3 steps: the one by the focus, else an open one in the focused pane, else any open one. */
    private @Nullable FindBar openFindBar() {
        Node focus = focusOwner();
        List<FindBar> all = new ArrayList<>(requestPane.findBars());
        all.addAll(responsePane.findBars());
        return all.stream()
                .filter(b -> b.isOpen() && b.holds(focus))
                .findFirst()
                .or(() -> all.stream()
                        .filter(b -> b.isOpen()
                                && (FindBar.within(focus, requestPane)
                                        == requestPane.findBars().contains(b)))
                        .findFirst())
                .or(() -> all.stream().filter(FindBar::isOpen).findFirst())
                .orElse(null);
    }

    private void step(boolean forward) {
        FindBar bar = openFindBar();
        if (bar != null) {
            bar.step(forward);
        }
    }

    private DebugLogWindow debugLog() {
        DebugLogWindow window = debugLogWindow;
        if (window == null) {
            window = new DebugLogWindow(stage, commands, this::echo);
            debugLogWindow = window;
        }
        return window;
    }

    private boolean debugLogOpen() {
        return debugLogWindow != null && debugLogWindow.isShowing();
    }

    /** An uncaught exception, already in the Debug Log, as an echo message: never a dialog (DIAG-04). */
    private void uncaught(Throwable error) {
        javafx.application.Platform.runLater(() -> say("status.unexpectedError", error));
    }

    /**
     * The one quit method (WIN-13): Quit, Ctrl+Q and the window's close request all run it. It writes what was typed,
     * asks about unsaved edits it would otherwise lose (a file that also changed on disk), closes the other windows
     * and dialogs, makes the last save, then releases everything the window holds (PERF-13) and exits.
     */
    private void quit() {
        if (quitting || quitAsked) {
            return; // one quit at a time: a second Ctrl+Q or close while the first asks does nothing (PERF-03)
        }
        quitAsked = true;
        requestPane.flushEdits();
        List<HttpDocument> dirty = workspace == null
                ? List.of()
                : workspace.documents().stream().filter(HttpDocument::isDirty).toList();
        if (dirty.isEmpty()) {
            finishQuit(List.of());
            return;
        }
        // Which unsaved files another program also changed is a look at the disk: made off the FX thread.
        Io.then(
                () -> dirty.stream().map(d -> HttpDocument.Stamp.of(d.path())).toList(),
                stamps -> {
                    List<HttpDocument> toSave = new ArrayList<>();
                    for (int i = 0; i < dirty.size(); i++) {
                        HttpDocument d = dirty.get(i);
                        if (d.differsFrom(stamps.get(i))) {
                            switch (Dialogs.unsavedOnQuit(stage, d.fileName())) {
                                case CANCEL -> {
                                    quitAsked = false;
                                    return;
                                }
                                case DISCARD -> {
                                    continue;
                                }
                                case SAVE -> {}
                            }
                        }
                        toSave.add(d);
                    }
                    finishQuit(toSave);
                },
                e -> finishQuit(dirty));
    }

    /** The end of {@link #quit}: the last save, then the windows closed and everything released. */
    private void finishQuit(List<HttpDocument> toSave) {
        for (HttpDocument d : toSave) {
            try {
                d.save(); // the last save may run on the FX thread: no frame is left to draw (PERF-01)
            } catch (IOException e) {
                if (!Dialogs.confirm(stage, Questions.quitAnyway(d.fileName(), String.valueOf(e.getMessage())))) {
                    quitAsked = false;
                    return;
                }
            }
        }
        quitting = true;
        for (var w : List.copyOf(javafx.stage.Window.getWindows())) {
            if (w != stage) {
                w.hide();
            }
        }
        if (sidebarVisible && outer.getDividerPositions().length > 0) {
            state.sidebarDivider = outer.getDividerPositions()[0];
        }
        if (inner.getDividerPositions().length > 0) {
            state.editorDivider = inner.getDividerPositions()[0];
        }
        // WIN-08: where the window was, and whether it filled the screen; a maximized window keeps the size it
        // goes back to.
        state.windowMaximized = stage.isMaximized();
        if (!stage.isMaximized() && !stage.isFullScreen()) {
            state.windowWidth = stage.getWidth();
            state.windowHeight = stage.getHeight();
            state.windowX = stage.getX();
            state.windowY = stage.getY();
            state.windowPlaced = true;
        }
        state.sidebarVisible = sidebarVisible; // TABS-15
        dispose();
        state.save();
        onExit.run();
    }

    /** Releases what the window holds: timers, the watcher, workers and the listeners on the files (PERF-13). */
    private void dispose() {
        autosave.stop();
        statusFade.stop();
        updates.cancel();
        updates.removeListener(updateListener);
        if (debugLogWindow != null) {
            debugLogWindow.close();
        }
        diskEvents.stop();
        if (watcher != null) {
            watcher.close();
            watcher = null;
        }
        if (running != null) {
            running.cancel();
        }
        docListeners.forEach(HttpDocument::removeListener);
        docListeners.clear();
        runner.shutdown();
        history.shutdown();
        app.arana.DebugLog.onUncaught(null);
        Io.shutdown();
        app.arana.DebugLog.flushFile();
    }

    // ------------------------------------------------------------------------------------- commands' work

    private String environment() {
        return app.arana.AppInfo.environment(AppState.configDir().toString());
    }

    private void copyText(String text, String done) {
        var content = new ClipboardContent();
        content.putString(text);
        Clipboard.getSystemClipboard().setContent(content);
        status(done);
    }

    private void undo() {
        HttpDocument doc = currentDoc();
        if (doc != null) {
            doc.undo().ifPresent(what -> say("status.undid", what));
        }
    }

    private void chooseNode() {
        var chooser = new FileChooser();
        chooser.setTitle(tr("chooser.node"));
        javafx.stage.Window owner = javafx.stage.Window.getWindows().stream()
                .filter(javafx.stage.Window::isFocused)
                .findFirst()
                .orElse(stage);
        var f = Choosers.open(chooser, owner);
        if (f != null) {
            state.nodePath = f.getAbsolutePath();
            state.saveSoon();
            status(tr("node.set", state.nodePath));
        }
    }

    /** Looks for {@code node} on the PATH (a disk search: off the FX thread) and says what it found. */
    private long detectGeneration;

    private void detectNode() {
        nodeDetection.set(tr("node.looking"));
        long asked = ++detectGeneration;
        Io.then(
                () -> com.editora.http.support.ProcessRunner.resolveExecutable(List.of("node"))
                        .getFirst(),
                exe -> {
                    if (asked != detectGeneration) {
                        return; // a newer Detect is on its way (PERF-03)
                    }
                    String found = exe.equals("node") ? tr("node.notFound") : tr("node.found", exe);
                    nodeDetection.set(found);
                    status(tr("node.status", found));
                },
                e -> {
                    if (asked == detectGeneration) {
                        nodeDetection.set(tr("node.lookFailed", e.getMessage()));
                    }
                });
    }

    private List<CommandPalette.Item> trustedFolderItems() {
        List<CommandPalette.Item> out = new ArrayList<>();
        for (String folder : List.copyOf(state.trustedFolders)) {
            out.add(new CommandPalette.Item(
                    tr("palette.kind.trusted"), folder, "", "", null, () -> removeTrusted(folder)));
        }
        return out;
    }

    /** Stops trusting {@code folder}, after asking (CONF-01); returns whether it did. */
    private boolean removeTrusted(String folder) {
        javafx.stage.Window owner = javafx.stage.Window.getWindows().stream()
                .filter(javafx.stage.Window::isFocused)
                .findFirst()
                .orElse(stage);
        if (!Dialogs.confirm(owner, Questions.stopTrusting(folder))) {
            return false;
        }
        state.trustedFolders.remove(folder);
        state.saveSoon();
        status(tr("trust.stopped", folder));
        return true;
    }
}
