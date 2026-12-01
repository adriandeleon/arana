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
            @Nullable String unavailable) {

        /** An item that can always run, with no description of its own. */
        public Item(
                String kind, String title, String detail, String shortcut, @Nullable String method, Runnable action) {
            this(kind, title, detail, shortcut, method, action, null, null);
        }
    }

    public enum Mode {
        ALL("", "palette.prompt.all"),
        COMMANDS(">", "palette.prompt.commands"),
        REQUESTS("#", "palette.prompt.requests"),
        ENVIRONMENTS("@", "palette.prompt.environments"),
        HISTORY("%", "palette.prompt.history");

        final String prefix;
        final String prompt;

        Mode(String prefix, String prompt) {
            this.prefix = prefix;
            this.prompt = prompt;
        }
    }

    private final TextField search = new TextField();
    private final ListView<Scored> list = new ListView<>();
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
        Appearance.bind(list.fixedCellSizeProperty(), 36); // follows the UI zoom (WIN-12)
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
        var box = new VBox(search, list, about);
        box.getStyleClass().add("palette");
        Appearance.bind(box.maxWidthProperty(), 640); // follows the UI zoom (WIN-12)
        box.setMaxHeight(Region.USE_PREF_SIZE);
        StackPane.setAlignment(box, Pos.TOP_CENTER);
        StackPane.setMargin(box, new Insets(72, 0, 0, 0));
        getChildren().add(box);

        setOnMouseClicked(e -> {
            if (e.getTarget() == this) {
                hide();
            }
        });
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
                    move(8);
                    e.consume();
                }
                case PAGE_UP -> {
                    move(-8);
                    e.consume();
                }
                default -> {
                    if (e.isControlDown() && (e.getCode() == KeyCode.N || e.getCode() == KeyCode.J)) {
                        move(1);
                        e.consume();
                    } else if (e.isControlDown() && (e.getCode() == KeyCode.P || e.getCode() == KeyCode.K)) {
                        move(-1);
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

    public boolean isOpen() {
        return isVisible();
    }

    /** Opens the palette on {@code items} alone, with {@code prompt}: a choice a command asks for. */
    public void pick(String prompt, List<Item> items) {
        pools.clear();
        picking = List.copyOf(items);
        returnFocus = getScene() == null ? null : getScene().getFocusOwner();
        setManaged(true);
        setVisible(true);
        search.setPromptText(prompt);
        search.setAccessibleText(prompt); // the prompt goes once typing starts (ACC-01)
        search.setText("");
        requestFilter();
        search.requestFocus();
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
        search.setPromptText(tr(mode.prompt));
        search.setAccessibleText(tr(mode.prompt));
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
            int s = query.isEmpty()
                    ? -i
                    : score(query, (it.title() + " " + it.detail() + " " + it.kind()).toLowerCase(Locale.ROOT));
            if (s > Integer.MIN_VALUE) {
                scored.add(new Scored(it, s));
            }
        }
        if (!query.isEmpty()) {
            scored.sort(Comparator.comparingInt(Scored::score).reversed());
        }
        list.setItems(FXCollections.observableArrayList(scored.size() > 200 ? scored.subList(0, 200) : scored));
        list.setPrefHeight((Math.min(10, Math.max(1, list.getItems().size())) * 36 + 4)
                * Appearance.factor().get());
        if (!list.getItems().isEmpty()) {
            list.getSelectionModel().select(0);
            list.scrollTo(0);
        }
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
        list.getSelectionModel().select(i);
        list.scrollTo(Math.max(0, i - 4));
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
            setText(null);
            setGraphic(row);
        }
    }
}
