package app.arana.ui;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import javafx.scene.Scene;
import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;

import app.arana.run.AppState;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The find bar (Pauta's find bar template) over a text area, over the response body's code area, and in the app. */
@Tag("fx")
class FindBarFxTest {

    private static final String TEXT = "alpha beta\nAlpha gamma\nbeta alpha\n";

    private Stage stage;
    private TextArea area;
    private FindBar bar;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.boot();
    }

    @BeforeEach
    void open() throws Exception {
        Debounce.immediate = true;
        FxTestSupport.run(() -> {
            area = new TextArea(TEXT);
            bar = new FindBar(FindBar.over(area), "the text");
            stage = new Stage();
            stage.setScene(new Scene(new VBox(bar, area), 600, 300));
            stage.show();
        });
    }

    @AfterEach
    void close() throws Exception {
        Debounce.immediate = false;
        FxTestSupport.run(() -> stage.close());
    }

    @AfterAll
    static void closeAll() throws Exception {
        FxTestSupport.run(() -> {
            for (Window w : List.copyOf(Window.getWindows())) {
                if (w instanceof Stage s) {
                    s.close();
                }
            }
        });
    }

    /** {@code code} with the platform's Shortcut key: Cmd on macOS, Ctrl elsewhere. */
    private static KeyEvent shortcut(KeyCode code) {
        boolean mac = app.arana.Os.isMac();
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, !mac, false, mac);
    }

    private static KeyEvent key(KeyCode code, boolean shift) {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, shift, false, false, false);
    }

    /** Waits for the background search to land: a new query runs off the FX thread. */
    private void settle() throws Exception {
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (FxTestSupport.call(bar::searching)) {
            if (System.nanoTime() > until) {
                throw new AssertionError("the search never finished");
            }
            Thread.sleep(5);
        }
        FxTestSupport.run(() -> {}); // let the result's runLater run
    }

    private void type(String query) throws Exception {
        FxTestSupport.run(() -> bar.field().setText(query));
        settle();
    }

    /** FIND-01, FIND-02, FIND-06: a row in the scene, searched as it is typed, with a count; Enter steps and wraps. */
    @Test
    void theBarIsInTheWindowSearchesAsYouTypeAndStepsWrapping() throws Exception {
        FxTestSupport.run(() -> area.positionCaret(0));
        FxTestSupport.run(bar::open);
        assertTrue(FxTestSupport.call(() -> bar.isOpen() && bar.getScene() == area.getScene()));
        assertTrue(FxTestSupport.call(() -> bar.field().isFocused()));

        type("alpha");
        assertEquals("1 of 3", FxTestSupport.call(bar::countText));
        assertEquals("alpha", FxTestSupport.call(area::getSelectedText));

        FxTestSupport.run(() -> bar.field().fireEvent(key(KeyCode.ENTER, false)));
        assertEquals("2 of 3", FxTestSupport.call(bar::countText));
        assertEquals("Alpha", FxTestSupport.call(area::getSelectedText));
        FxTestSupport.run(() -> bar.field().fireEvent(key(KeyCode.ENTER, false)));
        FxTestSupport.run(() -> bar.field().fireEvent(key(KeyCode.ENTER, false)));
        assertEquals("1 of 3", FxTestSupport.call(bar::countText), "past the last it goes on to the first");
        FxTestSupport.run(() -> bar.field().fireEvent(key(KeyCode.ENTER, true)));
        assertEquals("3 of 3", FxTestSupport.call(bar::countText), "Shift+Enter goes back, wrapping");

        FxTestSupport.run(() -> bar.matchCase().setSelected(true));
        settle();
        assertEquals("1 of 2", FxTestSupport.call(bar::countText));

        type("delta"); // FIND-10: nothing found is the count, no dialog
        assertEquals("No matches", FxTestSupport.call(bar::countText));
        type("");
        assertEquals("", FxTestSupport.call(bar::countText));
    }

    /** FIND-05: the search starts at the caret as it was when the bar opened, so refining does not run away. */
    @Test
    void theSearchStartsWhereTheCaretWas() throws Exception {
        FxTestSupport.run(() -> area.positionCaret(TEXT.indexOf("gamma")));
        FxTestSupport.run(bar::open);
        type("a");
        int first = FxTestSupport.call(() -> area.getSelection().getStart());
        assertEquals(TEXT.indexOf("a", TEXT.indexOf("gamma")), first);
        type("al");
        assertEquals(
                TEXT.indexOf("alpha", TEXT.indexOf("gamma")),
                FxTestSupport.call(() -> area.getSelection().getStart()));
    }

    /** A one-line selection is the first query. */
    @Test
    void aOneLineSelectionSeedsTheQuery() throws Exception {
        FxTestSupport.run(() -> area.selectRange(6, 10));
        FxTestSupport.run(bar::open);
        settle();
        assertEquals("beta", FxTestSupport.call(() -> bar.field().getText()));
        assertEquals("1 of 2", FxTestSupport.call(bar::countText));
    }

    /** FIND-07: Escape drops the search, clears the match and gives the text the keyboard. */
    @Test
    void escapeClosesTheBarAndGivesTheKeyboardBack() throws Exception {
        FxTestSupport.run(bar::open);
        type("beta");
        FxTestSupport.run(() -> bar.field().fireEvent(key(KeyCode.ESCAPE, false)));
        assertFalse(FxTestSupport.call(bar::isOpen));
        assertFalse(FxTestSupport.call(bar::isManaged));
        assertEquals("", FxTestSupport.call(area::getSelectedText));
        assertTrue(FxTestSupport.call(area::isFocused));
        assertFalse(FxTestSupport.call(bar::searching));
    }

    /** FIND-04: the bar's command opens it, and run again steps to the next match. */
    @Test
    void openOrNextOpensThenSteps() throws Exception {
        FxTestSupport.run(() -> area.positionCaret(0));
        FxTestSupport.run(bar::openOrNext);
        type("beta");
        assertEquals("1 of 2", FxTestSupport.call(bar::countText));
        FxTestSupport.run(bar::openOrNext);
        assertEquals("2 of 2", FxTestSupport.call(bar::countText));
        assertTrue(FxTestSupport.call(() -> bar.field().isFocused()));
    }

    /** A change to the text is searched again, without moving the caret. */
    @Test
    void aChangedTextIsSearchedAgainWithoutMovingTheCaret() throws Exception {
        FxTestSupport.run(bar::open);
        type("gamma");
        assertEquals("1 of 1", FxTestSupport.call(bar::countText));
        FxTestSupport.run(() -> {
            area.appendText("gamma\n");
            area.positionCaret(2);
        });
        settle();
        assertEquals("2 matches", FxTestSupport.call(bar::countText));
        assertEquals(2, FxTestSupport.call(area::getCaretPosition));
    }

    /** The window's commands leave Enter and Esc in a find field to the bar, and keep everything else. */
    @Test
    void theWindowsCommandsLeaveTheFieldsOwnKeysAlone() throws Exception {
        var ran = new AtomicInteger();
        FxTestSupport.run(() -> {
            var commands = new Commands();
            commands.addTitled("test.esc", "Esc", ran::incrementAndGet);
            commands.setBindings(new app.arana.keys.Keybindings(
                    app.arana.keys.Keymap.load("cua"), java.util.Map.of("test.esc", "Esc"), false));
            commands.setYield(FindBar::ownsKey);
            commands.install(stage.getScene());
            bar.open();
        });
        FxTestSupport.run(() -> bar.field().fireEvent(key(KeyCode.ESCAPE, false)));
        assertEquals(0, ran.get());
        assertFalse(FxTestSupport.call(bar::isOpen));
        FxTestSupport.run(() -> area.fireEvent(key(KeyCode.ESCAPE, false)));
        assertEquals(1, ran.get(), "outside the bar, Esc is the window's");
    }

    /** FIND-05: over the response body every match is marked, the active one distinctly; closing takes them off. */
    @Test
    void theResponseBodyMarksEveryMatchAndCloseUnmarks() throws Exception {
        CodeArea body = FxTestSupport.call(() -> {
            var code = new CodeArea(TEXT);
            code.setEditable(false);
            code.setStyle(0, 5, List.of("hl-key"));
            return code;
        });
        FindBar codeBar = FxTestSupport.call(() -> {
            var b = new FindBar(FindBar.over(body), "the response body");
            stage.setScene(new Scene(new VBox(b, body), 600, 300));
            return b;
        });
        FxTestSupport.run(() -> body.moveTo(0));
        FxTestSupport.run(codeBar::open);
        FxTestSupport.run(() -> codeBar.field().setText("alpha"));
        waitFor(codeBar);
        assertEquals("1 of 3", FxTestSupport.call(codeBar::countText));
        assertTrue(
                styles(body, 0).containsAll(List.of("hl-key", "find-current")),
                styles(body, 0).toString());
        assertTrue(styles(body, TEXT.indexOf("Alpha")).contains("find-match"));
        assertTrue(styles(body, TEXT.lastIndexOf("alpha")).contains("find-match"));
        assertFalse(styles(body, TEXT.indexOf("beta")).contains("find-match"));

        FxTestSupport.run(() -> codeBar.step(true));
        assertTrue(styles(body, TEXT.indexOf("Alpha")).contains("find-current"));
        assertFalse(styles(body, 0).contains("find-current"));

        FxTestSupport.run(codeBar::close);
        for (int at : List.of(0, TEXT.indexOf("Alpha"), TEXT.lastIndexOf("alpha"))) {
            List<String> left = styles(body, at);
            assertFalse(left.contains("find-match") || left.contains("find-current"), left.toString());
        }
        assertTrue(styles(body, 0).contains("hl-key"), "the body's own colours stay");
    }

    /** A replaced body is searched again when its owner says so. */
    @Test
    void aReplacedBodyIsSearchedAgain() throws Exception {
        CodeArea body = FxTestSupport.call(() -> new CodeArea("one two one"));
        FindBar codeBar = FxTestSupport.call(() -> new FindBar(FindBar.over(body), "the response body"));
        FxTestSupport.run(() -> stage.setScene(new Scene(new VBox(codeBar, body), 600, 300)));
        FxTestSupport.run(codeBar::open);
        FxTestSupport.run(() -> codeBar.field().setText("one"));
        waitFor(codeBar);
        assertEquals("1 of 2", FxTestSupport.call(codeBar::countText));
        FxTestSupport.run(() -> {
            body.replaceText("one one one");
            codeBar.textChanged();
        });
        waitFor(codeBar);
        assertEquals("3 matches", FxTestSupport.call(codeBar::countText));
    }

    private static void waitFor(FindBar b) throws Exception {
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (FxTestSupport.call(b::searching)) {
            if (System.nanoTime() > until) {
                throw new AssertionError("the search never finished");
            }
            Thread.sleep(5);
        }
        FxTestSupport.run(() -> {});
    }

    private static List<String> styles(CodeArea area, int at) throws Exception {
        return FxTestSupport.call(() -> {
            Collection<String> s = area.getStyleAtPosition(at + 1);
            return new ArrayList<>(s);
        });
    }

    /** In the app: Find, Find next and Find previous, in the Edit menu; the Debug Log has its bar, Esc closes it. */
    @Test
    void theAppHasFindCommandsAndTheDebugLogHasABar() throws Exception {
        MainWindow window = FxTestSupport.call(() -> {
            var state = new AppState();
            state.shareHistoryWithEditora = false;
            var w = new MainWindow(new Stage(), state);
            w.show();
            return w;
        });
        Commands commands = FxTestSupport.call(window::commands);
        // FIND-04: the CUA keymap binds Find to Ctrl+F (Cmd+F on macOS).
        assertEquals(
                List.of("find.show"),
                FxTestSupport.call(() ->
                        commands.bindings().commandsFor(List.of(app.arana.keys.KeyStroke.of(shortcut(KeyCode.F))))));
        assertTrue(FxTestSupport.call(() -> commands.byId("find.next").isPresent()
                && commands.byId("find.previous").isPresent()));
        assertFalse(
                FxTestSupport.call(
                        () -> commands.byId("find.show").orElseThrow().isEnabled()),
                "no request and no response: nothing to find");
        // FIND-09: the field's editing chords are the field's own; no window command takes one.
        // Ctrl+Y is redo in a field off macOS; Cmd+Y edits nothing on a Mac, where the keymap gives it to History.
        List<KeyCode> editing = app.arana.Os.isMac()
                ? List.of(KeyCode.A, KeyCode.C, KeyCode.V, KeyCode.X, KeyCode.Z)
                : List.of(KeyCode.A, KeyCode.C, KeyCode.V, KeyCode.X, KeyCode.Z, KeyCode.Y);
        for (KeyCode code : editing) {
            var chord = shortcut(code);
            assertTrue(
                    FxTestSupport.call(() -> commands.bindings()
                            .commandsFor(List.of(app.arana.keys.KeyStroke.of(chord)))
                            .isEmpty()),
                    "Shortcut+" + code);
        }

        FxTestSupport.run(() -> commands.run("help.debugLog"));
        Stage log = FxTestSupport.call(() -> Window.getWindows().stream()
                .filter(w -> w instanceof Stage s && "Debug Log".equals(s.getTitle()))
                .map(w -> (Stage) w)
                .findFirst()
                .orElse(null));
        assertNotNull(log);
        FxTestSupport.run(() -> commands.run("debugLog.find"));
        FindBar logBar = FxTestSupport.call(() -> FindBar.inside(log.getScene().getFocusOwner()));
        assertNotNull(logBar, "the find field has the focus");
        assertSame(log.getScene(), FxTestSupport.call(logBar::getScene), "a row in the window, not a popup");
        FxTestSupport.run(() -> logBar.field().fireEvent(key(KeyCode.ESCAPE, false)));
        assertFalse(FxTestSupport.call(logBar::isOpen));
        assertTrue(FxTestSupport.call(log::isShowing), "Esc in the bar closes the bar, not the window");
        FxTestSupport.run(() -> log.getScene().getRoot().fireEvent(shortcut(KeyCode.F)));
        assertTrue(FxTestSupport.call(logBar::isOpen), "Ctrl+F in the window opens it");
        FxTestSupport.run(log::close);
    }

    /** FIND-01, FIND-04: with a request open, Find picks the bar over the text in hand, and F3 steps it. */
    @Test
    void findOpensTheBarOverTheTextInHand(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        java.nio.file.Files.writeString(dir.resolve("a.http"), """
                ### One
                # @name one
                POST https://example.test/items
                Content-Type: application/json

                {"name": "alpha", "tags": ["alpha", "beta"]}
                """);
        MainWindow window = FxTestSupport.call(() -> {
            var state = new AppState();
            state.shareHistoryWithEditora = false;
            var w = new MainWindow(new Stage(), state);
            w.show();
            w.openFolder(dir);
            return w;
        });
        Commands commands = FxTestSupport.call(window::commands);
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!FxTestSupport.call(
                () -> commands.byId("request.send").orElseThrow().isEnabled())) {
            if (System.nanoTime() > until) {
                throw new AssertionError("the request never opened");
            }
            Thread.sleep(20);
        }
        RequestPane request = FxTestSupport.call(window::requestPane);

        FxTestSupport.run(() -> commands.run("request.tab.body"));
        FxTestSupport.run(() -> commands.run("find.show"));
        FindBar bodyBar = FxTestSupport.call(
                () -> request.findBar(window.requestPane().getScene().getFocusOwner()));
        assertNotNull(bodyBar);
        assertTrue(FxTestSupport.call(bodyBar::isOpen), "Find opened the Body tab's bar");
        assertTrue(FxTestSupport.call(() -> bodyBar.field().isFocused()));
        FxTestSupport.run(() -> bodyBar.field().setText("alpha"));
        waitFor(bodyBar);
        assertEquals("1 of 2", FxTestSupport.call(bodyBar::countText));
        FxTestSupport.run(() -> commands.run("find.next"));
        assertEquals("2 of 2", FxTestSupport.call(bodyBar::countText), "F3 steps the open bar");
        FxTestSupport.run(() -> commands.run("find.previous"));
        assertEquals("1 of 2", FxTestSupport.call(bodyBar::countText));
        FxTestSupport.run(() -> commands.run("find.show"));
        assertEquals("2 of 2", FxTestSupport.call(bodyBar::countText), "Find again steps to the next match");
        FxTestSupport.run(() -> bodyBar.field().fireEvent(key(KeyCode.ESCAPE, false)));
        assertFalse(FxTestSupport.call(bodyBar::isOpen));

        FxTestSupport.run(() -> commands.run("request.tab.source"));
        FxTestSupport.run(() -> commands.run("find.show"));
        assertTrue(FxTestSupport.call(() -> request.sourceFind().isOpen()), "on the Source tab, Find is the source's");
        FxTestSupport.run(() -> request.sourceFind().close());

        FxTestSupport.run(() -> commands.run("request.tab.headers"));
        FxTestSupport.run(() -> window.requestPane().requestFocus());
        assertFalse(
                FxTestSupport.call(
                        () -> commands.byId("find.show").orElseThrow().isEnabled()),
                "Headers has no text to search, and no response is shown");
    }
}
