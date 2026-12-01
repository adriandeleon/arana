package app.arana;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MainTest {

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private final ByteArrayOutputStream err = new ByteArrayOutputStream();

    private int run(String... args) {
        return Main.run(
                args,
                new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8));
    }

    @Test
    void anUnknownOptionStopsTheLaunchWithStatusTwoAndSaysHowToGetHelp() {
        assertEquals(2, run("--nope"));
        String e = err.toString(StandardCharsets.UTF_8);
        assertTrue(e.contains("unknown option --nope"), e);
        assertTrue(e.contains("arana --help"), e);
    }

    @Test
    void helpAndVersionPrintInPlainEnglishAndExit() {
        assertEquals(0, run("--help"));
        assertTrue(out.toString(StandardCharsets.UTF_8).startsWith("Usage: arana"));
        out.reset();
        assertEquals(0, run("--version"));
        assertTrue(out.toString(StandardCharsets.UTF_8).startsWith("Arana "), out.toString(StandardCharsets.UTF_8));
    }

    @Test
    void aFolderLaunchesTheApp() {
        assertEquals(Main.LAUNCH, run("some/folder"));
        assertEquals(List.of("some/folder"), Main.folders);
    }
}
