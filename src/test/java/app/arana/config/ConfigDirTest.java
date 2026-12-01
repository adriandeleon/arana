package app.arana.config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** SET-07 and CLI-02: the flag, then --dev, then the variable, then the property, then ~/.arana. */
class ConfigDirTest {

    private static final String HOME = "/home/u";
    private static final Map<String, String> ENV = Map.of(ConfigDir.ENV, "/env/dir");

    @Test
    void theFlagWinsOverEverything() {
        assertEquals(Path.of("/flag").toAbsolutePath(), ConfigDir.resolve("/flag", true, ENV, "/prop", HOME));
    }

    @Test
    void devWinsOverTheVariable() {
        assertEquals(Path.of(HOME, ".arana-dev"), ConfigDir.resolve(null, true, ENV, "/prop", HOME));
    }

    @Test
    void theVariableThenThePropertyThenTheDefault() {
        assertEquals(Path.of("/env/dir").toAbsolutePath(), ConfigDir.resolve(null, false, ENV, "/prop", HOME));
        assertEquals(Path.of("/prop").toAbsolutePath(), ConfigDir.resolve(" ", false, Map.of(), "/prop", HOME));
        assertEquals(Path.of(HOME, ".arana"), ConfigDir.resolve(null, false, Map.of(), null, HOME));
    }

    @Test
    void theLegacyFolderFollowsXdg() {
        assertEquals(Path.of("/x/arana"), ConfigDir.legacy(Map.of("XDG_CONFIG_HOME", "/x"), HOME));
        assertEquals(Path.of(HOME, ".config", "arana"), ConfigDir.legacy(Map.of(), HOME));
    }

    @Test
    void migrationCopiesOnceAndLeavesTheOldFolder(@TempDir Path tmp) throws Exception {
        Path old = tmp.resolve("old");
        Files.createDirectories(old.resolve("cache"));
        Files.writeString(old.resolve("state.json"), "{}");
        Files.writeString(old.resolve("cache").resolve("x"), "1");
        Path dir = tmp.resolve(".arana");
        assertTrue(ConfigDir.migrate(old, dir));
        assertEquals("{}", Files.readString(dir.resolve("state.json")));
        assertEquals("1", Files.readString(dir.resolve("cache").resolve("x")));
        assertTrue(Files.exists(old.resolve("state.json")));
        Files.writeString(dir.resolve("state.json"), "{\"mine\":1}");
        assertFalse(ConfigDir.migrate(old, dir), "a folder that exists is never overwritten");
        assertEquals("{\"mine\":1}", Files.readString(dir.resolve("state.json")));
        assertFalse(ConfigDir.migrate(tmp.resolve("none"), tmp.resolve("new")));
    }
}
