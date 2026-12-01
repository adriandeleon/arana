package app.arana.ui;

import java.util.List;

import javafx.geometry.Pos;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

import atlantafx.base.theme.Styles;
import org.jspecify.annotations.Nullable;

import static app.arana.i18n.Catalog.tr;

/**
 * Arana's menu bar. Every row is a registered command: its title, its chord and its enabled state come from the
 * registry (MENU-01), read again each time a menu opens (MENU-03). Rows carry no accelerators of their own: the
 * window's one key filter runs the chords (MENU-02). In the in-window bar a row lays out title, spacer and chord;
 * on macOS, where the system menu bar is used, the chord follows the title. F10 and a lone Alt open the bar
 * (MENU-17). Destructive rows are red (MENU-12).
 */
final class AppMenus {

    /** A row of the bar: a command id, a separator ({@code null}), or a submenu. */
    private sealed interface Row permits Cmd, Sep, Sub {}

    private record Cmd(String id, boolean danger) implements Row {}

    private record Sep() implements Row {}

    private record Sub(String title, List<Row> rows) implements Row {}

    private static Cmd cmd(String id) {
        return new Cmd(id, false);
    }

    private static Cmd danger(String id) {
        return new Cmd(id, true);
    }

    private static final Sep SEP = new Sep();

    private final Commands commands;
    private final boolean systemBar;

    private AppMenus(Commands commands, boolean systemBar) {
        this.commands = commands;
        this.systemBar = systemBar;
    }

    /** The bar, with the menus the user confirmed: File, Edit, Request, Response, Environment, View, Help. */
    static MenuBar build(Commands commands, List<String[]> contentTypes) {
        boolean mac = app.arana.Os.isMac();
        var menus = new AppMenus(commands, mac);
        List<Row> types = contentTypes.stream()
                .<Row>map(t -> cmd("request.contentType." + t[0]))
                .toList();
        List<Row> requestTabs = List.of("params", "headers", "body", "auth", "options", "scripts", "source").stream()
                .<Row>map(t -> cmd("request.tab." + t))
                .toList();
        List<Row> responseTabs = List.of("body", "headers", "tests", "request", "notes").stream()
                .<Row>map(t -> cmd("response.tab." + t))
                .toList();
        var bar = new MenuBar(
                menus.menu(
                        tr("menu.file"),
                        List.of(
                                cmd("request.new"),
                                cmd("file.new"),
                                cmd("folder.open"),
                                SEP,
                                cmd("file.save"),
                                cmd("file.reload"),
                                cmd("request.importCurl"),
                                SEP,
                                cmd("settings.open"),
                                SEP,
                                cmd("app.quit"))),
                menus.menu(
                        tr("menu.edit"),
                        List.of(
                                cmd("edit.undo"),
                                SEP,
                                cmd("request.rename"),
                                cmd("request.duplicate"),
                                cmd("request.moveUp"),
                                cmd("request.moveDown"),
                                danger("request.delete"),
                                SEP,
                                cmd("find.show"),
                                cmd("find.next"),
                                cmd("find.previous"),
                                SEP,
                                cmd("request.formatJson"))),
                menus.menu(
                        tr("menu.request"),
                        List.of(
                                cmd("request.send"),
                                cmd("request.runAll"),
                                cmd("request.cancel"),
                                SEP,
                                cmd("palette.requests"),
                                cmd("request.prev"),
                                cmd("request.next"),
                                SEP,
                                cmd("request.focusUrl"),
                                cmd("request.cycleMethod"),
                                new Sub(tr("menu.contentType"), types),
                                cmd("request.bodyFromFile"))),
                menus.menu(
                        tr("menu.response"),
                        concat(
                                List.of(
                                        cmd("response.copyCurl"),
                                        cmd("response.saveBody"),
                                        SEP,
                                        cmd("history.show"),
                                        danger("history.clear"),
                                        SEP),
                                responseTabs)),
                menus.menu(tr("menu.environment"), List.of(cmd("env.choose"), cmd("env.edit"))),
                menus.menu(
                        tr("menu.view"),
                        List.of(
                                cmd("palette.show"),
                                cmd("tool.sidebar"),
                                cmd("view.focusSidebar"),
                                new Sub(tr("menu.requestTabs"), requestTabs),
                                SEP,
                                cmd("view.theme"),
                                cmd("settings.theme"),
                                SEP,
                                cmd("view.uiZoomIn"),
                                cmd("view.uiZoomOut"),
                                cmd("view.uiZoomReset"),
                                SEP,
                                cmd("view.statusBar"),
                                cmd("view.titleBarMenus"))),
                // DOCS-07's order: Command Palette · Documentation · the keyboard reference · Check for Updates ·
                // Message Log · Debug Log · Report a Problem · Pauta Conformance · About.
                menus.menu(
                        tr("menu.help"),
                        List.of(
                                cmd("palette.show"),
                                cmd("help.documentation"),
                                cmd("help.shortcuts"),
                                SEP,
                                cmd("help.checkForUpdates"),
                                cmd("view.messageLog"),
                                cmd("help.debugLog"),
                                cmd("help.reportProblem"),
                                SEP,
                                cmd("help.pauta"),
                                cmd("help.about"))));
        bar.setUseSystemMenuBar(mac);
        bar.getStyleClass().add("app-menu-bar");
        return bar;
    }

    private static List<Row> concat(List<Row> a, List<Row> b) {
        var out = new java.util.ArrayList<Row>(a);
        out.addAll(b);
        return out;
    }

    private Menu menu(String title, List<Row> rows) {
        var menu = new Menu(title);
        menu.setMnemonicParsing(true);
        fill(menu, rows);
        // MENU-03: enabled states (and titles and chords) are read from the registry each time the menu opens.
        menu.setOnShowing(e -> refresh(menu));
        return menu;
    }

    private void fill(Menu menu, List<Row> rows) {
        for (Row row : rows) {
            switch (row) {
                case Sep s -> menu.getItems().add(new SeparatorMenuItem());
                case Sub sub -> {
                    var m = new Menu(sub.title());
                    fill(m, sub.rows());
                    m.setOnShowing(e -> refresh(m));
                    menu.getItems().add(m);
                }
                case Cmd c -> {
                    MenuItem item = item(c);
                    if (item != null) {
                        menu.getItems().add(item);
                    }
                }
            }
        }
    }

    /** A command's row; null when the registry has no such command. */
    private @Nullable MenuItem item(Cmd c) {
        var command = commands.byId(c.id()).orElse(null);
        if (command == null) {
            return null;
        }
        MenuItem item = systemBar ? new MenuItem(label(command)) : drawn(command.title(), command.shortcutText());
        if (c.danger()) {
            item.getStyleClass().add(Styles.DANGER);
        }
        item.setUserData(c.id());
        item.setOnAction(e -> commands.run(c.id()));
        return item;
    }

    /**
     * A row of a menu the app draws itself (a menu button's drop-down) that runs command {@code id}: laid out as the
     * menu bar's rows are, with the chord from the registry in the chord column (MENU-15). {@code title} words it
     * for that menu; the command's own title when null.
     */
    static MenuItem row(Commands commands, String id, @Nullable String title) {
        var command = commands.byId(id).orElseThrow();
        MenuItem item = drawn(title != null ? title : command.title(), command.shortcutText());
        item.setUserData(id);
        item.setOnAction(e -> commands.run(id));
        return item;
    }

    /** A drawn row: icon column, title, spacer, chord. */
    private static MenuItem drawn(String text, String shortcut) {
        var title = new Label(text);
        title.getStyleClass().add("menu-title");
        var spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        var chord = new Label(shortcut);
        chord.getStyleClass().add("menu-chord");
        // The icon column (MENU-02, MENU-18): 22 px with 8 px to the title; no row borrows a glyph (MENU-14).
        var icon = new Region();
        icon.setMinWidth(22);
        icon.setPrefWidth(22);
        var box = new HBox(8, icon, title, spacer, chord);
        box.setAlignment(Pos.CENTER_LEFT);
        box.setMinWidth(260);
        // The row lays out its own nodes: it carries its text for screen readers (ACC-01).
        box.setAccessibleText(shortcut.isEmpty() ? text : text + ", " + shortcut);
        var custom = new CustomMenuItem(box);
        custom.setHideOnClick(true);
        return custom;
    }

    private static String label(Commands.Command command) {
        return command.shortcutText().isEmpty() ? command.title() : command.title() + "\t" + command.shortcutText();
    }

    /** Re-reads each row's enabled state from its command's gate. */
    private void refresh(Menu menu) {
        for (MenuItem item : menu.getItems()) {
            if (item.getUserData() instanceof String id) {
                commands.byId(id).ifPresent(c -> item.setDisable(!c.isEnabled()));
            }
        }
    }
}
