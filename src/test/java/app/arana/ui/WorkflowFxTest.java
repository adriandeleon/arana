package app.arana.ui;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;
import javafx.stage.Window;

import app.arana.run.AppState;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The app end to end, as a user drives it through its commands: a folder of .http files against a server on loopback
 * (no test leaves the machine), sending, Run All, cancelling, editing requests, environments, files, settings, help,
 * the dialogs each opens, and quitting. Each step builds on the one before.
 */
@Tag("fx")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class WorkflowFxTest {

    private static EchoServer server;
    private static Path dir;
    private static MainWindow window;
    private static Stage stage;
    private static AppState state;
    private static Commands commands;
    private static final List<String> opened = new ArrayList<>();
    private static final Map<String, File> chosen = new java.util.concurrent.ConcurrentHashMap<>();

    @BeforeAll
    static void open() throws Exception {
        FxTestSupport.boot();
        Debounce.immediate = true;
        server = new EchoServer();
        dir = Files.createTempDirectory("arana-workflow");
        String base = server.base();
        Files.writeString(dir.resolve("a.http"), """
                ### List
                GET %1$s/items
                Accept: application/json

                ### Create
                POST %1$s/items
                Content-Type: application/json
                X-Trace: 1

                {"name": "x", "tags": ["a", "b"]}

                ### Missing
                GET %1$s/status/404
                """.formatted(base));
        Files.writeString(dir.resolve("b.http"), """
                ### Slow
                GET %1$s/slow

                ### With env
                GET {{host}}/env
                """.formatted(base));
        Files.writeString(dir.resolve("http-client.env.json"), "{\"dev\": {\"host\": \"" + base + "\"}}");
        Choosers.answer = title -> chosen.get(title);
        window = FxTestSupport.call(() -> {
            state = new AppState();
            state.shareHistoryWithEditora = false;
            stage = new Stage();
            var w = new MainWindow(stage, state);
            w.setUrlOpener(opened::add);
            w.setOnExit(() -> stage.close()); // the toolkit stays up for the other tests
            w.show();
            w.openFolder(dir);
            return w;
        });
        commands = FxTestSupport.call(window::commands);
        FxTestSupport.waitFor(() -> commands.byId("request.send").orElseThrow().isEnabled(), "a request");
    }

    @AfterAll
    static void close() throws Exception {
        Debounce.immediate = false;
        Choosers.answer = null;
        server.close();
        FxTestSupport.run(() -> {
            for (Window w : List.copyOf(Window.getWindows())) {
                if (w instanceof Stage s) {
                    s.close();
                }
            }
        });
    }

    private static void run(String id) throws Exception {
        FxTestSupport.run(() -> commands.run(id));
    }

    /** Runs a command that opens a modal dialog: the test answers the dialog. */
    private static void later(String id) {
        FxTestSupport.later(() -> commands.run(id));
    }

    private static void open(String file, int index) throws Exception {
        FxTestSupport.run(() -> window.openRequest(dir.resolve(file), index));
        FxTestSupport.waitFor(() -> window.requestPane().index() == index, "request " + index + " of " + file);
    }

    @Test
    @Order(1)
    void sendShowsTheResponseInEveryTab() throws Exception {
        open("a.http", 0);
        run("request.send");
        FxTestSupport.waitFor(
                () -> window.responsePane().shown() != null
                        && window.responsePane().shown().result().status() == 200,
                "the response");
        for (String tab : List.of("body", "headers", "tests", "request", "notes")) {
            run("response.tab." + tab);
        }
        run("response.tab.body");
        // Find in the body, step both ways.
        run("find.show");
        FxTestSupport.run(() -> window.responsePane().bodyFind().field().setText("i"));
        run("find.next");
        run("find.previous");
        FxTestSupport.run(() -> window.responsePane().bodyFind().close());

        // Copy as cURL, built in the background.
        FxTestSupport.run(() -> Clipboard.getSystemClipboard().clear());
        run("response.copyCurl");
        FxTestSupport.waitFor(
                () -> String.valueOf(Clipboard.getSystemClipboard().getString()).startsWith("curl"), "the curl");

        // Save the body where the test says.
        File saved = dir.resolve("saved.json").toFile();
        chosen.put("Save response body", saved);
        run("response.saveBody");
        FxTestSupport.waitFor(() -> saved.isFile() && saved.length() > 0, "the saved body");
        assertTrue(Files.readString(saved.toPath()).contains("\"method\""));

        // The history lists it, and showing it again restores it.
        run("history.show");
        FxTestSupport.run(() -> window.paletteRunFirst());
    }

    @Test
    @Order(2)
    void runAllListsEveryResultAndGoesBack() throws Exception {
        open("a.http", 0);
        run("request.runAll");
        FxTestSupport.waitFor(() -> window.responsePane().isShowingRunAll(), "Run All's results");
        FxTestSupport.run(() -> window.responsePane().openRunAllRow(2));
        FxTestSupport.waitFor(() -> !window.responsePane().isShowingRunAll(), "one result");
        run("response.backToRunAll");
        assertTrue(FxTestSupport.call(() -> window.responsePane().isShowingRunAll()));
    }

    @Test
    @Order(3)
    void aSlowRequestCanBeCancelled() throws Exception {
        open("b.http", 0);
        run("request.send");
        FxTestSupport.waitFor(
                () -> commands.byId("request.cancel").orElseThrow().isEnabled(), "the send");
        run("request.cancel");
        FxTestSupport.waitFor(
                () -> !commands.byId("request.cancel").orElseThrow().isEnabled(), "the cancel");
    }

    @Test
    @Order(4)
    void anEnvironmentIsChosenAndItsVariablesAreSent() throws Exception {
        open("b.http", 1);
        run("env.choose");
        FxTestSupport.run(() -> window.paletteRunTitled("dev"));
        FxTestSupport.waitFor(() -> "dev".equals(window.chosenEnvironment()), "dev");
        run("request.send");
        FxTestSupport.waitFor(
                () -> window.responsePane().shown() != null
                        && window.responsePane().shown().url().endsWith("/env"),
                "the request with the env's host");
        // The env editor opens on the folder's files and saves what is typed.
        later("env.edit");
        FxTestSupport.accept(pane -> pane.lookupAll(".text-area").stream()
                .map(n -> (TextInputControl) n)
                .filter(a -> a.getText().contains("dev"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("the public env file's text"))
                .setText("{\"dev\": {\"host\": \"" + server.base() + "\"}, \"prod\": {}}"));
        FxTestSupport.waitFor(
                () -> Files.readString(dir.resolve("http-client.env.json")).contains("prod"), "the saved env");
        FxTestSupport.run(() -> window.fillEnvironmentMenu());
    }

    @Test
    @Order(5)
    void requestsAreAddedRenamedMovedEditedAndDeleted() throws Exception {
        open("a.http", 0);
        int before = FxTestSupport.call(
                () -> window.requestPane().shownDocument().requests().size());
        run("request.new");
        FxTestSupport.waitFor(
                () -> window.requestPane().shownDocument().requests().size() == before + 1, "the new request");
        run("request.duplicate");
        run("request.moveUp");
        run("request.moveDown");
        run("request.prev");
        run("request.next");
        run("request.cycleMethod");
        run("method.POST");
        for (String type : List.of("json", "form", "multipart", "xml", "text")) {
            run("request.contentType." + type);
        }
        for (String tab : List.of("params", "headers", "body", "auth", "options", "scripts", "source")) {
            run("request.tab." + tab);
        }
        run("request.focusUrl");
        // Rename through the header's field.
        run("request.rename");
        FxTestSupport.run(() -> {
            var field = (TextField) window.requestPane().lookup(".title-editor");
            assertNotNull(field, "the rename field");
            field.setText("Renamed");
            field.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
        });
        FxTestSupport.waitFor(
                () -> window.requestPane().shownDocument().text().contains("### Renamed"), "the new title in the file");
        // A JSON body is formatted.
        open("a.http", 1);
        run("request.formatJson");
        // A header row: switched off, then removed, then the removal undone.
        run("request.tab.headers");
        FxTestSupport.run(() -> window.requestPane().focusFirstHeader());
        run("request.toggleRow");
        run("request.toggleRow");
        run("request.removeRow");
        run("edit.undo");
        // Auth kinds, written as the Authorization header.
        run("request.tab.auth");
        FxTestSupport.run(() -> window.requestPane().setAuthForTest("Bearer", "tok"));
        FxTestSupport.run(() -> window.requestPane().setAuthForTest("Basic", "user:pw"));
        FxTestSupport.run(() -> window.requestPane().setAuthForTest("Other", "Custom x"));
        FxTestSupport.run(() -> window.requestPane().setAuthForTest("None", ""));
        // Options are written as directives.
        run("request.tab.options");
        FxTestSupport.run(() -> window.requestPane().setOptionsForTest("30 s", "5 s", "created"));
        FxTestSupport.waitFor(
                () -> window.requestPane().shownDocument().text().contains("# @timeout 30 s"), "the timeout directive");
        // Delete the copy, asked first.
        int count = FxTestSupport.call(
                () -> window.requestPane().shownDocument().requests().size());
        open("a.http", count - 1);
        later("request.delete");
        FxTestSupport.answer("Delete");
        FxTestSupport.waitFor(
                () -> window.requestPane().shownDocument().requests().size() == count - 1, "the deleted request");
        run("edit.undo");
    }

    @Test
    @Order(6)
    void filesAreCreatedSavedReloadedAndImported() throws Exception {
        later("file.new");
        FxTestSupport.accept(pane -> ((TextInputControl) pane.lookup(".text-field")).setText("made"));
        FxTestSupport.waitFor(() -> Files.exists(dir.resolve("made.http")), "the new file");
        run("file.save");
        // A request from a curl command on the clipboard.
        FxTestSupport.run(() -> {
            var content = new ClipboardContent();
            content.putString("curl -X POST " + server.base() + "/curl -H 'X-A: 1' -d '{\"a\":1}'");
            Clipboard.getSystemClipboard().setContent(content);
        });
        run("request.importCurl");
        FxTestSupport.waitFor(
                () -> window.requestPane().shownDocument().text().contains("Imported from cURL"),
                "the imported request");
        run("file.save");
        // Reload: with unsaved edits it asks first.
        FxTestSupport.run(() -> window.requestPane().shownDocument().replaceLines(0, 0, List.of("# edited")));
        later("file.reload");
        FxTestSupport.accept();
        FxTestSupport.waitFor(() -> !window.requestPane().shownDocument().isDirty(), "the reloaded file");
        // A file changed on disk by another program is read again.
        Path a = dir.resolve("a.http");
        Files.writeString(a, Files.readString(a) + "\n### From outside\nGET " + server.base() + "/outside\n");
        FxTestSupport.run(() -> window.onDiskChangesForTest(List.of(a)));
        FxTestSupport.waitFor(
                () -> window.workspaceDocument(a).text().contains("From outside"), "the change from outside");
        // Open a folder: the same one again, through the chooser.
        chosen.put("Open a folder of .http files", dir.toFile());
        run("folder.open");
        FxTestSupport.waitFor(() -> commands.byId("request.send").orElseThrow().isEnabled(), "the folder");
    }

    @Test
    @Order(7)
    void settingsCommandsPromptAndApply() throws Exception {
        later("settings.codeFontSize");
        FxTestSupport.accept(pane -> ((TextInputControl) pane.lookup(".text-field")).setText("15"));
        FxTestSupport.waitFor(() -> state.codeFontSize == 15, "the font size");
        later("settings.codeFontSize");
        FxTestSupport.accept(pane -> ((TextInputControl) pane.lookup(".text-field")).setText("99"));
        later("settings.scriptTimeout");
        FxTestSupport.accept(pane -> ((TextInputControl) pane.lookup(".text-field")).setText("20"));
        FxTestSupport.waitFor(() -> state.scriptTimeoutSeconds == 20, "the timeout");
        later("settings.scriptTimeout");
        FxTestSupport.accept(pane -> ((TextInputControl) pane.lookup(".text-field")).setText("abc"));
        run("history.share");
        run("history.share");
        run("settings.theme");
        FxTestSupport.run(() -> window.paletteRunTitled("Light"));
        run("settings.uiZoom");
        FxTestSupport.run(() -> window.paletteRunTitled("100%"));
        run("settings.keymap");
        FxTestSupport.run(() -> window.paletteRunTitled("CUA"));

        // Export and import, through the choosers.
        File zip = dir.resolve("settings.zip").toFile();
        chosen.put("Export settings", zip);
        run("config.export");
        FxTestSupport.waitFor(zip::isFile, "the export");
        chosen.put("Import settings", zip);
        run("config.import");
        FxTestSupport.accept();

        // Node.js: picked through the chooser, and looked for on the PATH.
        File node = dir.resolve("node").toFile();
        Files.writeString(node.toPath(), "");
        chosen.put("Node.js executable", node);
        run("node.choose");
        assertEquals(node.getAbsolutePath(), FxTestSupport.call(() -> state.nodePath));
        run("node.detect");

        // A shortcut changed and given back.
        FxTestSupport.later(() -> window.rebind("app.quit"));
        FxTestSupport.answer(
                "Set",
                pane -> pane.lookup(".chord-capture")
                        .fireEvent(
                                new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.F12, false, false, false, false)));
        FxTestSupport.waitFor(() -> state.keybindings.containsKey("app.quit"), "the new shortcut");
        run("keyboard.reset");
        FxTestSupport.run(() -> window.paletteRunFirst());
        FxTestSupport.waitFor(() -> !state.keybindings.containsKey("app.quit"), "the keymap's shortcut back");

        // A trusted folder is let go, asked first.
        FxTestSupport.run(() -> state.trustedFolders.add(dir.toString()));
        run("trust.remove");
        FxTestSupport.later(() -> window.paletteRunFirst());
        FxTestSupport.accept();
        FxTestSupport.waitFor(() -> state.trustedFolders.isEmpty(), "the folder no longer trusted");

        // The history of the open file is cleared, asked first.
        later("history.clear");
        FxTestSupport.accept();
    }

    @Test
    @Order(8)
    void helpOpensItsPagesAndWindows() throws Exception {
        for (String id : List.of(
                "help.documentation",
                "help.homepage",
                "help.releases",
                "help.license",
                "help.pautaRules",
                "help.pautaDocs")) {
            run(id);
        }
        assertTrue(opened.size() >= 6, opened.toString());
        run("help.copyDetails");
        run("help.copyPauta");
        later("help.about");
        FxTestSupport.waitFor(() -> FxTestSupport.dialogPane() != null, "About");
        FxTestSupport.run(
                () -> FxTestSupport.dialogPane().getScene().getWindow().hide());
        run("help.debugLog");
        run("debugLog.refresh");
        run("debugLog.copy");
        File log = dir.resolve("debug.txt").toFile();
        chosen.put("Export the Debug Log", log);
        run("debugLog.export");
        FxTestSupport.waitFor(log::isFile, "the exported log");
        run("debugLog.clear");
        run("tool.sidebar");
        run("tool.sidebar");
        run("view.focusSidebar");
        run("view.statusBar");
        run("view.statusBar");
        run("view.wrapResponse");
        run("view.lineNumbers");
        run("settings.checkForUpdates");
        run("settings.checkForUpdates");
    }

    @Test
    @Order(9)
    void aRequestThatReadsASecretAsksFirst() throws Exception {
        Path c = dir.resolve("c.http");
        Files.writeString(c, "### Secret\nGET " + server.base() + "/secret?u={{$env.HOME}}\n");
        FxTestSupport.run(() -> window.onDiskChangesForTest(List.of(c)));
        FxTestSupport.waitFor(() -> window.workspaceHas(c), "c.http");
        open("c.http", 0);
        later("request.send");
        FxTestSupport.answer("Allow once");
        FxTestSupport.waitFor(
                () -> window.responsePane().shown() != null
                        && window.responsePane().shown().url().contains("/secret"),
                "the request with its secret");
        later("request.send");
        FxTestSupport.answer("Trust folder");
        FxTestSupport.waitFor(() -> state.isTrusted(dir), "the folder trusted");
        FxTestSupport.run(() -> state.trustedFolders.clear());
        // Refused: the question answered "Don't send".
        var answer = new java.util.concurrent.atomic.AtomicReference<app.arana.run.Runner.Answer>();
        FxTestSupport.later(() -> answer.set(Dialogs.secrets(stage, dir, List.of("$env.HOME"), List.of("127.0.0.1"))));
        FxTestSupport.answer("Don't send");
        assertEquals(app.arana.run.Runner.Answer.REFUSE, answer.get());
        FxTestSupport.later(() -> answer.set(Dialogs.scripts(stage, dir)));
        FxTestSupport.answer("Allow once");
        assertEquals(app.arana.run.Runner.Answer.ALLOW_ONCE, answer.get());
    }

    @Test
    @Order(10)
    void theEditorsRowsTreeAndPaletteAnswerTheKeyboard() throws Exception {
        open("a.http", 1);
        // Header rows: typed in, switched off with the box, removed with their button.
        run("request.tab.headers");
        FxTestSupport.run(() -> {
            var fields = window.requestPane().lookupAll(".text-field").stream()
                    .filter(n -> n instanceof TextField f && "Header value".equals(f.getAccessibleText()))
                    .map(n -> (TextField) n)
                    .toList();
            fields.getFirst().setText("text/plain");
            var names = window.requestPane().lookupAll(".text-field").stream()
                    .filter(n -> n instanceof TextField f && "Header name".equals(f.getAccessibleText()))
                    .map(n -> (TextField) n)
                    .toList();
            names.getLast().setText("X-Added");
            window.requestPane().lookupAll(".check-box").stream()
                    .map(n -> (javafx.scene.control.CheckBox) n)
                    .filter(javafx.scene.Node::isVisible)
                    .findFirst()
                    .ifPresent(box -> box.setSelected(!box.isSelected()));
        });
        // Params: typed in, so the URL's query follows.
        run("request.tab.params");
        FxTestSupport.run(() -> window.requestPane().lookupAll(".text-field").stream()
                .filter(n -> n instanceof TextField f && "Parameter name".equals(f.getAccessibleText()))
                .map(n -> (TextField) n)
                .findFirst()
                .ifPresent(f -> f.setText("page")));
        // Scripts and the source.
        run("request.tab.scripts");
        FxTestSupport.run(() -> window.requestPane().lookupAll(".text-area").stream()
                .map(n -> (TextInputControl) n)
                .forEach(a -> a.setText("# @assert status == 200")));
        run("request.tab.source");
        FxTestSupport.run(() -> window.requestPane().lookupAll(".text-area").stream()
                .map(n -> (TextInputControl) n)
                .filter(a -> a.getText().contains("Create"))
                .findFirst()
                .ifPresent(a -> a.setText(a.getText() + "\n")));
        // A file as the body, through the chooser.
        Path payload = dir.resolve("payload.json");
        Files.writeString(payload, "{\"a\": 1}");
        chosen.put("Send a file as the body", payload.toFile());
        run("request.bodyFromFile");
        // The sidebar: Enter opens, Space sends, F2 renames, Delete asks first.
        FxTestSupport.run(() -> {
            var tree = (javafx.scene.control.TreeView<?>)
                    stage.getScene().getRoot().lookup(".request-tree");
            tree.requestFocus();
            tree.getSelectionModel().select(2);
            for (KeyCode code : List.of(KeyCode.ENTER, KeyCode.F2)) {
                tree.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
            }
            window.requestPane().cancelRenameForTest();
        });
        FxTestSupport.later(() -> {
            var tree = (javafx.scene.control.TreeView<?>)
                    stage.getScene().getRoot().lookup(".request-tree");
            tree.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DELETE, false, false, false, false));
        });
        FxTestSupport.cancel();
        FxTestSupport.run(() -> ((javafx.scene.control.TreeView<?>)
                        stage.getScene().getRoot().lookup(".request-tree"))
                .fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.SPACE, false, false, false, false)));
        FxTestSupport.waitFor(
                () -> !commands.byId("request.cancel").orElseThrow().isEnabled(), "the send from the tree");
        // The palette, moved through by keys.
        run("palette.show");
        FxTestSupport.run(() -> {
            var search = (TextField) stage.getScene().getRoot().lookup(".palette-search");
            for (KeyCode code : List.of(KeyCode.DOWN, KeyCode.DOWN, KeyCode.UP, KeyCode.PAGE_DOWN, KeyCode.PAGE_UP)) {
                search.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
            }
            search.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.N, false, true, false, false));
            search.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.P, false, true, false, false));
            search.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
        });
        // Every menu reads its rows' state again as it opens.
        FxTestSupport.run(() -> {
            var bar = (javafx.scene.control.MenuBar) stage.getScene().getRoot().lookup(".app-menu-bar");
            for (var menu : bar.getMenus()) {
                if (menu.getOnShowing() != null) {
                    menu.getOnShowing().handle(new javafx.event.Event(javafx.scene.control.Menu.ON_SHOWING));
                }
            }
        });
        // The Message Log: filtered, its rows copied.
        run("view.messageLog");
        FxTestSupport.run(() -> {
            var view = window.messageLogView();
            view.filter()
                    .fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DOWN, false, false, false, false));
            view.list()
                    .fireEvent(new KeyEvent(
                            KeyEvent.KEY_PRESSED,
                            "",
                            "",
                            KeyCode.C,
                            false,
                            !app.arana.Os.isMac(),
                            false,
                            app.arana.Os.isMac()));
        });
        run("messageLog.copy");
        FxTestSupport.run(() -> window.messageLogView()
                .filter()
                .fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false)));
        // The find bar's own buttons.
        run("request.tab.source");
        run("find.show");
        FxTestSupport.run(() -> window.requestPane()
                .sourceFind()
                .lookupAll(".button")
                .forEach(b -> ((javafx.scene.control.Button) b).fire()));
        // An update check, asked for: the test's endpoint is a closed port, so it says it couldn't.
        run("help.checkForUpdates");
        FxTestSupport.waitFor(() -> window.updates().state() != UpdateCoordinator.State.CHECKING, "the check");
        // An error is said in a dialog with one button.
        FxTestSupport.later(() -> Dialogs.error(stage, "Open folder", "Could not read it"));
        FxTestSupport.accept();
        chosen.put("Open a folder of .http files", dir.toFile());
        run("folder.open");
        FxTestSupport.waitFor(() -> commands.byId("request.send").orElseThrow().isEnabled(), "the folder again");
    }

    @Test
    @Order(11)
    void theButtonsAndLinksRunTheirCommands() throws Exception {
        open("a.http", 1);
        run("request.send");
        FxTestSupport.waitFor(() -> window.responsePane().shown() != null, "a response");
        chosen.put("Save response body", dir.resolve("clicked.json").toFile());
        chosen.put("Send a file as the body", dir.resolve("payload.json").toFile());
        run("request.tab.body");
        // Every button of the request and response panes, and the top bar's, as a click.
        for (var root : FxTestSupport.call(() -> List.of(
                window.requestPane(),
                window.responsePane(),
                stage.getScene().getRoot().lookup(".top-bar")))) {
            for (var b : FxTestSupport.call(() -> root.lookupAll(".button").stream()
                    .filter(n -> n instanceof javafx.scene.control.Button btn && btn.isVisible() && !btn.isDisabled())
                    .map(n -> (javafx.scene.control.Button) n)
                    .toList())) {
                FxTestSupport.run(b::fire);
                FxTestSupport.run(() -> {
                    if (window.paletteOpenForTest()) {
                        window.paletteHideForTest();
                    }
                });
                if (window.settingsWindow() != null) {
                    FxTestSupport.run(() -> window.settingsWindow().stage().close());
                }
                FxTestSupport.waitFor(
                        () -> !commands.byId("request.cancel").orElseThrow().isEnabled(), "any send");
            }
        }
        // About's links, and the Debug Log's buttons, as clicks.
        later("help.about");
        FxTestSupport.waitFor(() -> FxTestSupport.dialogPane() != null, "About");
        FxTestSupport.run(() -> {
            var pane = FxTestSupport.dialogPane();
            pane.lookupAll(".hyperlink").forEach(n -> ((javafx.scene.control.Hyperlink) n).fire());
            pane.getScene().getWindow().hide();
        });
        run("help.debugLog");
        FxTestSupport.run(() -> {
            var log = Window.getWindows().stream()
                    .filter(w -> w instanceof Stage st && "Debug Log".equals(st.getTitle()))
                    .findFirst()
                    .orElseThrow();
            log.getScene().getRoot().lookupAll(".button").stream()
                    .map(n -> (javafx.scene.control.Button) n)
                    .filter(b -> "Refresh".equals(b.getText()) || "Copy".equals(b.getText()))
                    .forEach(javafx.scene.control.Button::fire);
            log.hide();
        });
    }

    @Test
    @Order(20)
    void quittingSavesAndCloses() throws Exception {
        FxTestSupport.run(() -> {
            for (Window w : List.copyOf(Window.getWindows())) {
                if (w != stage) {
                    w.hide(); // what the steps before left open
                }
            }
        });
        open("a.http", 0);
        FxTestSupport.run(() -> window.requestPane().shownDocument().replaceLines(0, 0, List.of("# before quitting")));
        // Another program changed the file too: quitting asks whose version to keep.
        Path a = dir.resolve("a.http");
        Files.writeString(a, Files.readString(a) + "\n# from elsewhere\n");
        later("app.quit");
        FxTestSupport.answer("Save mine");
        FxTestSupport.waitFor(() -> !stage.isShowing(), "the window to close");
        assertTrue(
                Files.readString(dir.resolve("a.http")).contains("# before quitting")
                        || Files.readString(dir.resolve("made.http")).contains("# before quitting"),
                "the edit was saved on the way out");
        assertFalse(FxTestSupport.call(stage::isShowing));
    }
}
