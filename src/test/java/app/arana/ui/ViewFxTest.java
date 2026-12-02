package app.arana.ui;

import java.util.List;
import java.util.Objects;

import javafx.application.Application;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.stage.Stage;
import javafx.stage.Window;

import app.arana.run.AppState;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The View group: UI zoom (WIN-12, MENU-16), the theme that follows the system (ICON-16), the status bar (WIN-01) and the title bar's menus (WIN-03). */
@Tag("fx")
class ViewFxTest {

    private static Stage stage;
    private static MainWindow window;
    private static AppState state;

    @BeforeAll
    static void open() throws Exception {
        FxTestSupport.boot();
        FxTestSupport.run(() -> {
            state = new AppState();
            state.shareHistoryWithEditora = false;
            stage = new Stage();
            window = new MainWindow(stage, state);
            window.show();
        });
    }

    @AfterEach
    void backToDefaults() throws Exception {
        FxTestSupport.run(() -> {
            window.applyZoom(AppState.DEFAULT_UI_ZOOM);
            window.setTheme(AppState.THEME_DARK);
            state.showStatusBar = true;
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

    /** WIN-12: one setting scales the theme and every window's sheet at once, and the default puts them back. */
    @Test
    void theZoomScalesEveryStylesheetAtOnce() throws Exception {
        String app100 = Appearance.appSheet(AppState.DEFAULT_UI_ZOOM);
        FxTestSupport.run(() -> Appearance.prepare(150));
        FxTestSupport.run(() -> window.applyZoom(150));
        assertEquals(150, FxTestSupport.call(() -> state.uiZoom));
        assertEquals(1.5, FxTestSupport.call(() -> Appearance.factor().get()));
        assertTrue(
                FxTestSupport.call(() -> Application.getUserAgentStylesheet().startsWith("data:text/css")),
                "the theme itself is scaled: its CSS can be read from the module");
        List<String> sheets =
                FxTestSupport.call(() -> List.copyOf(stage.getScene().getStylesheets()));
        assertTrue(sheets.contains(Appearance.appSheet(150)), sheets.toString());
        assertFalse(sheets.contains(app100));

        FxTestSupport.run(() -> window.commands().run("view.uiZoomReset"));
        // Reset builds nothing new (100% is the bundled sheets), but goes through the background thread: wait.
        long until = System.nanoTime() + 10_000_000_000L;
        while (FxTestSupport.call(() -> state.uiZoom) != AppState.DEFAULT_UI_ZOOM) {
            assertTrue(System.nanoTime() < until, "the zoom never came back");
            Thread.sleep(10);
        }
        assertTrue(FxTestSupport.call(() -> stage.getScene().getStylesheets().contains(app100)));
        assertFalse(
                FxTestSupport.call(() -> Application.getUserAgentStylesheet().startsWith("data:")));
    }

    /** WIN-12: the three commands step within the range and say when they can't. */
    @Test
    void theZoomCommandsStepAndStopAtTheEnds() throws Exception {
        Commands commands = FxTestSupport.call(window::commands);
        assertFalse(FxTestSupport.call(
                () -> commands.byId("view.uiZoomReset").orElseThrow().isEnabled()));
        FxTestSupport.run(() -> window.applyZoom(AppState.MAX_UI_ZOOM));
        assertFalse(FxTestSupport.call(
                () -> commands.byId("view.uiZoomIn").orElseThrow().isEnabled()));
        assertTrue(FxTestSupport.call(
                () -> commands.byId("view.uiZoomOut").orElseThrow().isEnabled()));
        assertFalse(FxTestSupport.call(
                        () -> commands.byId("view.uiZoomIn").orElseThrow().shortcutText())
                .isEmpty());
    }

    /** MENU-16: a menu opened from a monospace node is drawn in 14 px with 11 px chords, scaled by the zoom. */
    @Test
    void menusKeepTheirOwnSizeWhereverTheyOpenAndFollowTheZoom() throws Exception {
        assertEquals(List.of(14.0, 11.0), menuSizes());
        FxTestSupport.run(() -> Appearance.prepare(150));
        FxTestSupport.run(() -> window.applyZoom(150));
        assertEquals(List.of(21.0, 16.5), menuSizes());
    }

    /** MENU-18: at the default zoom a menu row is 34 px high, its title 30 px in from the row's edge. */
    @Test
    void aMenuRowIsTheFamilysRow() throws Exception {
        FxTestSupport.run(() -> Appearance.prepare(100));
        FxTestSupport.run(() -> window.applyZoom(100));
        // The window restyled for the zoom before the menu opens from it, or the menu looks up colors on a stale root.
        FxTestSupport.run(() -> stage.getScene().getRoot().applyCss());
        ContextMenu menu = FxTestSupport.call(() -> {
            Node mono = stage.getScene().getRoot().lookup(".mono");
            var m = new ContextMenu(AppMenus.row(window.commands(), "palette.show", null));
            m.show(mono, Side.BOTTOM, 0, 0);
            return m;
        });
        FxTestSupport.waitFor(
                () -> menu.getSkin() != null
                        && menu.getSkin().getNode().lookup(".menu-item") instanceof Node n
                        && n.getLayoutBounds().getHeight() > 0,
                "the menu's rows laid out");
        List<Double> row = FxTestSupport.call(() -> {
            Node skin = menu.getSkin().getNode();
            Node item = skin.lookup(".menu-item");
            Node title = skin.lookup(".menu-title");
            double height = item.getLayoutBounds().getHeight();
            double inset = item.sceneToLocal(title.localToScene(0, 0)).getX();
            menu.hide();
            return List.of(height, inset);
        });
        assertEquals(34, row.get(0), 1.0, "the row's height");
        assertEquals(12 + 22 + 8, row.get(1), 1.0, "padding, icon column and gap before the title");
    }

    /** The title and chord sizes of a menu row, the menu shown from a node in the code font. */
    private static List<Double> menuSizes() throws Exception {
        return FxTestSupport.call(() -> {
            Node mono = stage.getScene().getRoot().lookup(".mono");
            assertNotNull(mono, "a node in the code font to open the menu from");
            var menu = new ContextMenu(AppMenus.row(window.commands(), "palette.show", null));
            menu.show(mono, Side.BOTTOM, 0, 0);
            Node skin = menu.getSkin().getNode();
            skin.applyCss();
            double title = ((Label) skin.lookup(".menu-title")).getFont().getSize();
            double chord = ((Label) skin.lookup(".menu-chord")).getFont().getSize();
            menu.hide();
            return List.of(title, chord);
        });
    }

    /** ICON-16: the theme can follow the system, and the toggle picks the opposite of what shows. */
    @Test
    void theThemeCanFollowTheSystem() throws Exception {
        FxTestSupport.run(() -> window.setTheme(AppState.THEME_SYSTEM));
        boolean systemDark = FxTestSupport.call(() ->
                javafx.application.Platform.getPreferences().getColorScheme() == javafx.application.ColorScheme.DARK);
        assertEquals(systemDark, FxTestSupport.call(window::isDark));
        assertTrue(FxTestSupport.call(
                () -> stage.getScene().getRoot().getStyleClass().contains(systemDark ? "dark" : "light")));

        FxTestSupport.run(() -> window.commands().run("view.theme"));
        assertEquals(
                systemDark ? AppState.THEME_LIGHT : AppState.THEME_DARK,
                FxTestSupport.call(() -> state.theme),
                "the toggle chooses the other one outright");
    }

    /** ACC-09: the high-contrast theme puts its sheet last on the window's scene, and choosing another takes it off. */
    @Test
    void theHighContrastThemeLaysItsRolesOverTheDarkTheme() throws Exception {
        String sheet = Objects.requireNonNull(Appearance.class.getResource(Appearance.HIGH_CONTRAST_CSS))
                .toExternalForm();
        FxTestSupport.run(() -> window.setTheme(AppState.THEME_HIGH_CONTRAST));
        assertTrue(FxTestSupport.call(window::isDark));
        assertEquals(
                sheet,
                FxTestSupport.call(() -> stage.getScene().getStylesheets().getLast()));
        FxTestSupport.run(() -> window.setTheme(AppState.THEME_LIGHT));
        assertFalse(FxTestSupport.call(() -> stage.getScene().getStylesheets().contains(sheet)));
        assertFalse(FxTestSupport.call(window::isDark));

        // Chosen before a start: the window has it before it shows.
        var saved = new AppState();
        saved.theme = AppState.THEME_HIGH_CONTRAST;
        saved.shareHistoryWithEditora = false;
        assertTrue(FxTestSupport.call(() -> {
            var other = new Stage();
            var opened = new MainWindow(other, saved);
            boolean has = opened.isDark() && other.getScene().getStylesheets().contains(sheet);
            other.close();
            return has;
        }));
    }

    /**
     * ICON-18: a chosen environment is named in the accent, none in the muted ink; on the label, where the theme's own
     * {@code .menu-button > .label} would otherwise win.
     */
    @Test
    void theChosenEnvironmentIsNamedInTheAccent() throws Exception {
        List<javafx.scene.paint.Paint> fills = FxTestSupport.call(() -> {
            var button =
                    (javafx.scene.control.MenuButton) stage.getScene().getRoot().lookup(".env-button");
            boolean was = button.getStyleClass().contains("env-active");
            var out = new java.util.ArrayList<javafx.scene.paint.Paint>();
            for (boolean active : List.of(false, true)) {
                button.getStyleClass().remove("env-active");
                if (active) {
                    button.getStyleClass().add("env-active");
                }
                button.applyCss();
                out.add(((Label) button.lookup(".label")).getTextFill());
            }
            button.getStyleClass().remove("env-active");
            if (was) {
                button.getStyleClass().add("env-active");
            }
            var probe = new Label();
            probe.setStyle("-fx-text-fill: -color-accent-fg;");
            ((javafx.scene.layout.Pane) button.getParent()).getChildren().add(probe);
            probe.applyCss();
            out.add(probe.getTextFill());
            ((javafx.scene.layout.Pane) button.getParent()).getChildren().remove(probe);
            return out;
        });
        assertEquals(fills.get(2), fills.get(1), "the chosen one is in the accent");
        assertFalse(fills.get(0).equals(fills.get(1)), "none is not");
    }

    /** WIN-01: the status bar shows by default and its command hides it and shows it again. */
    @Test
    void theStatusBarCanBeHidden() throws Exception {
        Node bar = FxTestSupport.call(window::statusBarNode);
        assertTrue(FxTestSupport.call(() -> bar.isVisible() && bar.isManaged()));
        FxTestSupport.run(() -> window.commands().run("view.statusBar"));
        assertFalse(FxTestSupport.call(() -> bar.isVisible() || bar.isManaged()));
        assertFalse(FxTestSupport.call(() -> state.showStatusBar));
        FxTestSupport.run(() -> window.commands().run("view.statusBar"));
        assertTrue(FxTestSupport.call(bar::isVisible));
    }

    /**
     * WIN-03: the menus sit in a HeaderBar on an extended window exactly where the platform can draw one and the
     * setting (on by default) asks for it; elsewhere the setting's command is disabled and says why.
     */
    @Test
    void theMenusSitInTheTitleBarWhereThePlatformCan() throws Exception {
        assertTrue(new AppState().titleBarMenus, "on by default");
        String why = FxTestSupport.call(MainWindow::titleBarMenusUnavailable);
        if (why == null) {
            assertNotNull(FxTestSupport.call(window::headerBar));
            assertEquals(javafx.stage.StageStyle.EXTENDED, FxTestSupport.call(stage::getStyle));
            assertNotNull(FxTestSupport.call(() -> window.headerBar().lookup(".app-menu-bar")));
        } else {
            assertNull(FxTestSupport.call(window::headerBar));
            assertFalse(FxTestSupport.call(() ->
                    window.commands().byId("view.titleBarMenus").orElseThrow().isEnabled()));
        }
    }
}
