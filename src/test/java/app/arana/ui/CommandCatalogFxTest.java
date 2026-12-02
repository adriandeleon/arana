package app.arana.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;
import javafx.stage.Window;

import app.arana.i18n.Catalog;
import app.arana.run.AppState;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * KBD-03: every registered command's title and description come from the catalog. PAL-02: the palette lists every
 * command, greys the ones that can't run and says why, and shows the description of the row under the cursor.
 */
@Tag("fx")
class CommandCatalogFxTest {

    private static MainWindow window;

    @BeforeAll
    static void open() throws Exception {
        FxTestSupport.boot();
        window = FxTestSupport.call(() -> {
            var state = new AppState();
            state.shareHistoryWithEditora = false;
            var w = new MainWindow(new Stage(), state);
            w.show();
            return w;
        });
    }

    @AfterAll
    static void close() throws Exception {
        FxTestSupport.run(() -> {
            for (Window w : List.copyOf(Window.getWindows())) {
                if (w instanceof Stage s) {
                    s.close();
                }
            }
        });
    }

    @Test
    void everyCommandHasItsTitleAndDescriptionInTheCatalog() throws Exception {
        List<String> missing = new ArrayList<>();
        for (Commands.Command c : FxTestSupport.call(() -> window.commands().all())) {
            for (String key : List.of("command." + c.id(), "command." + c.id() + ".desc")) {
                if (!Catalog.has(key) || Catalog.text(key).isBlank()) {
                    missing.add(key);
                }
            }
            if (Catalog.has("command." + c.id())) {
                assertEquals(
                        Catalog.text("command." + c.id()), c.title(), c.id() + " reads its title from the catalog");
                assertEquals(Catalog.text("command." + c.id() + ".desc"), c.description());
            }
            // Every reason a gate can give is in the catalog too (PAL-02).
            String why = FxTestSupport.call(c::whyNot);
            assertFalse(why.isBlank(), c.id());
        }
        assertEquals(List.of(), missing);
    }

    /** The catalog holds no command the app doesn't register: a renamed command leaves no stale title behind. */
    @Test
    void theCatalogHoldsOnlyRegisteredCommands() throws Exception {
        var catalog = new Properties();
        try (var in = Catalog.class.getResourceAsStream("/app/arana/i18n/messages.properties")) {
            catalog.load(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
        }
        List<String> ids = FxTestSupport.call(
                () -> window.commands().all().stream().map(Commands.Command::id).toList());
        List<String> stale = catalog.stringPropertyNames().stream()
                .filter(k -> k.startsWith("command."))
                .map(k -> k.substring("command.".length()).replaceAll("\\.desc$", ""))
                .filter(id -> !ids.contains(id))
                .distinct()
                .toList();
        assertEquals(List.of(), stale);
    }

    /** PAL-02: a command that can't run is listed, greyed, with why; Enter on it does nothing. */
    @Test
    void thePaletteListsCommandsThatCantRunGreyedWithWhy() throws Exception {
        FxTestSupport.run(() -> window.commands().run("palette.commands"));
        var palette = FxTestSupport.call(
                () -> (CommandPalette) window.requestPane().getScene().getRoot().lookup(".palette-layer"));
        var search = FxTestSupport.call(() -> (javafx.scene.control.TextField) palette.lookup(".palette-search"));
        FxTestSupport.run(() -> search.setText(">Send request"));
        long until = System.nanoTime() + 10_000_000_000L;
        while (!FxTestSupport.call(palette::about).equals(Catalog.text("unavailable.noRequest"))) {
            assertTrue(System.nanoTime() < until, "the greyed Send request and its reason: " + palette.about());
            Thread.sleep(20);
        }
        FxTestSupport.run(() -> search.fireEvent(
                new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false)));
        assertTrue(FxTestSupport.call(palette::isOpen), "Enter on a greyed command leaves the palette open");

        FxTestSupport.run(() -> search.setText(">Settings"));
        until = System.nanoTime() + 10_000_000_000L;
        while (!FxTestSupport.call(palette::about).equals(Catalog.text("command.settings.open.desc"))) {
            assertTrue(System.nanoTime() < until, "the description of the selected command: " + palette.about());
            Thread.sleep(20);
        }
        FxTestSupport.run(palette::hide);
    }

    /** KBD-09: every command a keymap binds is registered: a renamed command leaves no dead binding. */
    @Test
    void everyKeymapBindsOnlyRegisteredCommands() throws Exception {
        List<String> ids = FxTestSupport.call(
                () -> window.commands().all().stream().map(Commands.Command::id).toList());
        for (String keymap : app.arana.keys.Keymap.PRESETS) {
            for (boolean mac : List.of(false, true)) {
                List<String> unknown = app.arana.keys.Keymap.load(keymap, mac).bindings().keySet().stream()
                        .filter(id -> !ids.contains(id))
                        .toList();
                assertEquals(List.of(), unknown, keymap + (mac ? ".mac" : ""));
            }
        }
    }

    /** An Emacs chord of two keys runs its command, and the first key alone runs nothing. */
    @Test
    void aTwoKeyChordRunsItsCommand() throws Exception {
        var ran = new java.util.concurrent.atomic.AtomicInteger();
        var commands = new Commands();
        commands.addTitled("test.save", "Save", ran::incrementAndGet);
        commands.setBindings(new app.arana.keys.Keybindings(
                app.arana.keys.Keymap.load("emacs", false), java.util.Map.of("test.save", "C-x C-s"), false));
        var prefixes = new ArrayList<String>();
        commands.setOnPrefix(prefixes::add);
        KeyEvent first = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.X, false, true, false, false);
        KeyEvent second = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.S, false, true, false, false);
        commands.dispatch(first);
        assertEquals(0, ran.get());
        assertTrue(first.isConsumed(), "the prefix is held, not typed");
        assertEquals(1, prefixes.size());
        assertTrue(prefixes.getFirst().startsWith("C-x …"), prefixes.getFirst());
        assertTrue(prefixes.getFirst().contains("C-s Save"), "the hint names what C-s runs (KBD-14)");
        commands.dispatch(second);
        assertEquals(1, ran.get());
        assertEquals(2, prefixes.size());
        assertEquals("", prefixes.getLast(), "the hint goes once the chord is complete");
    }

    /** KBD-09: switching to the Emacs keymap takes effect at once, in the dispatch and in the menus' chords. */
    @Test
    void switchingTheKeymapTakesEffectAtOnce() throws Exception {
        try {
            FxTestSupport.run(() -> window.setKeymap("emacs"));
            assertEquals(
                    "C-x C-s",
                    FxTestSupport.call(() ->
                            window.commands().byId("file.save").orElseThrow().shortcutText()));
            boolean menuShowsIt = FxTestSupport.call(() -> {
                var bar = (javafx.scene.control.MenuBar)
                        window.requestPane().getScene().getRoot().lookup(".app-menu-bar");
                return bar.getMenus().stream()
                        .flatMap(m -> m.getItems().stream())
                        .filter(item -> "file.save".equals(item.getUserData()))
                        // A drawn row in the window, or, in macOS's system menu bar, a plain row whose text ends
                        // with its chord.
                        .anyMatch(item -> item instanceof javafx.scene.control.CustomMenuItem c
                                ? c.getContent().getAccessibleText().contains("C-x C-s")
                                : item.getText() != null && item.getText().contains("C-x C-s"));
            });
            assertTrue(menuShowsIt, "the menu row shows the new chord");
        } finally {
            FxTestSupport.run(() -> window.setKeymap("cua"));
        }
        assertEquals(
                "Ctrl+S",
                FxTestSupport.call(() -> window.commands()
                                .byId("file.save")
                                .orElseThrow()
                                .shortcutText())
                        .replace("⌘", "Ctrl+"));
    }
}
