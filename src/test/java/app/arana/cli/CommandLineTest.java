package app.arana.cli;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommandLineTest {

    @Test
    void helpVersionAndAFolder() {
        assertTrue(CommandLine.parse(new String[] {"--help"}).help());
        assertTrue(CommandLine.parse(new String[] {"-h"}).help());
        for (String v : List.of("--version", "-v", "-V")) {
            assertTrue(CommandLine.parse(new String[] {v}).version(), v);
        }
        CommandLine c = CommandLine.parse(new String[] {"~/api"});
        assertEquals(List.of("~/api"), c.folders());
        assertNull(c.error());
    }

    @Test
    void anUnknownOptionWithOneOrTwoDashesIsRefused() {
        assertEquals(
                "unknown option --frobnicate",
                CommandLine.parse(new String[] {"--frobnicate"}).error());
        assertEquals("unknown option -x", CommandLine.parse(new String[] {"-x"}).error());
        assertEquals(List.of(), CommandLine.parse(new String[] {"~/api", "-x"}).folders());
    }

    @Test
    void aLoneDashAndEverythingAfterDoubleDashAreFolders() {
        assertEquals(List.of("-"), CommandLine.parse(new String[] {"-"}).folders());
        CommandLine c = CommandLine.parse(new String[] {"--", "--weird-name", "-x"});
        assertNull(c.error());
        assertEquals(List.of("--weird-name", "-x"), c.folders());
    }

    @Test
    void skipsTheLaunchersJvmOptionsWithTheirValues() {
        CommandLine c = CommandLine.parse(new String[] {
            "--add-exports",
            "javafx.graphics/com.sun.glass.ui=ALL-UNNAMED",
            "--add-opens=java.base/java.lang=ALL-UNNAMED",
            "-p",
            "/opt/arana/lib",
            "--add-exports=a/b=c",
            "~/api"
        });
        assertNull(c.error());
        assertEquals(List.of("~/api"), c.folders());
    }

    @Test
    void configDirAndDevChooseTheConfigFolder() {
        CommandLine c = CommandLine.parse(new String[] {"--config-dir", "/tmp/a", "~/api"});
        assertNull(c.error());
        assertEquals("/tmp/a", c.configDir());
        assertEquals(List.of("~/api"), c.folders());
        assertEquals(
                "/tmp/b",
                CommandLine.parse(new String[] {"--config-dir=/tmp/b"}).configDir());
        assertTrue(CommandLine.parse(new String[] {"--dev"}).dev());
        assertEquals(
                "--config-dir needs a folder",
                CommandLine.parse(new String[] {"--config-dir"}).error());
        assertEquals(
                "--config-dir needs a folder",
                CommandLine.parse(new String[] {"--config-dir="}).error());
        assertTrue(CommandLine.usage().contains("--config-dir"));
        assertTrue(CommandLine.usage().contains("--dev"));
    }

    /** CLI-05: --report asks for the problem report instead of the app. */
    @Test
    void reportAsksForTheProblemReport() {
        assertTrue(CommandLine.parse(new String[] {"--report"}).report());
        assertFalse(CommandLine.parse(new String[] {"~/api"}).report());
        assertTrue(CommandLine.usage().contains("--report"));
    }

    /** CLI-07: --new-instance asks for a second process instead of a hand-off. */
    @Test
    void newInstanceAsksForASecondProcess() {
        assertTrue(CommandLine.parse(new String[] {"--new-instance", "~/api"}).newInstance());
        assertFalse(CommandLine.parse(new String[] {"~/api"}).newInstance());
        assertTrue(CommandLine.usage().contains("--new-instance"));
    }

    /** CLI-04, CLI-06: --no-session is an option, and the usage line lists files…. */
    @org.junit.jupiter.api.Test
    void noSessionAndFiles() {
        CommandLine cli = CommandLine.parse(new String[] {"--no-session", "a.http", "b.http"});
        org.junit.jupiter.api.Assertions.assertTrue(cli.noSession());
        org.junit.jupiter.api.Assertions.assertEquals(java.util.List.of("a.http", "b.http"), cli.folders());
        org.junit.jupiter.api.Assertions.assertFalse(
                CommandLine.parse(new String[] {"a.http"}).noSession());
        String usage = CommandLine.usage().lines().findFirst().orElseThrow();
        org.junit.jupiter.api.Assertions.assertTrue(usage.contains("[files…]"), usage);
    }
}
