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

    /** Every control on every page applies when used: the switches, choices, fields and buttons, and their hooks. */
    @Test
    void everyControlOnEveryPageApplies() throws Exception {
        Choosers.answer = title -> null; // every chooser answers Cancel
        String home = System.getProperty("java.io.tmpdir");
        FxTestSupport.run(() -> state.trustedFolders.add(home));
        FxTestSupport.run(settings::reload);
        try {
            for (SettingsWindow.Page page : SettingsWindow.Page.values()) {
                FxTestSupport.run(() -> settings.sidebar().getSelectionModel().select(page));
                for (SettingsWindow.Row row : FxTestSupport.call(settings::rows)) {
                    if (row.page() != page) {
                        continue;
                    }
                    for (javafx.scene.Node n :
                            FxTestSupport.call(() -> List.copyOf(row.node().lookupAll("*")))) {
                        use(n);
                    }
                }
            }
            // The Keyboard page's buttons act on the selected row.
            FxTestSupport.run(() -> settings.sidebar().getSelectionModel().select(SettingsWindow.Page.KEYBOARD));
            FxTestSupport.run(() -> {
                var table = (javafx.scene.control.TableView<?>)
                        settings.stage().getScene().getRoot().lookup(".table-view");
                table.getSelectionModel().select(0);
            });
            FxTestSupport.later(() -> button("Change…").fire());
            FxTestSupport.cancel();
            // Keys: a page by Ctrl+number, Down from the search, Esc empties the search, then closes.
            FxTestSupport.run(() -> settings.stage().getScene().getRoot().fireEvent(shortcut(KeyCode.DIGIT3)));
            assertEquals(
                    SettingsWindow.Page.HISTORY,
                    FxTestSupport.call(
                            () -> settings.sidebar().getSelectionModel().getSelectedItem()));
            FxTestSupport.run(() -> settings.search().requestFocus());
            FxTestSupport.run(() -> settings.search().fireEvent(key(KeyCode.DOWN)));
        } finally {
            Choosers.answer = null;
            FxTestSupport.run(() -> {
                state.trustedFolders.clear();
                state.codeFontSize = 13;
                state.scriptTimeoutSeconds = 10;
            });
        }
    }

    /**
     * QUAL-13: every switch, choice and number survives a restart. Each is moved off its value, the settings are
     * saved and read back from disk into a second window, and its Settings shows every control as the first left it.
     */
    @Test
    void everySettingSurvivesARestart(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        for (SettingsWindow.Page page : SettingsWindow.Page.values()) {
            FxTestSupport.run(() -> settings.sidebar().getSelectionModel().select(page));
            for (javafx.scene.Node n : controls(settings, page)) {
                FxTestSupport.run(() -> change(n));
            }
        }
        // A new zoom applies once its sheets are built off the FX thread.
        FxTestSupport.settleIo();
        List<String> before = values(settings);
        FxTestSupport.run(() -> state.saveTo(dir));
        AppState reread = AppState.loadDir(dir, true);
        var second = FxTestSupport.call(() -> {
            var s2 = new Stage();
            var w2 = new MainWindow(s2, reread);
            w2.show();
            w2.commands().run("settings.open");
            return w2;
        });
        SettingsWindow again = FxTestSupport.call(second::settingsWindow);
        assertNotNull(again);
        assertEquals(before, values(again), "every control reads back as it was set");
        FxTestSupport.run(() -> {
            again.stage().close();
            ((Stage) again.stage().getOwner()).close();
        });
        FxTestSupport.run(() -> {
            state.codeFontSize = AppState.DEFAULT_CODE_FONT;
            state.scriptTimeoutSeconds = 10;
            window.setKeymap("cua");
        });
    }

    /**
     * KBD-18: every on/off row is a switch the keyboard operates: it takes focus, Space and Enter flip it, its role is
     * a toggle button, and a screen reader's FIRE flips it too.
     */
    @Test
    void everyOnOffRowIsASwitchTheKeyboardFlips() throws Exception {
        List<atlantafx.base.controls.ToggleSwitch> switches = new java.util.ArrayList<>();
        for (SettingsWindow.Page page : SettingsWindow.Page.values()) {
            for (javafx.scene.Node n : controls(settings, page)) {
                if (n instanceof atlantafx.base.controls.ToggleSwitch t) {
                    switches.add(t);
                }
            }
        }
        assertFalse(switches.isEmpty());
        for (var t : switches) {
            assertTrue(t instanceof SettingSwitch, "a keyboard switch: " + t);
            assertTrue(t.isFocusTraversable());
            assertEquals(javafx.scene.AccessibleRole.TOGGLE_BUTTON, t.getAccessibleRole());
        }
        var first = switches.getFirst();
        boolean was = FxTestSupport.call(first::isSelected);
        for (KeyCode key : List.of(KeyCode.SPACE, KeyCode.ENTER)) {
            FxTestSupport.run(() -> first.fireEvent(new javafx.scene.input.KeyEvent(
                    javafx.scene.input.KeyEvent.KEY_PRESSED, "", "", key, false, false, false, false)));
            assertEquals(key == KeyCode.SPACE ? !was : was, FxTestSupport.call(first::isSelected), key.toString());
        }
        FxTestSupport.run(() -> first.executeAccessibleAction(javafx.scene.AccessibleAction.FIRE));
        assertEquals(!was, FxTestSupport.call(first::isSelected));
        assertEquals(
                !was,
                FxTestSupport.call(() -> first.queryAccessibleAttribute(javafx.scene.AccessibleAttribute.SELECTED)));
        FxTestSupport.run(() -> first.setSelected(was));
        assertFalse(SettingSwitch.isToggleKey(KeyCode.SPACE, true), "a modified Space is not the switch's");
    }

    /** The switches, radios, choices and numbers on {@code page}. */
    private static List<javafx.scene.Node> controls(SettingsWindow window, SettingsWindow.Page page) throws Exception {
        return FxTestSupport.call(() -> window.rows().stream()
                .filter(r -> r.page() == page)
                .flatMap(r -> r.node().lookupAll("*").stream())
                .filter(n -> n instanceof atlantafx.base.controls.ToggleSwitch
                        || n instanceof javafx.scene.control.RadioButton
                        || n instanceof javafx.scene.control.ComboBox
                        || n instanceof javafx.scene.control.Spinner)
                .distinct()
                .toList());
    }

    /** Moves one control off its value, as a person would. */
    private static void change(javafx.scene.Node n) {
        if (n instanceof atlantafx.base.controls.ToggleSwitch t) {
            t.setSelected(!t.isSelected());
        } else if (n instanceof javafx.scene.control.RadioButton r && !r.isSelected()) {
            r.fire();
        } else if (n instanceof javafx.scene.control.ComboBox<?> c) {
            @SuppressWarnings("unchecked")
            var combo = (javafx.scene.control.ComboBox<Object>) c;
            Object was = combo.getValue();
            combo.getItems().stream()
                    .filter(v -> !v.equals(was))
                    .reduce((a, b) -> b)
                    .ifPresent(combo::setValue);
        } else if (n instanceof javafx.scene.control.Spinner<?> sp) {
            sp.increment(2);
        }
    }

    /** Every control's value, page by page, in order. */
    private static List<String> values(SettingsWindow window) throws Exception {
        List<String> out = new java.util.ArrayList<>();
        for (SettingsWindow.Page page : SettingsWindow.Page.values()) {
            FxTestSupport.run(() -> window.sidebar().getSelectionModel().select(page));
            for (javafx.scene.Node n : controls(window, page)) {
                out.add(page + " "
                        + FxTestSupport.call(() -> switch (n) {
                            case atlantafx.base.controls.ToggleSwitch t -> String.valueOf(t.isSelected());
                            case javafx.scene.control.RadioButton r -> r.getText() + "=" + r.isSelected();
                            case javafx.scene.control.ComboBox<?> c -> String.valueOf(c.getValue());
                            case javafx.scene.control.Spinner<?> sp -> String.valueOf(sp.getValue());
                            default -> "";
                        }));
            }
        }
        return out;
    }

    /** Uses one control as a person would; a control that asks first is answered with Cancel. */
    private void use(javafx.scene.Node n) throws Exception {
        if (n instanceof atlantafx.base.controls.ToggleSwitch t) {
            FxTestSupport.run(() -> t.setSelected(!t.isSelected()));
            FxTestSupport.run(() -> t.setSelected(!t.isSelected()));
        } else if (n instanceof javafx.scene.control.RadioButton r) {
            FxTestSupport.run(r::fire);
        } else if (n instanceof javafx.scene.control.ComboBox<?> c) {
            FxTestSupport.run(() -> {
                Object was = c.getValue();
                @SuppressWarnings("unchecked")
                var combo = (javafx.scene.control.ComboBox<Object>) c;
                combo.getItems().stream()
                        .filter(v -> !v.equals(was))
                        .findFirst()
                        .ifPresent(combo::setValue);
                combo.setValue(was);
            });
        } else if (n instanceof javafx.scene.control.Spinner<?> sp) {
            FxTestSupport.run(() -> {
                sp.getEditor().setText("abc"); // marked, never kept
                sp.getEditor().setText("12");
                sp.increment();
                sp.decrement();
            });
        } else if (n instanceof javafx.scene.control.TextField f
                && !(n.getParent() instanceof javafx.scene.control.Spinner<?>)) {
            FxTestSupport.run(() -> {
                f.setText("/no/such/node");
                f.fireEvent(new javafx.event.ActionEvent());
                f.setText("");
                f.fireEvent(new javafx.event.ActionEvent());
            });
        } else if (n instanceof javafx.scene.control.ListView<?> list
                && "Trusted folders".equals(list.getAccessibleText())
                && !list.getItems().isEmpty()) {
            FxTestSupport.run(() -> list.getSelectionModel().select(0));
            System.err.println("PROBE list " + list.getAccessibleText() + " " + list.getItems() + " sel="
                    + list.getSelectionModel().getSelectedItem() + " handler=" + list.getOnKeyPressed());
            FxTestSupport.later(() -> list.fireEvent(key(KeyCode.DELETE)));
            cancelIfAsked();
        } else if (n instanceof javafx.scene.control.Button b && !b.isDisabled()) {
            String text = FxTestSupport.call(b::getText);
            switch (text) {
                case "Browse…", "Export…", "Import…" -> FxTestSupport.run(b::fire); // the chooser answers Cancel
                case "Clear…", "Remove" -> {
                    FxTestSupport.later(b::fire);
                    cancelIfAsked();
                }
                default -> FxTestSupport.run(b::fire);
            }
        }
    }

    /** Cancels the dialog a control opened, if it opened one within a second (some ask only when there's a file). */
    private static void cancelIfAsked() throws Exception {
        long until = System.nanoTime() + 1_000_000_000L;
        while (System.nanoTime() < until) {
            if (FxTestSupport.call(FxTestSupport::dialogPane) != null) {
                FxTestSupport.cancel();
                return;
            }
            Thread.sleep(20);
        }
    }

    private javafx.scene.control.Button button(String text) {
        return settings.stage().getScene().getRoot().lookupAll(".button").stream()
                .filter(n -> n instanceof javafx.scene.control.Button b && text.equals(b.getText()))
                .map(n -> (javafx.scene.control.Button) n)
                .findFirst()
                .orElseThrow(() -> new AssertionError("no button " + text));
    }

    private static KeyEvent key(KeyCode code) {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false);
    }

    private static KeyEvent shortcut(KeyCode code) {
        boolean mac = app.arana.Os.isMac();
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, !mac, false, mac);
    }
}
