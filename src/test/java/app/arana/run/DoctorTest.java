package app.arana.run;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import app.arana.i18n.Catalog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** DIAG-07: each row says how it went, and a row with a problem says what to do and where to read more. */
class DoctorTest {

    @BeforeEach
    void english() {
        Catalog.init("en");
    }

    @Test
    void aMissingNodeWarnsWithWhatToInstall() {
        Doctor.Check node = Doctor.node("", "node"); // the PATH search found nothing: it hands back the bare name
        assertEquals("Node.js", node.name());
        assertEquals(Doctor.Status.WARNING, node.status(), "only request scripts need Node.js: a warning");
        assertNotNull(node.fix());
        assertTrue(node.fix().startsWith("Only request scripts need Node.js"), node.fix());
        assertEquals(Doctor.NODE_DOWNLOAD, node.link());
    }

    @Test
    void aChosenPathThatIsNoProgramFails(@TempDir Path dir) {
        String chosen = dir.resolve("no-such-node").toString();
        Doctor.Check node = Doctor.node(chosen, "/usr/bin/node");
        assertEquals(Doctor.Status.FAILED, node.status(), "Settings names it, so it is what scripts would run");
        assertTrue(node.detail().contains(chosen), node.detail());
        assertNotNull(node.fix());
        assertEquals(Doctor.NODE_DOWNLOAD, node.link());
    }

    @Test
    @DisabledOnOs(OS.WINDOWS) // a shell script stands in for node
    void aNodeThatSaysItsVersionIsOk(@TempDir Path dir) throws Exception {
        Path node = script(dir, "node", "echo v22.4.1");
        Doctor.Check check = Doctor.node(node.toString(), "node");
        assertEquals(Doctor.Status.OK, check.status());
        assertTrue(check.detail().startsWith("v22.4.1 · "), check.detail());
        assertNull(check.fix());
        assertNull(check.link());
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void aNodeThatWontSayItsVersionFails(@TempDir Path dir) throws Exception {
        Path node = script(dir, "node", "exit 3");
        Doctor.Check check = Doctor.node("", node.toString()); // found on the PATH this time
        assertEquals(Doctor.Status.FAILED, check.status());
        assertTrue(check.fix().startsWith("Reinstall Node.js"), check.fix());
    }

    @Test
    void anOldJavaFailsWithWhereToGetANewerOne() {
        Doctor.Check old = Doctor.java(Doctor.JAVA - 1);
        assertEquals(Doctor.Status.FAILED, old.status());
        assertEquals("Arana needs Java " + Doctor.JAVA + " or newer.", old.fix());
        assertEquals(Doctor.JAVA_DOWNLOAD, old.link());
        assertEquals(Doctor.Status.OK, Doctor.java(Runtime.version().feature()).status(), "the tests run on it");
    }

    @Test
    void theFoldersAreCheckedAndAMissingOpenFolderFails(@TempDir Path dir) {
        Path config = dir.resolve("config");
        Path history = config.resolve("not-made-yet").resolve("history"); // made on the first save: that is fine
        Path gone = dir.resolve("a-folder-since-deleted");
        Map<String, Doctor.Check> rows = byName(Doctor.run("", config, history, gone));
        assertEquals(Doctor.Status.OK, rows.get("Config folder").status());
        assertEquals(Doctor.Status.OK, rows.get("History folder").status());
        Doctor.Check folder = rows.get("Open folder");
        assertEquals(Doctor.Status.FAILED, folder.status());
        assertTrue(folder.fix().startsWith("Arana can't read this folder"), folder.fix());
        assertTrue(rows.containsKey("Java") && rows.containsKey("JavaFX") && rows.containsKey("Node.js"));
        assertFalse(byName(Doctor.run("", config, history, null)).containsKey("Open folder"), "no folder, no row");
    }

    @Test
    void aFolderUnderAFileCantBeWritten(@TempDir Path dir) throws Exception {
        Path file = Files.writeString(dir.resolve("a-file"), "");
        assertFalse(Doctor.writable(file.resolve("config")));
        assertTrue(Doctor.writable(dir.resolve("new").resolve("deeper")));
    }

    private static Map<String, Doctor.Check> byName(List<Doctor.Check> checks) {
        return checks.stream().collect(Collectors.toMap(Doctor.Check::name, c -> c));
    }

    private static Path script(Path dir, String name, String body) throws Exception {
        Path p = Files.writeString(dir.resolve(name), "#!/bin/sh\n" + body + "\n");
        assertTrue(p.toFile().setExecutable(true));
        return p;
    }
}
