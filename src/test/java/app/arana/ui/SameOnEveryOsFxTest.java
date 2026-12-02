package app.arana.ui;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.stage.Stage;

import app.arana.Os;
import app.arana.run.AppState;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * OS-03: the same app on Windows, macOS and Linux. Run as each in turn through {@link Os#override}, the window
 * registers the same commands, its menu bar has the same rows, and Settings has the same pages and rows.
 */
@Tag("fx")
class SameOnEveryOsFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.boot();
    }

    @AfterEach
    void back() {
        Os.override(null);
    }

    /** What one OS shows: its command ids, its menu rows, its Settings pages and rows. */
    private record Surface(List<String> commands, List<String> menus, List<String> settings) {}

    private static Surface surface(Os.Kind os) throws Exception {
        Os.override(os);
        return FxTestSupport.call(() -> {
            var state = new AppState();
            state.shareHistoryWithEditora = false;
            var stage = new Stage();
            var window = new MainWindow(stage, state);
            List<String> commands = window.commands().all().stream()
                    .map(Commands.Command::id)
                    .sorted()
                    .toList();
            List<String> menus = new ArrayList<>();
            for (Menu menu : AppMenus.build(window.commands(), List.of()).getMenus()) {
                rows(menu, menus);
            }
            window.commands().run("settings.open");
            SettingsWindow settings = java.util.Objects.requireNonNull(window.settingsWindow());
            List<String> rows = settings.rows().stream()
                    .map(r -> r.page() + " " + r.entry().title())
                    .toList();
            settings.stage().close();
            stage.close();
            return new Surface(commands, menus, rows);
        });
    }

    private static void rows(Menu menu, List<String> out) {
        for (MenuItem item : menu.getItems()) {
            if (item instanceof Menu sub) {
                rows(sub, out);
            } else if (item.getUserData() != null) {
                out.add(menu.getText() + " › " + item.getUserData());
            }
        }
    }

    @Test
    void commandsMenusAndSettingsAreTheSameOnEveryOs() throws Exception {
        Map<Os.Kind, Surface> by = new LinkedHashMap<>();
        for (Os.Kind os : Os.Kind.values()) {
            by.put(os, surface(os));
        }
        Surface linux = by.get(Os.Kind.LINUX);
        assertFalse(linux.commands().isEmpty());
        assertFalse(linux.menus().isEmpty());
        assertFalse(linux.settings().isEmpty());
        for (var e : by.entrySet()) {
            assertEquals(linux.commands(), e.getValue().commands(), "the command ids on " + e.getKey());
            assertEquals(linux.menus(), e.getValue().menus(), "the menu rows on " + e.getKey());
            assertEquals(linux.settings(), e.getValue().settings(), "the Settings rows on " + e.getKey());
        }
    }
}
