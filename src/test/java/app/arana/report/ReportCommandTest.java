package app.arana.report;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import app.arana.DebugLog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** CLI-05: the redacted report goes in the current folder, its path is printed and the issue opens. */
class ReportCommandTest {

    private final Redactor redactor = new Redactor("/home/jdoe", "jdoe", "");

    @Test
    void theReportGoesInTheCurrentFolderAndItsPathIsPrinted(@TempDir Path config, @TempDir Path here) throws Exception {
        Files.writeString(config.resolve(DebugLog.FILE), "opened /home/jdoe/api.http for jdoe\n");
        var out = new ByteArrayOutputStream();
        List<String> opened = new ArrayList<>();
        int code = ReportCommand.run(
                config, here, new PrintStream(out, true, StandardCharsets.UTF_8), url -> opened.add(url), redactor);
        assertEquals(0, code);
        Path file = here.resolve(ReportCommand.FILE);
        String text = Files.readString(file);
        assertTrue(text.contains("opened ~/api.http for <user>"), text);
        assertFalse(text.contains("jdoe"), text);
        assertTrue(out.toString(StandardCharsets.UTF_8)
                .contains(file.toAbsolutePath().toString()));
        assertEquals(1, opened.size());
        assertTrue(opened.getFirst().contains("template=bug_report.yml"));
    }

    @Test
    void aCurrentFolderThatCantBeWrittenSendsTheReportToTheTempFolder(@TempDir Path config, @TempDir Path base)
            throws Exception {
        Path missing = base.resolve("no/such/folder");
        var out = new ByteArrayOutputStream();
        int code = ReportCommand.run(
                config, missing, new PrintStream(out, true, StandardCharsets.UTF_8), url -> true, redactor);
        assertEquals(0, code);
        Path temp = Path.of(System.getProperty("java.io.tmpdir")).resolve(ReportCommand.FILE);
        try {
            assertTrue(Files.isRegularFile(temp));
            assertTrue(out.toString(StandardCharsets.UTF_8)
                    .contains(temp.toAbsolutePath().toString()));
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
