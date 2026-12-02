package app.arana.ui;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import javafx.scene.control.Button;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.input.Clipboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import app.arana.report.Redactor;
import app.arana.run.AppState;
import app.arana.update.ReleaseInfo;
import app.arana.update.UpdateService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Message Log, the echo area, the Debug Log, Report a Problem and the update notice, in the real window. */
@Tag("fx")
class DiagnosticsFxTest {

    private static Stage stage;
    private static MainWindow window;

    @BeforeAll
    static void open() throws Exception {
        FxTestSupport.boot();
        FxTestSupport.run(() -> {
            var state = new AppState();
            state.shareHistoryWithEditora = false;
            stage = new Stage();
            window = new MainWindow(stage, state);
            window.show();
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

    private static KeyEvent press(KeyCode code) {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false);
    }

    /** WIN-16: errors in red, warnings in amber, and a click on the echo area opens the Message Log. */
    @Test
    void theEchoAreaStylesBySeverityAndAClickOpensTheMessageLog() throws Exception {
        FxTestSupport.run(() -> window.echo("Could not save a.http", MessageLog.Severity.ERROR));
        assertTrue(FxTestSupport.call(() -> window.echoArea().getStyleClass().contains("error")));
        FxTestSupport.run(() -> window.echo("Not watching b", MessageLog.Severity.WARNING));
        assertTrue(FxTestSupport.call(() -> window.echoArea().getStyleClass().contains("warning")));
        assertFalse(FxTestSupport.call(() -> window.echoArea().getStyleClass().contains("error")));

        FxTestSupport.run(() -> window.echoArea()
                .fireEvent(new MouseEvent(
                        MouseEvent.MOUSE_CLICKED,
                        1,
                        1,
                        1,
                        1,
                        MouseButton.PRIMARY,
                        1,
                        false,
                        false,
                        false,
                        false,
                        true,
                        false,
                        false,
                        true,
                        false,
                        false,
                        null)));
        assertTrue(FxTestSupport.call(() -> window.messageLogView().isShowing()));
        assertTrue(FxTestSupport.call(
                () -> window.messageLogView().list().getItems().size() >= 2));

        // FIND-03: the filter over the log narrows it as it is typed.
        FxTestSupport.run(() -> window.messageLogView().filter().setText("watching"));
        assertEquals(
                List.of("Not watching b"),
                FxTestSupport.call(() -> window.messageLogView().list().getItems().stream()
                        .map(MessageLog.Entry::text)
                        .toList()));

        // Esc closes it (DIAG-01).
        FxTestSupport.run(() -> window.messageLogView().filter().fireEvent(press(KeyCode.ESCAPE)));
        assertFalse(FxTestSupport.call(() -> window.messageLogView().isShowing()));
    }

    /** DIAG-01: Clear empties the log. */
    @Test
    void clearEmptiesTheLog() throws Exception {
        FxTestSupport.run(() -> window.echo("something", MessageLog.Severity.INFO));
        FxTestSupport.run(() -> window.commands().run("messageLog.clear"));
        FxTestSupport.run(() -> window.messageLogView().show());
        assertTrue(FxTestSupport.call(
                () -> window.messageLogView().list().getItems().isEmpty()));
        FxTestSupport.run(() -> window.messageLogView().filter().fireEvent(press(KeyCode.ESCAPE)));
    }

    /** DOCS-07: the Help menu's rows in the guidelines' order; DIAG-06, DIAG-10, DOCS-06 list their commands there. */
    @Test
    void theHelpMenuFollowsTheGuidelinesOrder() throws Exception {
        List<Object> rows = FxTestSupport.call(() -> {
            var bar = (MenuBar) stage.getScene().getRoot().lookup(".app-menu-bar");
            Menu help = bar.getMenus().getLast();
            return help.getItems().stream()
                    .map(MenuItem::getUserData)
                    .filter(id -> id != null)
                    .toList();
        });
        List<Object> expected = List.of(
                "palette.show",
                "help.documentation",
                "help.shortcuts",
                "help.checkForUpdates",
                "view.messageLog",
                "help.debugLog",
                "help.reportProblem",
                "help.pauta",
                "help.about");
        assertEquals(expected, rows);
    }

    /** DOCS-08: Help › Keyboard shortcuts opens the keybinding editor, Settings at its Keyboard page, searchable. */
    @Test
    void keyboardShortcutsOpensSettingsAtTheKeyboardPage() throws Exception {
        FxTestSupport.run(() -> window.commands().run("help.shortcuts"));
        SettingsWindow settings = FxTestSupport.call(() -> window.settingsWindow());
        assertNotNull(settings);
        assertEquals(
                SettingsWindow.Page.KEYBOARD,
                FxTestSupport.call(() -> settings.sidebar().getSelectionModel().getSelectedItem()));
        // Again with Settings open on another page: it comes forward at Keyboard.
        FxTestSupport.run(() -> settings.sidebar().getSelectionModel().select(SettingsWindow.Page.APPEARANCE));
        FxTestSupport.run(() -> window.commands().run("help.shortcuts"));
        assertEquals(
                SettingsWindow.Page.KEYBOARD,
                FxTestSupport.call(() -> settings.sidebar().getSelectionModel().getSelectedItem()));
        FxTestSupport.run(() -> settings.stage().close());
    }

    /** DIAG-03: a modeless window with Refresh, Copy, Clear, Export and Report a Problem. */
    @Test
    void theDebugLogIsAModelessWindowWithItsFiveActions() throws Exception {
        FxTestSupport.run(() -> window.commands().run("help.debugLog"));
        Stage log = FxTestSupport.call(() -> Window.getWindows().stream()
                .filter(w -> w instanceof Stage s && "Debug Log".equals(s.getTitle()))
                .map(w -> (Stage) w)
                .findFirst()
                .orElse(null));
        assertNotNull(log);
        assertEquals(Modality.NONE, log.getModality());
        List<String> buttons = FxTestSupport.call(() -> log.getScene().getRoot().lookupAll(".button").stream()
                .filter(n -> n instanceof Button)
                .map(n -> ((Button) n).getText())
                .toList());
        assertTrue(
                buttons.containsAll(List.of("Refresh", "Copy", "Clear", "Export…", "Report a Problem…")),
                buttons.toString());
        FxTestSupport.run(log::close);
    }

    /** DIAG-11, DIAG-12: the report is redacted and editable; submit copies it as edited and opens the form. */
    @Test
    void theEditedReportIsCopiedAndFilledIntoTheIssue() throws Exception {
        List<String> opened = new ArrayList<>();
        ReportProblemWindow report = FxTestSupport.call(() -> new ReportProblemWindow(
                new AppState(),
                "Arana dev\nConfig: /home/jdoe/.arana",
                stage,
                opened::add,
                (text, severity) -> {},
                new Redactor("/home/jdoe", "jdoe", "")));
        assertTrue(FxTestSupport.call(() -> report.report().isEditable()));
        FxTestSupport.run(() -> report.report().setText("It froze when I sent a big request"));
        FxTestSupport.run(report::submit);
        assertEquals(1, opened.size());
        assertTrue(opened.getFirst().contains("template=bug_report.yml"), opened.getFirst());
        assertTrue(opened.getFirst().contains("It%20froze"), opened.getFirst());
        assertFalse(opened.getFirst().contains("jdoe"), "the environment is redacted too");
        String copied = FxTestSupport.call(() -> Clipboard.getSystemClipboard().getString());
        assertTrue(copied.contains("It froze when I sent a big request"), copied);
    }

    /** DIAG-09, ABOUT-02: a newer release shows in the status bar, naming its version. */
    @Test
    void aNewerReleaseIsSaidInTheStatusBar() throws Exception {
        FxTestSupport.run(() -> window.updates()
                .finish(
                        new UpdateService.Outcome(
                                new ReleaseInfo("99.0.0", "https://github.com/adriandeleon/arana/releases/tag/v99.0.0"),
                                null),
                        false));
        assertTrue(FxTestSupport.call(() -> window.updateLink().isVisible()));
        assertEquals(
                "Arana 99.0.0 is available",
                FxTestSupport.call(() -> window.updateLink().getText()));
        assertEquals(
                "Arana 99.0.0 is available.",
                FxTestSupport.call(() -> window.updates().summary()));
        FxTestSupport.run(() -> window.updates().finish(new UpdateService.Outcome(null, null), false));
        assertFalse(FxTestSupport.call(() -> window.updateLink().isVisible()));
        assertEquals("Up to date.", FxTestSupport.call(() -> window.updates().summary()));
    }

    /** DIAG-05: the automatic check runs once a session, and not when it is off or not due. */
    @Test
    void theAutomaticCheckRunsOnceASessionAndNotWhenOffOrNotDue() throws Exception {
        String saved = System.getProperty(UpdateCoordinator.PROPERTY);
        System.clearProperty(UpdateCoordinator.PROPERTY);
        try {
            long now = 1_000_000_000_000L;
            var state = new AppState();
            UpdateCoordinator due = FxTestSupport.call(() -> new UpdateCoordinator(
                    state, v -> new UpdateService.Outcome(null, null), (t, s) -> {}, Duration.ofHours(1), () -> now));
            assertTrue(FxTestSupport.call(due::scheduleStartupCheck));
            assertTrue(FxTestSupport.call(due::startupCheckPending), "it waits before it checks");
            assertFalse(FxTestSupport.call(due::scheduleStartupCheck), "once a session");
            FxTestSupport.run(due::cancel);
            assertFalse(FxTestSupport.call(due::startupCheckPending));

            var off = new AppState();
            off.checkForUpdates = false;
            assertFalse(FxTestSupport.call(() -> new UpdateCoordinator(
                            off, v -> new UpdateService.Outcome(null, null), (t, s) -> {}, Duration.ZERO, () -> now)
                    .scheduleStartupCheck()));

            var recent = new AppState();
            recent.lastUpdateCheck = now - 60_000;
            assertFalse(FxTestSupport.call(() -> new UpdateCoordinator(
                            recent, v -> new UpdateService.Outcome(null, null), (t, s) -> {}, Duration.ZERO, () -> now)
                    .scheduleStartupCheck()));
        } finally {
            if (saved != null) {
                System.setProperty(UpdateCoordinator.PROPERTY, saved);
            }
        }
    }
}
