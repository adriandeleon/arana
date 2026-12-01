package app.arana;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** OS-02: one class answers which OS the app runs on. */
class OsTest {

    @AfterEach
    void reset() {
        Os.override(null);
    }

    @Test
    void namesParse() {
        assertEquals(Os.Kind.MAC, Os.parse("Mac OS X"));
        assertEquals(Os.Kind.WINDOWS, Os.parse("Windows 11"));
        assertEquals(Os.Kind.LINUX, Os.parse("Linux"));
        assertEquals(Os.Kind.LINUX, Os.parse("FreeBSD"));
    }

    @Test
    void anOverrideWins() {
        Os.override(Os.Kind.WINDOWS);
        assertTrue(Os.isWindows());
        assertFalse(Os.isMac());
        Os.override(Os.Kind.MAC);
        assertTrue(Os.isMac());
        Os.override(Os.Kind.LINUX);
        assertTrue(Os.isLinux());
        assertFalse(Os.description().isBlank());
    }
}
