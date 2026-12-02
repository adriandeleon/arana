package app.arana.keys;

import java.util.List;
import java.util.Map;

import javafx.scene.input.KeyCode;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** KBD-09, KBD-11, KBD-21: the bundled keymaps, their macOS variant, and the layers the bindings apply. */
class KeymapTest {

    /** KBD-09: CUA, its macOS variant and Emacs ship as JSON resources, and every chord in them parses. */
    @Test
    void theKeymapsShipAndEveryChordParses() {
        for (String id : Keymap.PRESETS) {
            for (boolean mac : List.of(false, true)) {
                Keymap keymap = Keymap.load(id, mac);
                assertFalse(keymap.bindings().isEmpty(), id);
                keymap.bindings()
                        .forEach((command, chords) -> chords.forEach(chord -> assertNotNull(
                                KeyStroke.parseSequence(chord),
                                id + (mac ? ".mac" : "") + ": " + command + " = " + chord)));
            }
        }
        assertTrue(Keymap.hasMacVariant("cua"));
        assertTrue(Keymap.load("emacs").emacs());
        assertFalse(Keymap.load("cua").emacs());
    }

    /** KBD-21: the macOS variant binds the same commands as the keymap it varies; Cmd takes Ctrl's place. */
    @Test
    void theMacVariantBindsTheSameCommands() {
        Keymap cua = Keymap.load("cua", false);
        Keymap mac = Keymap.load("cua", true);
        assertEquals(cua.bindings().keySet(), mac.bindings().keySet());
        assertEquals(List.of("Ctrl+S"), cua.bindings().get("file.save"));
        assertEquals(List.of("Cmd+S"), mac.bindings().get("file.save"));
        assertFalse(mac.bindings().get("history.show").getFirst().equals("Cmd+H"), "Cmd+H hides the app on macOS");
    }

    /** KBD-11: the user's binding has the last word; the keymap binding it displaced is reported. */
    @Test
    void theUsersBindingsGoOnTopOfTheKeymap() {
        Keymap cua = Keymap.load("cua", false);
        var bindings = new Keybindings(cua, Map.of("request.new", "Ctrl+S", "app.quit", ""), false);
        assertEquals(List.of("request.new"), bindings.commandsFor(seq("Ctrl+S")), "the user took Ctrl+S");
        assertEquals("request.new", bindings.conflicts().get("file.save"));
        assertEquals("", bindings.label("app.quit"), "a blank binding unbinds");
        assertEquals("Ctrl+S", bindings.label("request.new"));
        assertEquals("", bindings.label("file.save"));
    }

    /** A chord may run several commands in the keymap (Esc): the first that can run wins, so both stay bound. */
    @Test
    void aSharedChordKeepsEveryCommandInOrder() {
        var bindings = new Keybindings(Keymap.load("cua", false), Map.of(), false);
        assertEquals(List.of("request.cancel", "response.backToRunAll"), bindings.commandsFor(seq("Esc")));
    }

    /** Emacs chords of two keys: the first is a prefix, the pair runs the command. */
    @Test
    void anEmacsChordOfTwoKeysIsAPrefixThenACommand() {
        var bindings = new Keybindings(Keymap.load("emacs", false), Map.of(), false);
        assertTrue(bindings.isPrefix(seq("C-x")));
        assertEquals(List.of("file.save"), bindings.commandsFor(seq("C-x C-s")));
        assertEquals("C-x C-s", bindings.label("file.save"));
        assertEquals(List.of("find.show"), bindings.commandsFor(seq("C-s")));
    }

    /** A user binding is saved as text that reads back to the same keys, on any OS. */
    @Test
    void aBindingsTextReadsBackToTheSameKeys() {
        List<KeyStroke> keys = List.of(
                new KeyStroke(false, true, false, false, false, KeyCode.X),
                new KeyStroke(false, false, true, true, false, KeyCode.COMMA));
        assertEquals(keys, KeyStroke.parseSequence(KeyStroke.text(keys)));
    }

    private static List<KeyStroke> seq(String text) {
        List<KeyStroke> parsed = KeyStroke.parseSequence(text);
        assertNotNull(parsed, text);
        return parsed.stream().map(s -> s.resolve(false)).toList();
    }

    /**
     * KBD-10: IntelliJ, VS Code and Sublime ship beside CUA and Emacs, each with its macOS variant binding the same
     * commands; and every keymap binds the text zoom (WIN-09) and the moves between the window's areas (ACC-06).
     */
    @Test
    void everyKeymapHasItsMacVariantAndBindsTheZoomAndTheAreas() {
        for (String id : List.of("intellij", "vscode", "sublime")) {
            assertTrue(Keymap.PRESETS.contains(id), id);
            assertTrue(Keymap.hasMacVariant(id), id + ".mac.json");
            assertEquals(
                    Keymap.load(id, false).bindings().keySet(),
                    Keymap.load(id, true).bindings().keySet(),
                    id + " and its macOS variant bind the same commands");
        }
        for (String id : Keymap.PRESETS) {
            for (boolean mac : List.of(false, true)) {
                var bindings = Keymap.load(id, mac).bindings();
                for (String command : List.of(
                        "view.textZoomIn",
                        "view.textZoomOut",
                        "view.textZoomReset",
                        "view.nextArea",
                        "view.previousArea")) {
                    assertTrue(bindings.containsKey(command), id + (mac ? ".mac" : "") + " binds " + command);
                }
            }
        }
    }
}
