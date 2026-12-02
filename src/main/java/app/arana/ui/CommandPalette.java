package app.arana.ui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import atlantafx.base.theme.Styles;
import org.jspecify.annotations.Nullable;

import static app.arana.i18n.Catalog.tr;

/**
 * The command palette: one search box over commands, requests and environments. Type to filter (letters in
 * order, like VS Code), arrows to move, Enter to run, Esc to close. A leading {@code >} limits it to commands,
 * {@code #} to requests and {@code @} to environments; the palette opens in those modes from their own shortcuts.
 */
public final class CommandPalette extends StackPane {

    /**
     * One row: what it says, where it belongs, its shortcut, the HTTP method its badge shows (or null), and what Enter
     * does. The badge is drawn by the row itself: a node can sit in one row only, and items outlive their rows.
     */
    public record Item(
            String kind,
            String title,
            String detail,
            String shortcut,
            @Nullable String method,
            Runnable action,
            @Nullable String description,
            @Nullable String unavailable,
            @Nullable String id,
            boolean current) {

        /** An item that can always run, with no description of its own. */
        public Item(
                String kind, String title, String detail, String shortcut, @Nullable String method, Runnable action) {
            this(kind, title, detail, shortcut, method, action, null, null, null, false);
        }

        /** This item, marked as the value in force: a picker opens on it (QOPEN-04). */
        public Item current(boolean isCurrent) {
            return new Item(kind, title, detail, shortcut, method, action, description, unavailable, id, isCurrent);
        }

        /**
         * What a query finds an item by besides its title (KBD-06): a command's id in words ({@code request.importCurl}
         * is "request import curl"), a request's file and URL. Never the description, which is shown, not matched.
         */
        String terms() {
            String words =
                    id == null ? "" : id.replaceAll("([a-z])([A-Z])", "$1 $2").replace('.', ' ');
            return (words + " " + detail).toLowerCase(Locale.ROOT);
        }
    }

    /** PAL-10: the card's width, a row's height and the rows shown before the list scrolls, at 100% zoom. */
    static final double WIDTH = 620;

    static final double ROW_HEIGHT = 36;
    static final int VISIBLE_ROWS = 8;

    public enum Mode {
        ALL("", "palette.prompt.all", null, "palette.empty.all"),
        COMMANDS(">", "palette.prompt.commands", null, "palette.empty.all"),
        REQUESTS("#", "palette.prompt.pick", "command.palette.requests", "palette.empty.requests"),
        ENVIRONMENTS("@", "palette.prompt.pick", "command.env.choose", "palette.empty.environments"),
        HISTORY("%", "palette.prompt.pick", "command.history.show", "palette.empty.history");

        final String prefix;
        final String prompt;
        /** The title over the field when this mode is a picker (QOPEN-02); the palette itself has none. */
        final @Nullable String title;
        /** What an empty list says (QOPEN-10). */
        final String empty;

        Mode(String prefix, String prompt, @Nullable String title, String empty) {
            this.prefix = prefix;
            this.prompt = prompt;
            this.title = title;
            this.empty = empty;
        }
    }

    private final TextField search = new TextField();
    private final ListView<Scored> list = new ListView<>();
    /** A picker's title over the field, naming what is chosen (QOPEN-02); hidden in the palette itself. */
    private final Label heading = new Label();
    /** What an empty list says, in place of a blank card (QOPEN-10). */
    private final Label placeholder = new Label();
    /** The empty-list sentence of what is open now. */
    private String emptyText = "";
    /** The active keymap, which the line and page moves and the help key come from (PAL-06, PAL-08, PAL-09). */
    private app.arana.keys.@Nullable Keybindings keys;
    /** Opens a command's page in the docs (PAL-08). */
    private java.util.function.Consumer<String> help = id -> {};

    private final Supplier<List<Item>> commands;
    private final Supplier<List<Item>> requests;
    private final Supplier<List<Item>> environments;
    private Supplier<List<Item>> history = List::of;
    private List<Item> pool = List.of();
    /** The rows of an open pick ({@link #pick}), or null for the usual commands, requests and environments. */
    private @Nullable List<Item> picking;

    private @Nullable Node returnFocus;

    private record Scored(Item item, int score) {}

    /** The line under the list: the selected row's description, and why it can't run when it can't (PAL-02). */
    private final Label about = new Label();

    private void describe(@Nullable Scored selected) {
        Item it = selected == null ? null : selected.item();
        // A request or an environment says all it has in its row: the line is for a description or a reason.
        String text = it == null
                ? ""
                : it.unavailable() != null ? it.unavailable() : it.description() != null ? it.description() : "";
        about.setText(text);
        about.setVisible(!text.isBlank());
        about.setManaged(!text.isBlank());
        about.pseudoClassStateChanged(UNAVAILABLE, it != null && it.unavailable() != null);
    }

    private static final javafx.css.PseudoClass UNAVAILABLE = javafx.css.PseudoClass.getPseudoClass("unavailable");

    /** Runs the first row listed, as Enter on it would: for the tests. */
    void runFirst() {
        if (filterPending) {
            filterPending = false;
            filter();
        }
        list.getSelectionModel().select(0);
        runSelected();
    }

    /** Runs the row titled {@code title}, as clicking it would: for the tests. */
    void runTitled(String title) {
        if (filterPending) {
            filterPending = false;
            filter();
        }
        for (Scored s : list.getItems()) {
            if (s.item().title().equals(title)) {
                list.getSelectionModel().select(s);
                runSelected();
                return;
            }
        }
        throw new IllegalStateException("no row titled " + title);
    }

    /** The text of the line under the list: for the tests. */
    String about() {
        return about.getText();
    }

    public CommandPalette(
            Supplier<List<Item>> commands, Supplier<List<Item>> requests, Supplier<List<Item>> environments) {
        this.commands = commands;
        this.requests = requests;
        this.environments = environments;
        getStyleClass().add("palette-layer");
        setVisible(false);
        setManaged(false);

        search.getStyleClass().addAll("palette-search");
        list.getStyleClass().addAll("palette-list", Styles.DENSE);
        list.setAccessibleText(tr("palette.results"));
        list.setCellFactory(lv -> new Row());
        Appearance.bind(list.fixedCellSizeProperty(), ROW_HEIGHT); // follows the UI zoom (WIN-12)
        placeholder.getStyleClass().addAll(Styles.TEXT_MUTED);
        placeholder.setWrapText(true);
        list.setPlaceholder(placeholder);
        heading.getStyleClass().addAll("palette-heading", Styles.TEXT_SMALL, Styles.TEXT_BOLD);
        heading.setVisible(false);
        heading.setManaged(false);
        list.setFocusTraversable(false);
        list.setOnMouseClicked(e -> {
            if (e.getClickCount() == 1) {
                runSelected();
            }
        });

        // PAL-02: the description of the row under the cursor, and why it can't run when it can't.
        about.getStyleClass().addAll("palette-about", Styles.TEXT_SMALL);
        about.setWrapText(true);
        about.setMaxWidth(Double.MAX_VALUE);
        list.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> describe(n));
        var box = new VBox(heading, search, list, about);
        box.getStyleClass().add("palette");
        Appearance.bind(box.maxWidthProperty(), WIDTH); // follows the UI zoom (WIN-12)
        box.setMaxHeight(Region.USE_PREF_SIZE);
        StackPane.setAlignment(box, Pos.TOP_CENTER);
        StackPane.setMargin(box, new Insets(72, 0, 0, 0));
        // ACC-02: a click outside the card closes the palette; a screen reader hears a button that does the same.
        var backdrop = new Region() {
            @Override
            public void executeAccessibleAction(javafx.scene.AccessibleAction action, @Nullable Object... parameters) {
                if (action == javafx.scene.AccessibleAction.FIRE) {
                    hide();
                } else {
                    super.executeAccessibleAction(action, parameters);
                }
            }
        };
        backdrop.setAccessibleRole(javafx.scene.AccessibleRole.BUTTON);
        backdrop.setAccessibleText(tr("button.close"));
        backdrop.setOnMouseClicked(e -> hide());
        getChildren().addAll(backdrop, box);

        search.textProperty().addListener((obs, o, n) -> requestFilter());
        search.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            switch (e.getCode()) {
                case ESCAPE -> {
                    hide();
                    e.consume();
                }
                case ENTER -> {
                    runSelected();
                    e.consume();
                }
                case DOWN -> {
                    move(1);
                    e.consume();
                }
                case UP -> {
                    move(-1);
                    e.consume();
                }
                case PAGE_DOWN -> {
                    move(VISIBLE_ROWS);
                    e.consume();
                }
                case PAGE_UP -> {
                    move(-VISIBLE_ROWS);
                    e.consume();
                }
                case HOME, END -> {
                    // QOPEN-06: Ctrl+Home and Ctrl+End (Cmd on macOS) go to the ends; plain Home and End stay the
                    // caret's.
                    if (e.isShortcutDown()) {
                        moveTo(e.getCode() == KeyCode.HOME ? 0 : list.getItems().size() - 1);
                        e.consume();
                    }
                }
                default -> {
                    if (keyed(e)) {
                        e.consume();
                    }
                }
            }
        });
        search.focusedProperty().addListener((obs, o, focused) -> {
            if (!focused && isVisible() && !list.isFocused()) {
                hide();
            }
        });
    }

    public void setHistory(Supplier<List<Item>> history) {
        this.history = history;
    }

    /** Opens a command's page in the docs, for the help key (PAL-08). */
    public void setHelp(java.util.function.Consumer<String> help) {
        this.help = help;
    }

    /**
     * PAL-09: takes a new keymap at once. The line and page moves and the help key follow it, and an open palette
     * reads its rows again, so their key chips show the new chords. (The opener chip is the window's, set with it.)
     */
    public void rebind(app.arana.keys.Keybindings bindings) {
        this.keys = bindings;
        if (isVisible()) {
            pools.clear();
            filter();
        }
    }

    /**
     * The keymap's own keys in the list (PAL-06, QOPEN-06): its line and page moves, the chords of the {@code nav.*}
     * commands ({@code C-n}, {@code C-p}, {@code C-v}, {@code M-v} in Emacs), and the help key. Arrows and Page
     * Up/Down work whatever the keymap.
     */
    private boolean keyed(KeyEvent e) {
        var bindings = keys;
        var stroke = app.arana.keys.KeyStroke.of(e);
        if (bindings == null || stroke == null) {
            return false;
        }
        if (bindings.binds("nav.lineDown", stroke)) {
            move(1);
        } else if (bindings.binds("nav.lineUp", stroke)) {
            move(-1);
        } else if (bindings.binds("nav.pageDown", stroke)) {
            move(VISIBLE_ROWS);
        } else if (bindings.binds("nav.pageUp", stroke)) {
            move(-VISIBLE_ROWS);
        } else if (stroke.equals(helpKey(bindings))) {
            Scored s = list.getSelectionModel().getSelectedItem();
            String id = s == null ? null : s.item().id();
            if (id == null) {
                return false;
            }
            help.accept(id);
        } else {
            return false;
        }
        return true;
    }

    /** The help key (PAL-08): the first of Ctrl+H, F1 and Shift+F1 the keymap leaves free, or null when none is. */
    static app.arana.keys.@Nullable KeyStroke helpKey(app.arana.keys.Keybindings bindings) {
        for (String text : List.of("Ctrl+H", "F1", "Shift+F1")) {
            var stroke = app.arana.keys.KeyStroke.parse(text);
            if (stroke != null && bindings.isFree(stroke)) {
                return stroke;
            }
        }
        return null;
    }

    public boolean isOpen() {
        return isVisible();
    }

    /**
     * Opens a picker on {@code items} alone (QOPEN-02): {@code title} over the field names the choice, the field's
     * prompt asks for a filter, and the item marked current is selected (QOPEN-04).
     */
    public void pick(String title, List<Item> items) {
        pools.clear();
        picking = List.copyOf(items);
        returnFocus = getScene() == null ? null : getScene().getFocusOwner();
        setManaged(true);
        setVisible(true);
        setHeading(title);
        emptyText = tr("palette.empty.pick");
        search.setPromptText(tr("palette.prompt.pick"));
        search.setAccessibleText(title); // the prompt goes once typing starts (ACC-01)
        search.setText("");
        requestFilter();
        search.requestFocus();
    }

    private void setHeading(@Nullable String text) {
        heading.setText(text == null ? "" : text);
        heading.setVisible(text != null);
        heading.setManaged(text != null);
    }

    /** The picker's title, or empty in the palette itself: for the tests. */
    String heading() {
        return heading.isVisible() ? heading.getText() : "";
    }

    private boolean filterPending;

    /**
     * What each mode lists, read from its supplier once per opening (PERF-08): typing only filters these, it never
     * walks the requests or the commands again. Emptied when the palette opens and closes.
     */
    private final java.util.EnumMap<Mode, List<Item>> pools = new java.util.EnumMap<>(Mode.class);

    private List<Item> pool(Mode mode, Supplier<List<Item>> source) {
        return pools.computeIfAbsent(mode, m -> List.copyOf(source.get()));
    }

    /**
     * Rebuilds the list on the next pass of the FX thread, once however many changes ask for it in one action
     * (PERF-06): setting the text and opening the palette ask together.
     */
    private void requestFilter() {
        if (filterPending) {
            return;
        }
        filterPending = true;
        javafx.application.Platform.runLater(() -> {
            if (filterPending) { // Enter may have filtered already
                filterPending = false;
                filter();
            }
        });
    }

    public void show(Mode mode) {
        pools.clear(); // read afresh: commands enable, requests and environments change while it's closed
        picking = null;
        returnFocus = getScene() == null ? null : getScene().getFocusOwner();
        setManaged(true);
        setVisible(true);
        setHeading(mode.title == null ? null : tr(mode.title));
        emptyText = tr(mode.empty);
        search.setPromptText(tr(mode.prompt));
        search.setAccessibleText(mode.title == null ? tr(mode.prompt) : tr(mode.title));
        search.setText(mode.prefix);
        requestFilter();
        search.requestFocus();
        search.end();
    }

    public void hide() {
        picking = null;
        pools.clear();
        setVisible(false);
        setManaged(false);
        if (returnFocus != null && returnFocus.getScene() != null) {
            returnFocus.requestFocus();
        }
    }

    private void filter() {
        String q = search.getText();
        Mode mode = Mode.ALL;
        for (Mode m : Mode.values()) {
            if (!m.prefix.isEmpty() && q.startsWith(m.prefix)) {
                mode = m;
                q = q.substring(1);
                break;
            }
        }
        List<Item> items = new ArrayList<>();
        if (picking != null) {
            items.addAll(picking);
            mode = null;
        }
        if (mode != null)
            switch (mode) {
                case COMMANDS -> items.addAll(pool(Mode.COMMANDS, commands));
                case REQUESTS -> items.addAll(pool(Mode.REQUESTS, requests));
                case ENVIRONMENTS -> items.addAll(pool(Mode.ENVIRONMENTS, environments));
                case HISTORY -> items.addAll(pool(Mode.HISTORY, history));
                case ALL -> {
                    items.addAll(pool(Mode.REQUESTS, requests));
                    items.addAll(pool(Mode.COMMANDS, commands));
                    items.addAll(pool(Mode.ENVIRONMENTS, environments));
                }
            }
        pool = items;
        String query = q.strip().toLowerCase(Locale.ROOT);
        List<Scored> scored = new ArrayList<>();
        for (int i = 0; i < pool.size(); i++) {
            Item it = pool.get(i);
            int s = query.isEmpty() ? -i : rank(query, it); // nothing typed: the supplier's own order (QOPEN-04)
            if (s > Integer.MIN_VALUE) {
                scored.add(new Scored(it, s));
            }
        }
        if (!query.isEmpty()) {
            scored.sort(Comparator.comparingInt(Scored::score).reversed());
        }
        list.setItems(FXCollections.observableArrayList(scored.size() > 200 ? scored.subList(0, 200) : scored));
        placeholder.setText(pool.isEmpty() ? emptyText : tr("palette.noMatch"));
        list.setPrefHeight((Math.min(VISIBLE_ROWS, Math.max(1, list.getItems().size())) * ROW_HEIGHT + 4)
                * Appearance.factor().get());
        if (!list.getItems().isEmpty()) {
            int at = 0;
            if (query.isEmpty() && heading.isVisible()) { // a picker, not the palette itself
                for (int i = 0; i < list.getItems().size(); i++) {
                    if (list.getItems().get(i).item().current()) {
                        at = i; // the value in force (QOPEN-04)
                        break;
                    }
                }
            }
            moveTo(at);
        }
    }

    /**
     * KBD-06: an item's rank for a query. The title is matched fuzzily, and a title that holds the query as typed
     * ranks above every fuzzy hit; the item's other words (a command's id, a request's file and URL) find it too,
     * below a title that matches as well. The description is never matched.
     */
    static int rank(String query, Item it) {
        String title = it.title().toLowerCase(Locale.ROOT);
        int byTitle = score(query, title);
        if (byTitle > Integer.MIN_VALUE) {
            if (title.equals(query)) {
                byTitle += 3000;
            } else if (title.startsWith(query)) {
                byTitle += 2000;
            } else if (title.contains(query)) {
                byTitle += 1000;
            }
        }
        int byTerms = score(query, it.terms());
        if (byTerms > Integer.MIN_VALUE) {
            byTerms -= 5; // the same hit in the title counts for more
        }
        return Math.max(byTitle, byTerms);
    }

    /**
     * Subsequence match: every query letter, in order. Consecutive letters and letters starting a word score more;
     * a miss is {@code Integer.MIN_VALUE}.
     */
    static int score(String query, String text) {
        int score = 0;
        int ti = 0;
        int run = 0;
        for (int qi = 0; qi < query.length(); qi++) {
            char c = query.charAt(qi);
            if (c == ' ') {
                continue;
            }
            int found = text.indexOf(c, ti);
            if (found < 0) {
                return Integer.MIN_VALUE;
            }
            boolean wordStart = found == 0 || !Character.isLetterOrDigit(text.charAt(found - 1));
            run = found == ti ? run + 1 : 0;
            score += 1 + run * 3 + (wordStart ? 6 : 0) - Math.min(found - ti, 10);
            ti = found + 1;
        }
        return score - text.length() / 20;
    }

    private void move(int delta) {
        int size = list.getItems().size();
        if (size == 0) {
            return;
        }
        int i = Math.floorMod(list.getSelectionModel().getSelectedIndex() + delta, size);
        if (Math.abs(delta) > 1) {
            i = Math.max(0, Math.min(size - 1, list.getSelectionModel().getSelectedIndex() + delta));
        }
        moveTo(i);
    }

    /**
     * Selects row {@code i} and tells a screen reader (ACC-08): the focus stays in the field, so the list announces
     * its focused item moved, and the row reads as its title, its kind and, when it can't run, why.
     */
    private void moveTo(int i) {
        if (i < 0 || i >= list.getItems().size()) {
            return;
        }
        list.getSelectionModel().select(i);
        list.getFocusModel().focus(i);
        list.scrollTo(Math.max(0, i - VISIBLE_ROWS / 2));
        list.notifyAccessibleAttributeChanged(javafx.scene.AccessibleAttribute.FOCUS_ITEM);
    }

    /** The index of the selected row: for the tests. */
    int selectedIndex() {
        return list.getSelectionModel().getSelectedIndex();
    }

    /** The titles listed, in order: for the tests. */
    List<String> titles() {
        return list.getItems().stream().map(r -> r.item().title()).toList();
    }

    /** What the empty list says: for the tests. */
    String placeholderText() {
        return placeholder.getText();
    }

    private void runSelected() {
        if (filterPending) {
            filterPending = false;
            filter(); // Enter typed before the queued rebuild ran: act on what the text matches now
        }
        Scored s = list.getSelectionModel().getSelectedItem();
        if (s == null || s.item().unavailable() != null) {
            return; // a greyed row stays: the line under the list says why it can't run
        }
        returnFocus = null; // the action decides where focus goes
        hide();
        s.item().action().run();
    }

    private static final class Row extends ListCell<Scored> {
        @Override
        protected void updateItem(Scored s, boolean empty) {
            super.updateItem(s, empty);
            if (empty || s == null) {
                setGraphic(null);
                setText(null);
                return;
            }
            Item it = s.item();
            var kind = new Label(it.kind());
            kind.getStyleClass().add("palette-kind");
            var title = new Label(it.title());
            title.getStyleClass().add("palette-title");
            var detail = new Label(it.detail());
            detail.getStyleClass().addAll(Styles.TEXT_MUTED, Styles.TEXT_SMALL);
            detail.setMinWidth(0);
            var spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            var shortcut = new Label(it.shortcut());
            shortcut.getStyleClass().add("kbd");
            shortcut.setVisible(!it.shortcut().isEmpty());
            var row = new HBox(8);
            row.setAlignment(Pos.CENTER_LEFT);
            row.getChildren().add(kind);
            if (it.method() != null) {
                row.getChildren().add(Methods.badge(it.method()));
            }
            row.getChildren().addAll(title, detail, spacer, shortcut);
            // PAL-02: a command that can't run now is listed, greyed; the line under the list says why.
            row.pseudoClassStateChanged(UNAVAILABLE, it.unavailable() != null);
            // ACC-01: the row reads as its title, its kind, its detail and its chord.
            var said = new StringBuilder(it.title()).append(", ").append(it.kind());
            if (!it.detail().isBlank()) {
                said.append(", ").append(it.detail());
            }
            if (it.unavailable() != null) {
                said.append(", ").append(tr("palette.unavailable", it.unavailable()));
            }
            if (!it.shortcut().isBlank()) {
                said.append(", ").append(it.shortcut());
            }
            row.setAccessibleText(said.toString());
            Cells.show(this, row);
        }
    }
}
