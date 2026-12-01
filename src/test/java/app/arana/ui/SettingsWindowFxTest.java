package app.arana.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import javafx.scene.Node;
import javafx.scene.control.ListCell;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;
import javafx.stage.Window;

import app.arana.run.AppState;
import app.arana.run.ConfigBackup;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Settings window: icon pages, a search above them, a command for every setting, and import. */
@Tag("fx")
class SettingsWindowFxTest {

    private static Stage stage;
    private static MainWindow window;
    private static AppState state;
    private SettingsWindow settings;

    @BeforeAll
    static void open() throws Exception {
        FxTestSupport.boot();
        FxTestSupport.run(() -> {
            state = new AppState();
            state.shareHistoryWithEditora = false;
            stage = new Stage();
            window = new MainWindow(stage, state);
            window.show();
        });
    }

    @BeforeEach
    void openSettings() throws Exception {
        Debounce.immediate = true;
        FxTestSupport.run(() -> window.commands().run("settings.open"));
        settings = FxTestSupport.call(window::settingsWindow);
        assertNotNull(settings);
    }

    @AfterEach
    void closeSettings() throws Exception {
        Debounce.immediate = false;
        FxTestSupport.run(() -> settings.stage().close());
    }

    @AfterAll
    static void close() throws Exception {
        FxTestSupport.run(() -> {
            for (Window w : List.copyOf(Window.getWindows())) {
                if (w instanceof Stage s) {
                    s.close();
                }
            }
        });
    }

    /** SET-02: pages with icons on the left, the page on the right, the search above both, focused on open. */
    @Test
    void theSearchSitsAboveTheIconPages() throws Exception {
        var root = FxTestSupport.call(
                () -> (BorderPane) settings.stage().getScene().getRoot());
        assertTrue(FxTestSupport.call(() -> root.getTop().lookup(".settings-search") == settings.search()));
        assertTrue(FxTestSupport.call(() -> root.getLeft() == settings.sidebar()));
        assertTrue(FxTestSupport.call(() -> settings.search().isFocused()));
        assertEquals(
                SettingsWindow.Page.values().length,
                FxTestSupport.call(() -> settings.sidebar().getItems().size()));
        List<Node> icons = FxTestSupport.call(() -> settings.sidebar().lookupAll(".list-cell").stream()
                .map(n -> ((ListCell<?>) n))
                .filter(c -> c.getItem() != null)
                .map(ListCell::getGraphic)
                .toList());
        assertFalse(icons.isEmpty());
        assertTrue(icons.stream().allMatch(g -> g != null && g.getStyleClass().contains("settings-page-icon")));
    }

    /** SET-03: the search opens the best page and hides every row that does not match. */
    @Test
    void theSearchOpensTheBestPageAndHidesTheRest() throws Exception {
        FxTestSupport.run(() -> settings.search().setText("timeout"));
        assertEquals(
                SettingsWindow.Page.REQUESTS,
                FxTestSupport.call(() -> settings.sidebar().getSelectionModel().getSelectedItem()));
        List<SettingsWindow.Row> rows = FxTestSupport.call(settings::rows);
        SettingsWindow.Row timeout = rows.stream()
                .filter(r -> r.entry().title().equals("Script timeout"))
                .findFirst()
                .orElseThrow();
        assertTrue(FxTestSupport.call(() -> timeout.node().isVisible()));
        SettingsWindow.Row theme = rows.stream()
                .filter(r -> r.entry().title().equals("Theme"))
                .findFirst()
                .orElseThrow();
        assertFalse(FxTestSupport.call(
                () -> theme.node().isVisible() || theme.node().isManaged()));
        assertFalse(FxTestSupport.call(() -> settings.pageHits().get(SettingsWindow.Page.APPEARANCE)));

        FxTestSupport.run(() -> settings.search().setText("export"));
        assertEquals(
                SettingsWindow.Page.BACKUP,
                FxTestSupport.call(() -> settings.sidebar().getSelectionModel().getSelectedItem()));

        // The shortcuts are a list: the search narrows it.
        FxTestSupport.run(() -> settings.search().setText("Command palette"));
        assertTrue(FxTestSupport.call(() -> settings.bindings().stream()
                .allMatch(b -> (b.command() + " " + b.category() + " " + b.shortcut())
                        .toLowerCase(java.util.Locale.ROOT)
                        .contains("palette"))));
        assertFalse(FxTestSupport.call(() -> settings.bindings().isEmpty()));

        // Esc empties the search first, and every row is back.
        FxTestSupport.run(() -> settings.search().fireEvent(esc()));
        assertEquals("", FxTestSupport.call(() -> settings.search().getText()));
        assertTrue(FxTestSupport.call(() -> settings.stage().isShowing()));
        assertTrue(FxTestSupport.call(() -> theme.node().isVisible()));
        FxTestSupport.run(() -> settings.search().fireEvent(esc()));
        assertFalse(FxTestSupport.call(() -> settings.stage().isShowing()), "then Esc closes");
    }

    /** SET-06: every row that changes a setting names a palette command, and that command is registered. */
    @Test
    void everySettingRowHasAPaletteCommand() throws Exception {
        Commands commands = FxTestSupport.call(window::commands);
        List<SettingsWindow.Row> settingRows = FxTestSupport.call(settings::rows).stream()
                .filter(SettingsWindow.Row::setting)
                .toList();
        assertTrue(settingRows.size() >= 8, settingRows.toString());
        for (SettingsWindow.Row row : settingRows) {
            assertNotNull(row.command(), row.entry().title() + " has no command");
            assertTrue(commands.byId(row.command()).isPresent(), row.command() + " is not registered");
        }
    }

    /** SET-06: a toggle command flips its setting and the window shows it the next time. */
    @Test
    void theToggleCommandsFlipTheirSettings() throws Exception {
        boolean numbers = FxTestSupport.call(() -> state.lineNumbers);
        boolean wrap = FxTestSupport.call(() -> state.wrapResponse);
        boolean updates = FxTestSupport.call(() -> state.checkForUpdates);
        FxTestSupport.run(() -> {
            window.commands().run("view.lineNumbers");
            window.commands().run("view.wrapResponse");
            window.commands().run("settings.checkForUpdates");
        });
        assertEquals(!numbers, FxTestSupport.call(() -> state.lineNumbers));
        assertEquals(!wrap, FxTestSupport.call(() -> state.wrapResponse));
        assertEquals(!updates, FxTestSupport.call(() -> state.checkForUpdates));
        FxTestSupport.run(() -> {
            window.commands().run("view.lineNumbers");
            window.commands().run("view.wrapResponse");
            window.commands().run("settings.checkForUpdates");
        });
        assertEquals(numbers, FxTestSupport.call(() -> state.lineNumbers));
    }

    /** The palette's prompts read a value as the Settings fields do: in range, or nothing changes. */
    @Test
    void aTypedValueIsReadOnlyInRange() {
        assertEquals(14.5, SettingsWindow.parse(" 14.5 ", 9, 24, false));
        assertEquals(null, SettingsWindow.parse("14.5", 1, 600, true));
        assertEquals(null, SettingsWindow.parse("30", 9, 24, false));
        assertEquals(null, SettingsWindow.parse("abc", 9, 24, false));
        assertEquals(null, SettingsWindow.parse(null, 9, 24, false));
    }

    /** SET-12: an import applies the ticked parts here at once, and the open Settings window shows them. */
    @Test
    void anImportAppliesTheTickedPartsAndTheWindowShowsThem(@TempDir Path dir) throws Exception {
        Files.writeString(
                dir.resolve("state.json"),
                "{\"schemaVersion\": 1, \"codeFontSize\": 18, \"scriptTimeoutSeconds\": 42,"
                        + " \"trustedFolders\": [\"/somewhere/else\"]}");
        Path zip = dir.resolve("export.zip");
        ConfigBackup.export(dir, zip);
        ConfigBackup.Scan scan = ConfigBackup.read(zip);
        double font = FxTestSupport.call(() -> state.codeFontSize);
        try {
            FxTestSupport.run(() -> window.applyImport(scan, Set.of(ConfigBackup.Part.PREFERENCES), "export.zip"));
            assertEquals(18, FxTestSupport.call(() -> state.codeFontSize));
            assertEquals(42, FxTestSupport.call(() -> state.scriptTimeoutSeconds));
            assertFalse(
                    FxTestSupport.call(() -> state.trustedFolders.contains("/somewhere/else")),
                    "Trusted folders were not ticked");
            String shown = FxTestSupport.call(() -> settings.rows().stream()
                    .filter(r -> r.entry().title().equals("Code font size"))
                    .findFirst()
                    .orElseThrow()
                    .entry()
                    .visibleText());
            assertNotNull(shown);
            assertTrue(
                    FxTestSupport.call(() -> ((javafx.scene.control.Spinner<?>) settings.rows().stream()
                                    .filter(r -> r.entry().title().equals("Code font size"))
                                    .findFirst()
                                    .orElseThrow()
                                    .node()
                                    .lookup(".spinner"))
                            .getValue()
                            .equals(18.0)),
                    "the open window was rebuilt from the imported settings");
        } finally {
            FxTestSupport.run(() -> {
                state.codeFontSize = font;
                state.scriptTimeoutSeconds = 10;
            });
        }
    }

    private static KeyEvent esc() {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false);
    }
}
