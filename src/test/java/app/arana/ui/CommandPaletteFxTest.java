package app.arana.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ListCell;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;

import app.arana.keys.KeyStroke;
import app.arana.keys.Keybindings;
import app.arana.keys.Keymap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The palette reads its lists once per opening (PERF-08), every row draws its own badge, it ranks and moves as the
 * Command Palette and Quick Open templates ask, and its pickers name what they choose.
 */
@Tag("fx")
class CommandPaletteFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.boot();
    }

    @Test
    void typingFiltersWhatWasReadOnceAndEveryRowKeepsItsBadge() throws Exception {
        var reads = new AtomicInteger();
        List<CommandPalette.Item> requests = List.of(
                new CommandPalette.Item("Request", "List users", "", "", "GET", () -> {}),
                new CommandPalette.Item("Request", "Create user", "", "", "POST", () -> {}),
                new CommandPalette.Item("Request", "Delete user", "", "", "DELETE", () -> {}));
        CommandPalette palette = FxTestSupport.call(() -> {
            var p = new CommandPalette(
                    List::of,
                    () -> {
                        reads.incrementAndGet();
                        return requests;
                    },
                    List::of);
            var stage = new Stage();
            stage.setScene(new Scene(new javafx.scene.layout.StackPane(p), 800, 600));
            stage.show();
            p.show(CommandPalette.Mode.REQUESTS);
            return p;
        });
        for (String typed : List.of("#u", "#us", "#", "#user")) {
            FxTestSupport.run(() -> palette.lookupAll(".text-field").forEach(n -> {
                if (n instanceof javafx.scene.control.TextField f) {
                    f.setText(typed);
                }
            }));
            FxTestSupport.run(() -> {}); // the filter runs on the next pass
        }
        assertEquals(1, reads.get(), "read once per opening, filtered as typed");
        List<Boolean> badges = List.of();
        long until = System.nanoTime() + 10_000_000_000L;
        while (badges.size() < 3 && System.nanoTime() < until) {
            badges = FxTestSupport.call(() -> {
                palette.applyCss();
                palette.layout();
                return palette.lookupAll(".list-cell").stream()
                        .map(n -> (ListCell<?>) n)
                        .filter(c -> !c.isEmpty())
                        .map(c -> c.getGraphic() instanceof Parent row && row.lookup(".method-badge") != null)
                        .toList();
            });
            Thread.sleep(20); // the list lays its rows out on a pulse
        }
        assertEquals(3, badges.size());
        assertTrue(badges.stream().allMatch(b -> b), "every row has its badge: " + badges);
        FxTestSupport.run(() -> palette.getScene().getWindow().hide());
    }

    private static CommandPalette.Item command(String id, String title, String description) {
        return new CommandPalette.Item("General", title, "", "", null, () -> {}, description, null, id, false);
    }

    /** KBD-06: a title that holds the query outranks a fuzzy hit; an id's words find a command; a description never. */
    @Test
    void theTitleRanksFirstTheIdFindsAndTheDescriptionIsOnlyShown() {
        var rename = command("request.rename", "Rename request", "Renames the request.");
        var runAll = command("request.runAll", "Run all requests in this file", "Runs every request.");
        assertTrue(CommandPalette.rank("ren", rename) > CommandPalette.rank("ren", runAll));
        var settings = command("settings.open", "Settings", "Opens Settings.");
        assertTrue(CommandPalette.rank("open", settings) > Integer.MIN_VALUE, "found by the words of its id");
        assertTrue(
                CommandPalette.rank("settings", settings) > CommandPalette.rank("open", settings),
                "its title outranks its id");
        var palette = command("palette.show", "Command palette", "Searches commands, requests and environments.");
        assertEquals(Integer.MIN_VALUE, CommandPalette.rank("searches", palette), "the description is not matched");
    }

    /** PAL-08: the help key is the first of Ctrl+H, F1 and Shift+F1 that the keymap leaves free. */
    @Test
    void theHelpKeyIsTheFirstFreeOne() {
        assertEquals(
                KeyStroke.parse("Shift+F1"),
                CommandPalette.helpKey(new Keybindings(Keymap.load("cua", false), Map.of(), false)),
                "CUA binds Ctrl+H (history) and F1 (shortcuts)");
        assertEquals(
                KeyStroke.parse("F1"),
                CommandPalette.helpKey(new Keybindings(Keymap.load("emacs", false), Map.of(), false)));
        assertEquals(
                KeyStroke.parse("Ctrl+H"),
                CommandPalette.helpKey(new Keybindings(Keymap.load("cua", true), Map.of(), true)),
                "on macOS Ctrl+H is the Control key, which the Mac keymap leaves free");
    }

    private static CommandPalette open(List<CommandPalette.Item> commands, List<CommandPalette.Item> requests)
            throws Exception {
        return FxTestSupport.call(() -> {
            var p = new CommandPalette(() -> commands, () -> requests, List::of);
            var stage = new Stage();
            stage.setScene(new Scene(new javafx.scene.layout.StackPane(p), 900, 700));
            stage.show();
            return p;
        });
    }

    private static TextField field(CommandPalette p) {
        return (TextField) p.lookup(".palette-search");
    }

    private static void press(CommandPalette p, KeyCode code, boolean ctrl, boolean alt, boolean shift)
            throws Exception {
        FxTestSupport.run(
                () -> field(p).fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, shift, ctrl, alt, false)));
    }

    /**
     * The shortcut key with {@code code}. JavaFX reads it as Cmd on a Mac and Ctrl elsewhere, from the platform the
     * test runs on; holding both is the shortcut on either.
     */
    private static void shortcut(CommandPalette p, KeyCode code) throws Exception {
        FxTestSupport.run(
                () -> field(p).fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, true, false, true)));
    }

    /** QOPEN-02, QOPEN-04, QOPEN-10: a picker names what it chooses, opens on the value in force, never blank. */
    @Test
    void aPickerHasATitleOpensOnTheCurrentValueAndSaysWhenItIsEmpty() throws Exception {
        CommandPalette p = open(List.of(), List.of());
        var items = List.of(
                new CommandPalette.Item("Theme", "System", "", "", null, () -> {}),
                new CommandPalette.Item("Theme", "Light", "", "", null, () -> {}).current(true),
                new CommandPalette.Item("Theme", "Dark", "", "", null, () -> {}));
        FxTestSupport.run(() -> p.pick("Which theme?", items));
        FxTestSupport.run(() -> {}); // the filter runs on the next pass
        assertEquals("Which theme?", FxTestSupport.call(p::heading));
        assertEquals(1, FxTestSupport.call(p::selectedIndex), "the theme in force is selected");
        assertEquals(List.of("System", "Light", "Dark"), FxTestSupport.call(p::titles), "the supplier's own order");

        FxTestSupport.run(() -> p.show(CommandPalette.Mode.REQUESTS));
        FxTestSupport.run(() -> {});
        assertTrue(FxTestSupport.call(p::titles).isEmpty());
        assertEquals(
                app.arana.i18n.Catalog.tr("palette.empty.requests"),
                FxTestSupport.call(p::placeholderText),
                "an empty picker says so");
        assertEquals(app.arana.i18n.Catalog.tr("command.palette.requests"), FxTestSupport.call(p::heading));

        FxTestSupport.run(() -> p.show(CommandPalette.Mode.ALL));
        FxTestSupport.run(() -> {});
        assertEquals("", FxTestSupport.call(p::heading), "the palette itself has no title");
        FxTestSupport.run(() -> p.getScene().getWindow().hide());
    }

    /**
     * PAL-06, QOPEN-06, PAL-08, PAL-09: the keymap's line and page keys move, Ctrl+Home and Ctrl+End go to the
     * ends, the help key opens the selected command's page, and a new keymap takes over at once.
     */
    @Test
    void theKeymapsKeysMoveAndHelp() throws Exception {
        var commands = new ArrayList<CommandPalette.Item>();
        for (int i = 0; i < 20; i++) {
            commands.add(command("test.c" + i, "Command " + i, ""));
        }
        CommandPalette p = open(commands, List.of());
        var opened = new ArrayList<String>();
        FxTestSupport.run(() -> {
            p.setHelp(opened::add);
            p.rebind(new Keybindings(Keymap.load("emacs", false), Map.of(), false));
            p.show(CommandPalette.Mode.COMMANDS);
        });
        FxTestSupport.run(() -> {});
        assertEquals(0, FxTestSupport.call(p::selectedIndex));
        press(p, KeyCode.N, true, false, false); // C-n
        assertEquals(1, FxTestSupport.call(p::selectedIndex));
        press(p, KeyCode.V, true, false, false); // C-v: a page
        assertEquals(1 + CommandPalette.VISIBLE_ROWS, FxTestSupport.call(p::selectedIndex));
        press(p, KeyCode.V, false, true, false); // M-v: back a page
        assertEquals(1, FxTestSupport.call(p::selectedIndex));
        press(p, KeyCode.P, true, false, false); // C-p
        assertEquals(0, FxTestSupport.call(p::selectedIndex));
        shortcut(p, KeyCode.END);
        assertEquals(19, FxTestSupport.call(p::selectedIndex));
        shortcut(p, KeyCode.HOME);
        assertEquals(0, FxTestSupport.call(p::selectedIndex));
        press(p, KeyCode.F1, false, false, false); // the help key in Emacs, which keeps C-h for its own
        assertEquals(List.of("test.c0"), opened);

        // CUA binds no line keys: Ctrl+N stays a key of the field, and the arrows still move.
        FxTestSupport.run(() -> p.rebind(new Keybindings(Keymap.load("cua", false), Map.of(), false)));
        press(p, KeyCode.N, true, false, false);
        assertEquals(0, FxTestSupport.call(p::selectedIndex));
        press(p, KeyCode.DOWN, false, false, false);
        assertEquals(1, FxTestSupport.call(p::selectedIndex));
        press(p, KeyCode.F1, false, false, true); // Shift+F1, CUA's help key
        assertEquals(List.of("test.c0", "test.c1"), opened);
        FxTestSupport.run(() -> p.getScene().getWindow().hide());
    }

    /** KBD-14: a waiting prefix lists the keys that can follow it, with the commands they run. */
    @Test
    void aPrefixListsWhatCanFollowIt() {
        var c = new Commands();
        c.add("file.save", "File", () -> {});
        c.add("folder.open", "File", () -> {});
        c.setBindings(new Keybindings(Keymap.load("emacs", false), Map.of(), false));
        String hint = c.prefixHint(KeyStroke.parseSequence("C-x"));
        assertTrue(hint.startsWith("C-x …"), hint);
        assertTrue(hint.contains("C-s " + app.arana.i18n.Catalog.tr("command.file.save")), hint);
    }
}
