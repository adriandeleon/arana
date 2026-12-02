package app.arana.run;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppStateTest {

    @Test
    void environmentChoicesKeepTheNewest() {
        var state = new AppState();
        for (int i = 0; i < AppState.MAX_ENVIRONMENT_CHOICES + 10; i++) {
            state.chooseEnvironment("/f" + i + ".http", "dev");
        }
        assertEquals(AppState.MAX_ENVIRONMENT_CHOICES, state.environments.size());
        assertFalse(state.environments.containsKey("/f0.http"));
        assertTrue(state.environments.containsKey("/f" + (AppState.MAX_ENVIRONMENT_CHOICES + 9) + ".http"));
        state.chooseEnvironment("/f20.http", "prod"); // chosen again: now the newest
        state.chooseEnvironment("/new.http", "dev");
        assertTrue(state.environments.containsKey("/f20.http"));
    }

    @Test
    void trustedFoldersKeepTheNewest() {
        var state = new AppState();
        for (int i = 0; i < AppState.MAX_TRUSTED_FOLDERS + 3; i++) {
            state.trust(Path.of("/work/p" + i));
        }
        assertEquals(AppState.MAX_TRUSTED_FOLDERS, state.trustedFolders.size());
        assertFalse(state.isTrusted(Path.of("/work/p0")));
        assertTrue(state.isTrusted(Path.of("/work/p" + (AppState.MAX_TRUSTED_FOLDERS + 2) + "/sub")));
    }

    /** SET-09: a file from before the schema field loads through the migration steps. */
    @Test
    void anUnversionedFileMigrates(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("state.json");
        Files.writeString(file, "{\"darkMode\": false, \"codeFontSize\": 15}");
        AppState state = AppState.load(file);
        assertEquals(AppState.THEME_LIGHT, state.theme, "v1's darkMode becomes v2's theme");
        assertEquals(15, state.codeFontSize);
        assertEquals(AppState.SCHEMA_VERSION, state.schemaVersion);
        assertEquals(AppState.SCHEMA_VERSION, AppState.MIGRATIONS.size());
    }

    /** SET-10: a newer file is kept as state.json.v<n>.bak and defaults load. */
    @Test
    void aNewerFileIsKeptAndDefaultsLoad(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("state.json");
        Files.writeString(file, "{\"schemaVersion\": 99, \"darkMode\": false}");
        AppState state = AppState.load(file);
        assertEquals(AppState.THEME_SYSTEM, state.theme);
        assertTrue(Files.exists(dir.resolve("state.json.v99.bak")));
    }

    /** SET-11: a damaged file is kept as state.json.corrupt.bak; values are clamped when read. */
    @Test
    void aDamagedFileIsKeptAndValuesAreClamped(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("state.json");
        Files.writeString(file, "{ not json");
        assertEquals(AppState.THEME_SYSTEM, AppState.load(file).theme);
        assertTrue(Files.exists(dir.resolve("state.json.corrupt.bak")));

        Files.writeString(file, "[1, 2]");
        assertEquals(AppState.THEME_SYSTEM, AppState.load(file).theme);

        Files.writeString(
                file,
                "{\"scriptTimeoutSeconds\": -4, \"codeFontSize\": 500, \"sidebarDivider\": 3, \"uiZoom\": 900,"
                        + " \"theme\": \"purple\","
                        + " \"windowWidth\": 1, \"recentFolders\": null, \"nodePath\": null, \"lastRequestIndex\": -9}");
        AppState state = AppState.load(file);
        assertEquals(AppState.MIN_SCRIPT_TIMEOUT, state.scriptTimeoutSeconds);
        assertEquals(AppState.MAX_CODE_FONT, state.codeFontSize);
        assertEquals(AppState.MAX_UI_ZOOM, state.uiZoom);
        assertEquals(AppState.THEME_SYSTEM, state.theme);
        assertEquals(0.9, state.sidebarDivider);
        assertEquals(400, state.windowWidth);
        assertTrue(state.recentFolders.isEmpty());
        assertEquals("", state.nodePath);
        assertEquals(-1, state.lastRequestIndex);
        assertEquals(10.5, AppState.clamp(Double.NaN, 1, 20, 10.5));
    }

    /** SET-08: the settings and the session are two files; the settings file holds no window and no open items. */
    @Test
    void settingsAndSessionAreTwoFiles(@TempDir Path dir) throws Exception {
        var state = new AppState();
        state.theme = AppState.THEME_DARK;
        state.windowWidth = 1000;
        state.windowX = 40;
        state.windowY = 50;
        state.windowPlaced = true;
        state.windowMaximized = true;
        state.sidebarVisible = false;
        state.rememberFolder(dir);
        state.saveTo(dir);
        String settings = java.nio.file.Files.readString(dir.resolve(AppState.SETTINGS_FILE));
        String session = java.nio.file.Files.readString(dir.resolve(AppState.SESSION_FILE));
        assertTrue(settings.contains("\"theme\" : \"dark\""), settings);
        for (String key : AppState.SESSION_KEYS) {
            assertTrue(!settings.contains("\"" + key + "\""), "the settings file holds no " + key);
        }
        assertTrue(session.contains("windowMaximized") && !session.contains("\"theme\""), session);
        // WIN-08, TABS-15: the next launch reads both back.
        AppState again = AppState.loadDir(dir, true);
        assertEquals(AppState.THEME_DARK, again.theme);
        assertEquals(1000, again.windowWidth);
        assertEquals(40, again.windowX);
        assertEquals(50, again.windowY);
        assertTrue(again.windowPlaced && again.windowMaximized);
        assertTrue(!again.sidebarVisible);
        assertEquals(dir.toAbsolutePath().normalize().toString(), again.lastFolder);
    }

    /** A state.json from before the split is divided into the two files the first time, and set aside. */
    @Test
    void anOldStateFileIsDividedOnce(@TempDir Path dir) throws Exception {
        java.nio.file.Files.writeString(
                dir.resolve(AppState.LEGACY_FILE),
                "{\"schemaVersion\": 2, \"theme\": \"light\", \"windowWidth\": 900, \"keymap\": \"emacs\"}");
        assertEquals("emacs", AppState.peek(dir).keymap, "a look at it moves nothing");
        assertTrue(java.nio.file.Files.exists(dir.resolve(AppState.LEGACY_FILE)));
        AppState state = AppState.loadDir(dir, true);
        assertEquals(AppState.THEME_LIGHT, state.theme);
        assertEquals(900, state.windowWidth);
        assertTrue(java.nio.file.Files.exists(dir.resolve(AppState.SETTINGS_FILE)));
        assertTrue(java.nio.file.Files.exists(dir.resolve(AppState.SESSION_FILE)));
        assertTrue(!java.nio.file.Files.exists(dir.resolve(AppState.LEGACY_FILE)));
        assertTrue(java.nio.file.Files.exists(dir.resolve(AppState.LEGACY_FILE + ".split.bak")));
        assertEquals("emacs", AppState.loadDir(dir, true).keymap, "read from the new files after");
    }

    /** One damaged file costs only its own part: the other still loads. */
    @Test
    void aDamagedSessionKeepsTheSettings(@TempDir Path dir) throws Exception {
        var state = new AppState();
        state.keymap = "emacs";
        state.saveTo(dir);
        java.nio.file.Files.writeString(dir.resolve(AppState.SESSION_FILE), "{ not json");
        AppState read = AppState.loadDir(dir, true);
        assertEquals("emacs", read.keymap);
        assertTrue(java.nio.file.Files.exists(dir.resolve(AppState.SESSION_FILE + ".corrupt.bak")));
        java.nio.file.Files.writeString(dir.resolve(AppState.SETTINGS_FILE), "{\"schemaVersion\": 99}");
        assertEquals("cua", AppState.loadDir(dir, true).keymap, "a newer settings file gives the defaults");
        assertTrue(java.nio.file.Files.exists(dir.resolve(AppState.SETTINGS_FILE + ".v99.bak")));
    }
}
