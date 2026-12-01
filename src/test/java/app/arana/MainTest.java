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

    /**
     * CLI-07: with an Arana running on the config folder, a second launch hands it its folder, made absolute, and
     * exits; with --new-instance it launches instead.
     */
    @Test
    void aSecondLaunchHandsItsFolderToTheRunningOne(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws Exception {
        java.nio.file.Path before = app.arana.run.AppState.configDir();
        var received = new java.util.concurrent.LinkedBlockingQueue<List<String>>();
        try (var running = app.arana.instance.SingleInstance.listen(dir, received::add)) {
            org.junit.jupiter.api.Assumptions.assumeTrue(running != null, "no Unix-domain sockets here");
            assertEquals(0, run("--config-dir", dir.toString(), "api"));
            List<String> args = received.poll(10, java.util.concurrent.TimeUnit.SECONDS);
            assertEquals(
                    List.of(java.nio.file.Path.of("api")
                            .toAbsolutePath()
                            .normalize()
                            .toString()),
                    args);
            assertTrue(out.toString(StandardCharsets.UTF_8).contains("already running"));

            assertEquals(Main.LAUNCH, run("--config-dir", dir.toString(), "--new-instance", "api"));
            assertTrue(received.isEmpty(), "--new-instance hands nothing off");
        } finally {
            app.arana.run.AppState.useConfigDir(before);
            Main.newInstance = false;
        }
    }
}
