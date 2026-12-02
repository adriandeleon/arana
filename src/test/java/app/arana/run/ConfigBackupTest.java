package app.arana.run;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** SET-12: Export writes a timestamped .zip of the config folder; Import reads one back, checked, by parts. */
class ConfigBackupTest {

    private static final String STATE = """
            {"schemaVersion": 2, "theme": "light", "uiZoom": 120, "codeFontSize": 16, "wrapResponse": true,
             "lineNumbers": false, "nodePath": "/opt/node/bin/node", "scriptTimeoutSeconds": 30,
             "shareHistoryWithEditora": false, "checkForUpdates": false,
             "recentFolders": ["/work/api"], "environments": {"/work/api/a.http": "dev"},
             "trustedFolders": ["/work/api"], "windowWidth": 900, "lastRequestFile": "/work/api/a.http"}
            """;

    @Test
    void theNameCarriesTheTime() {
        assertEquals(
                "arana-config-20261201-093005.zip", ConfigBackup.defaultName(LocalDateTime.of(2026, 12, 1, 9, 30, 5)));
    }

    @Test
    void exportZipsTheSettingsButNotLogsBackupsCacheOrHistory(@TempDir Path dir, @TempDir Path out) throws IOException {
        Files.writeString(dir.resolve("state.json"), STATE);
        Files.writeString(dir.resolve("arana-session.log"), "log");
        Files.writeString(dir.resolve("instance.sock"), "");
        Files.writeString(dir.resolve("state.json.corrupt.bak"), "old");
        Files.createDirectories(dir.resolve("cache"));
        Files.writeString(dir.resolve("cache/x.bin"), "cache");
        Files.createDirectories(dir.resolve("http-history/abc"));
        Files.writeString(dir.resolve("http-history/abc/1.json"), "{}");
        Path zip = out.resolve(ConfigBackup.defaultName(LocalDateTime.now()));

        assertEquals(1, ConfigBackup.export(dir, zip));
        assertEquals(List.of("state.json"), entries(zip));

        ConfigBackup.Scan scan = ConfigBackup.read(zip);
        assertEquals(EnumSet.allOf(ConfigBackup.Part.class), scan.available());
        assertEquals(AppState.THEME_LIGHT, scan.state().theme);
        assertEquals(16, scan.state().codeFontSize);
    }

    @Test
    void importCopiesOnlyTheTickedPartsAndNeverThisComputersOwn(@TempDir Path dir) throws IOException {
        Path zip = zip(dir.resolve("a.zip"), "state.json", STATE);
        ConfigBackup.Scan scan = ConfigBackup.read(zip);
        var here = new AppState();
        here.trustedFolders = new ArrayList<>(List.of("/home/me/mine"));
        here.windowWidth = 1500;

        ConfigBackup.apply(scan.state(), here, Set.of(ConfigBackup.Part.PREFERENCES));
        assertEquals(AppState.THEME_LIGHT, here.theme);
        assertEquals(120, here.uiZoom);
        assertEquals(16, here.codeFontSize);
        assertTrue(here.wrapResponse);
        assertEquals("/opt/node/bin/node", here.nodePath);
        assertEquals(30, here.scriptTimeoutSeconds);
        assertEquals(List.of("/home/me/mine"), here.trustedFolders, "unticked: kept as it was");
        assertTrue(here.recentFolders.isEmpty());
        assertEquals(1500, here.windowWidth, "the window's size is this computer's own");
        assertEquals(null, here.lastRequestFile);

        ConfigBackup.apply(scan.state(), here, Set.of(ConfigBackup.Part.RECENT, ConfigBackup.Part.TRUSTED));
        assertEquals(List.of("/work/api"), here.recentFolders);
        assertEquals("dev", here.environments.get("/work/api/a.http"));
        assertEquals(List.of("/work/api"), here.trustedFolders);
    }

    @Test
    void anOlderFileIsMigratedAndAPartialOneOffersOnlyWhatItHolds(@TempDir Path dir) throws IOException {
        Path zip = zip(dir.resolve("old.zip"), "state.json", "{\"darkMode\": false}");
        ConfigBackup.Scan scan = ConfigBackup.read(zip);
        assertEquals(AppState.THEME_LIGHT, scan.state().theme, "v1's darkMode is migrated");
        assertEquals(Set.of(ConfigBackup.Part.PREFERENCES), scan.available());
        assertEquals(AppState.SCHEMA_VERSION, scan.state().schemaVersion);
    }

    @Test
    void aZipIsRefusedBeforeAnythingChanges(@TempDir Path dir) throws IOException {
        Path notZip = dir.resolve("not.zip");
        Files.writeString(notZip, "hello");
        assertEquals(ConfigBackup.Refused.Reason.NOT_A_ZIP, refused(notZip));

        assertEquals(ConfigBackup.Refused.Reason.NOT_AN_EXPORT, refused(zip(dir.resolve("b.zip"), "other.txt", "x")));
        assertEquals(
                ConfigBackup.Refused.Reason.NOT_AN_EXPORT, refused(zip(dir.resolve("c.zip"), "state.json", "[1, 2]")));
        assertEquals(
                ConfigBackup.Refused.Reason.UNSAFE_PATH, refused(zip(dir.resolve("d.zip"), "../state.json", STATE)));
        assertEquals(
                ConfigBackup.Refused.Reason.NEWER_VERSION,
                refused(zip(dir.resolve("e.zip"), "state.json", "{\"schemaVersion\": 99}")));
        assertEquals(
                ConfigBackup.Refused.Reason.TOO_LARGE,
                refused(zip(dir.resolve("f.zip"), "state.json", "x".repeat((int) ConfigBackup.MAX_ENTRY_BYTES + 1))));
    }

    @Test
    void onlyPathsInsideTheFolderAreSafe() {
        assertTrue(ConfigBackup.safe("state.json"));
        assertTrue(ConfigBackup.safe("sub/file.json"));
        assertFalse(ConfigBackup.safe("/etc/passwd"));
        assertFalse(ConfigBackup.safe("a/../../b"));
        assertFalse(ConfigBackup.safe("C:\\\\x"));
        assertFalse(ConfigBackup.safe(""));
    }

    private static ConfigBackup.Refused.Reason refused(Path zip) {
        return assertThrows(ConfigBackup.Refused.class, () -> ConfigBackup.read(zip))
                .reason();
    }

    private static Path zip(Path zip, String name, String text) throws IOException {
        try (OutputStream out = Files.newOutputStream(zip);
                ZipOutputStream z = new ZipOutputStream(out)) {
            z.putNextEntry(new ZipEntry(name));
            z.write(text.getBytes(StandardCharsets.UTF_8));
            z.closeEntry();
        }
        return zip;
    }

    private static List<String> entries(Path zip) throws IOException {
        List<String> names = new ArrayList<>();
        try (ZipInputStream in = new ZipInputStream(Files.newInputStream(zip))) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                names.add(e.getName());
            }
        }
        return names;
    }

    /** SET-08: an export holds the settings and the session files, and an import reads both back. */
    @Test
    void anExportOfTheSplitFilesImports(@TempDir Path dir) throws Exception {
        var state = new AppState();
        state.keymap = "emacs";
        state.trust(dir.resolve("trusted"));
        state.rememberFolder(dir.resolve("recent"));
        state.saveTo(dir);
        Path zip = dir.resolve("export.zip");
        ConfigBackup.export(dir, zip);
        assertEquals(
                List.of(AppState.SESSION_FILE, AppState.SETTINGS_FILE),
                entries(zip).stream().sorted().toList());
        ConfigBackup.Scan scan = ConfigBackup.read(zip);
        assertEquals("emacs", scan.state().keymap);
        assertEquals(1, scan.state().recentFolders.size());
        assertTrue(scan.available().contains(ConfigBackup.Part.RECENT), "the session's recent folders are a part");
        assertTrue(scan.available().contains(ConfigBackup.Part.TRUSTED));
    }
}
