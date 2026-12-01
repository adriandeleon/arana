package app.arana.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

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
        assertEquals("unknown option --frobnicate", CommandLine.parse(new String[] {"--frobnicate"}).error());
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
            "--add-exports", "javafx.graphics/com.sun.glass.ui=ALL-UNNAMED",
            "--add-opens=java.base/java.lang=ALL-UNNAMED",
            "-p", "/opt/arana/lib",
            "--add-exports=a/b=c",
            "~/api"});
        assertNull(c.error());
        assertEquals(List.of("~/api"), c.folders());
    }
}
