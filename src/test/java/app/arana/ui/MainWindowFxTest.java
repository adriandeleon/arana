package app.arana.ui;

import java.util.List;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.layout.HBox;
import javafx.stage.Stage;
import javafx.stage.Window;

import app.arana.run.AppState;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The real main window on the Headless glass platform (PLAT-11): no display needed. */
@Tag("fx")
class MainWindowFxTest {

    private static Stage stage;
    private static MainWindow window;
    private static AppState state;

    @BeforeAll
    static void open() throws Exception {
        FxTestSupport.boot();
        FxTestSupport.run(() -> {
            Fonts.install();
            state = new AppState();
            state.shareHistoryWithEditora = false; // a test never touches Editora's real history
            stage = new Stage();
            window = new MainWindow(stage, state);
            window.show();
        });
    }

    @AfterAll
    static void close() throws Exception {
        FxTestSupport.run(() -> stage.hide());
    }

    private static MenuBar menuBar() {
        return (MenuBar) stage.getScene().getRoot().lookup(".app-menu-bar");
    }

    @Test
    void theMenuBarHasTheSevenMenus() throws Exception {
        List<String> titles = FxTestSupport.call(
                () -> menuBar().getMenus().stream().map(Menu::getText).toList());
        assertEquals(List.of("_File", "_Edit", "_Request", "Res_ponse", "E_nvironment", "_View", "_Help"), titles);
    }

    /** PAL-01, TABS-13: the palette and the sidebar answer to their standard ids. */
    @Test
    void standardCommandIds() throws Exception {
        Commands commands = FxTestSupport.call(window::commands);
        assertTrue(commands.byId("palette.show").isPresent());
        assertTrue(commands.byId("tool.sidebar").isPresent());
        assertFalse(commands.byId("palette.open").isPresent());
        assertFalse(commands.byId("view.sidebar").isPresent());
        boolean shown =
                FxTestSupport.call(() -> stage.getScene().lookup(".sidebar").isVisible());
        FxTestSupport.run(() -> commands.run("tool.sidebar"));
        assertTrue(FxTestSupport.call(() -> stage.getScene().lookup(".sidebar") == null
                || stage.getScene().lookup(".sidebar").isVisible() != shown
                || !stage.getScene().lookup(".sidebar").isManaged()));
        FxTestSupport.run(() -> commands.run("tool.sidebar"));
    }

    /** MENU-15: a drawn row shows its command's chord from the registry, in the chord column. */
    @Test
    void drawnRowsShowTheChordFromTheRegistry() throws Exception {
        Commands commands = FxTestSupport.call(window::commands);
        MenuItem row = FxTestSupport.call(() -> AppMenus.row(commands, "env.edit", "Edit environments…"));
        HBox box = (HBox) ((CustomMenuItem) row).getContent();
        Label chord = (Label) box.getChildren().getLast();
        assertTrue(chord.getStyleClass().contains("menu-chord"));
        assertEquals(commands.byId("env.edit").orElseThrow().shortcutText(), chord.getText());
        assertFalse(chord.getText().isEmpty());
    }

    /** TBAR-03: button tooltips name the command and its chord from the registry. */
    @Test
    void tooltipsComeFromTheRegistry() throws Exception {
        Commands commands = FxTestSupport.call(window::commands);
        String send = Icons.commandName(commands, "request.send");
        assertTrue(send.startsWith("Send request (") && send.endsWith(")"), send);
        assertEquals(commands.byId("palette.show").orElseThrow().shortcutText(), Icons.chord(commands, "palette.show"));
        assertEquals("", Icons.chord(commands, "no.such.command"));
    }

    /** ICON-01: every window's scene carries the UI font sheet. */
    @Test
    void everySceneCarriesTheUiFont() throws Exception {
        FxTestSupport.run(() -> {
            var other = new Stage();
            other.setScene(new Scene(new Label("x")));
            other.show();
            for (Window w : Window.getWindows()) {
                if (w.getScene() != null) {
                    assertTrue(w.getScene().getStylesheets().contains(Fonts.SHEET), "a window without Inter");
                }
            }
            other.hide();
        });
        assertEquals(4, FxTestSupport.call(Fonts::load));
    }

    /** WIN-11: Cancel left of every action, the same order on every OS. */
    @Test
    void dialogsHaveOneButtonOrder() throws Exception {
        String order = FxTestSupport.call(() -> {
            var alert = Dialogs.styled(
                    new Alert(Alert.AlertType.CONFIRMATION, "x", ButtonType.OK, ButtonType.CANCEL), null);
            Node bar = alert.getDialogPane().lookup(".button-bar");
            assertNotNull(bar);
            return ((ButtonBar) bar).getButtonOrder();
        });
        assertEquals(Dialogs.BUTTON_ORDER, order);
        assertTrue(order.indexOf('C') < order.indexOf('O') && order.indexOf('C') < order.indexOf('Y'));
    }

    /** REPO-10: the icon from branding/arana.svg, at every size, on the main window and on the windows it opens. */
    @Test
    void everyWindowCarriesTheAppIcon() throws Exception {
        assertEquals(
                AppIcons.SIZES.length,
                FxTestSupport.call(() -> AppIcons.images().size()));
        assertEquals(
                List.of(16.0, 32.0, 64.0, 128.0, 256.0),
                FxTestSupport.call(() -> stage.getIcons().stream()
                        .map(javafx.scene.image.Image::getWidth)
                        .toList()));
        FxTestSupport.run(() -> window.commands().run("settings.open"));
        Stage settings = FxTestSupport.call(() -> window.settingsWindow().stage());
        assertEquals(
                AppIcons.SIZES.length,
                FxTestSupport.call(() -> settings.getIcons().size()));
        FxTestSupport.run(settings::close);
    }

    /** The top bar's last button opens Settings and is named after its command, chord included (TBAR-03). */
    @Test
    void theTopBarsButtonOpensSettings() throws Exception {
        var button = FxTestSupport.call(window::settingsButton);
        assertNotNull(button);
        assertTrue(FxTestSupport.call(() -> button.getAccessibleText().startsWith("Settings")));
        FxTestSupport.run(button::fire);
        Stage settings = FxTestSupport.call(() -> window.settingsWindow().stage());
        assertTrue(FxTestSupport.call(settings::isShowing));
        FxTestSupport.run(settings::close);
    }

    /** The latest zoom wins: a step back while a zoom is still being built, or two steps in a row, is never lost. */
    @Test
    void theLatestZoomWins() throws Exception {
        try {
            FxTestSupport.run(() -> {
                window.zoom(80);
                window.zoom(AppState.DEFAULT_UI_ZOOM);
            });
            FxTestSupport.settleIo();
            assertEquals(AppState.DEFAULT_UI_ZOOM, FxTestSupport.call(() -> state.uiZoom));
            FxTestSupport.run(() -> {
                window.commands().run("view.uiZoomIn");
                window.commands().run("view.uiZoomIn");
            });
            FxTestSupport.settleIo();
            assertEquals(120, FxTestSupport.call(() -> state.uiZoom));
        } finally {
            FxTestSupport.run(() -> window.zoom(AppState.DEFAULT_UI_ZOOM));
            FxTestSupport.settleIo();
        }
    }
}
