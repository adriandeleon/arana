package app.arana.ui;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.Executor;

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.IndexRange;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;

import atlantafx.base.theme.Styles;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.model.StyleSpans;
import org.jspecify.annotations.Nullable;
import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.material2.Material2AL;

import static app.arana.i18n.Catalog.tr;

/**
 * A find bar over one text (Pauta's find bar template, after the app template's {@code ui/FindBar}): a row in the
 * window, never a popup (FIND-01). It searches as the query is typed, once typing pauses, and shows the count
 * (FIND-02); the search starts where the caret was when the bar opened (FIND-05); Enter steps to the next match and
 * Shift+Enter to the previous one, wrapping (FIND-06); Escape or Close drops a pending search, clears the matches and
 * gives the keyboard back to the text (FIND-07). Nothing found is the count "No matches" (FIND-10).
 *
 * <p>The search runs off the FX thread and only its latest request is applied (PERF-01, PERF-03); a query that grows
 * is narrowed from the matches it already has (PERF-08, {@link TextSearch}). When the text changes under an open bar
 * (a new response, an edit in the Source tab, a Debug Log refresh) the bar searches it again without moving the
 * caret.
 */
final class FindBar extends HBox {

    /** The style class every find bar carries; {@link #ownsKey} looks for it. */
    static final String STYLE = "find-bar";

    /** What a find bar searches: a plain text control, or the response body's code area. */
    interface Target {
        Node node();

        String text();

        void onTextChanged(Runnable listener);

        IndexRange selection();

        String selectedText();

        /** Selects {@code [start, end)} and scrolls it into view. */
        void select(int start, int end);

        void deselect();

        /** Marks the matches, the active one distinctly (FIND-05); a control that draws one selection does nothing. */
        default void paint(List<int[]> matches, int active) {}

        /** Takes the marks off again. */
        default void unpaint() {}

        /** The text was replaced, marks and all: there is nothing left to take off. */
        default void forget() {}
    }

    /** More matches than this are counted as "{@value}+". */
    static final int MAX_MATCHES = TextSearch.MAX_OCCURRENCES;

    /** Searches run here: one virtual thread each, interrupted when a newer one supersedes it. */
    private static final Executor SEARCHER =
            task -> Thread.ofVirtual().name("find-search").start(task);

    private final Target target;
    private final LatestOnly searches = new LatestOnly(SEARCHER, Platform::runLater);
    private final TextField query = new TextField();
    /** Pauta's two-letter option toggle; its tooltip and accessible name say what it means. */
    private final ToggleButton matchCase = new ToggleButton("Aa");

    private final Label count = new Label();
    private final Debounce searching = new Debounce(() -> refine(true));
    private final Debounce textChanged = new Debounce(() -> refine(false));

    /** The text and how many times it has changed: what a search and a narrowing are for. */
    private String text;

    private long textVersion;
    /** The matches of the last search applied, or null before the first. */
    private @Nullable TextSearch result;
    /** A step asked for while a search was running: true forward, false back, null none. */
    private @Nullable Boolean pendingStep;
    /** Where the selection started when the bar opened: a search starts there (FIND-05). */
    private int anchor;
    /** Brings the bar's text into view before it opens (selects its tab); nothing by default. */
    private Runnable reveal = () -> {};

    FindBar(Target target, String name) {
        super(6);
        this.target = target;
        this.text = target.text();
        target.onTextChanged(this::textChanged);
        getStyleClass().add(STYLE);
        setAlignment(Pos.CENTER_LEFT);
        query.setPromptText(tr("find.prompt"));
        query.setAccessibleText(tr("find.in", name)); // the prompt goes once typing starts (ACC-01)
        query.setPrefColumnCount(24);
        query.getStyleClass().add("find-field");
        matchCase.getStyleClass().addAll("find-toggle", Styles.SMALL);
        matchCase.setMinWidth(Region.USE_PREF_SIZE);
        Icons.name(matchCase, tr("find.matchCase"));
        query.setMinWidth(90); // the field gives way in a narrow pane, never the toggle or the count
        HBox.setHgrow(query, javafx.scene.layout.Priority.SOMETIMES);
        count.getStyleClass().addAll("find-count", Styles.TEXT_SMALL, Styles.TEXT_MUTED);
        count.setMinWidth(Region.USE_PREF_SIZE);
        // FIND-16: the three buttons leave the Tab order, since Shift+Enter, Enter and Escape in the field do the
        // same; Match case stays in it.
        Button previous = iconButton(Material2AL.KEYBOARD_ARROW_UP, tr("find.previous"));
        Button next = iconButton(Material2AL.KEYBOARD_ARROW_DOWN, tr("find.next"));
        Button close = iconButton(Material2AL.CLOSE, tr("find.close"));
        previous.setOnAction(e -> step(false));
        next.setOnAction(e -> step(true));
        close.setOnAction(e -> close());
        query.textProperty().addListener((o, was, now) -> searching.request());
        matchCase.selectedProperty().addListener((o, was, now) -> searching.request());
        query.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ENTER && !e.isShortcutDown() && !e.isAltDown()) {
                searching.flush();
                step(!e.isShiftDown());
                e.consume();
            } else if (e.getCode() == KeyCode.ESCAPE) {
                close();
                e.consume();
            }
        });
        var spacer = new Region();
        HBox.setHgrow(spacer, javafx.scene.layout.Priority.ALWAYS);
        getChildren().addAll(query, matchCase, count, previous, next, spacer, close);
        setVisible(false);
        setManaged(false);
    }

    /**
     * The text changed: an open bar searches it again, the caret staying where it is. A text control says so itself;
     * the response body's owner calls this when it replaces the body.
     */
    void textChanged() {
        target.forget();
        textVersion++;
        textStale = true;
        if (isOpen()) {
            textChanged.request();
        }
    }

    /** Whether {@link #text} is behind the target: read again only when a search needs it, not per keystroke. */
    private boolean textStale;

    /** The text to search, read from the target if it changed since. */
    private String searchText() {
        if (textStale) {
            text = target.text();
            textStale = false;
        }
        return text;
    }

    private static Button iconButton(Material2AL icon, String name) {
        var button = new Button(null, new FontIcon(icon));
        button.getStyleClass().addAll(Styles.BUTTON_ICON, Styles.FLAT, "find-bar-icon");
        button.setFocusTraversable(false);
        Icons.name(button, name);
        return button;
    }

    /**
     * Whether a key aimed at a find bar's field is the field's own: Enter, Shift+Enter and Escape there step and close
     * the bar, so the window's commands on those keys (Esc cancels a request) leave them alone.
     */
    static boolean ownsKey(KeyEvent e) {
        if (e.isShortcutDown() || e.isAltDown()) {
            return false;
        }
        if (e.getCode() != KeyCode.ENTER && e.getCode() != KeyCode.ESCAPE) {
            return false;
        }
        return e.getTarget() instanceof TextField field && inside(field) != null;
    }

    /** The find bar {@code node} is part of, or null. */
    static @Nullable FindBar inside(@Nullable Node node) {
        for (Node n = node; n != null; n = n.getParent()) {
            if (n instanceof FindBar bar) {
                return bar;
            }
        }
        return null;
    }

    /** What opening the bar first does to show its text: the pane selects the tab the text is on. */
    void revealWith(Runnable reveal) {
        this.reveal = reveal;
    }

    /** The text this bar searches. */
    Node text() {
        return target.node();
    }

    /** Whether {@code node} is this bar or the text it searches, or inside either. */
    boolean holds(@Nullable Node node) {
        return within(node, this) || within(node, target.node());
    }

    /**
     * The bar's command (FIND-04): opens the bar, or, run while it is open, steps to the next match with the focus
     * kept in the field.
     */
    void openOrNext() {
        reveal.run();
        if (isOpen()) {
            step(true);
            query.requestFocus();
        } else {
            open();
        }
    }

    /** Shows the bar, seeding the query with a one-line selection when there is one. */
    void open() {
        anchor = target.selection().getStart();
        String seed = target.selectedText();
        if (!seed.isBlank() && !seed.contains("\n")) {
            query.setText(seed);
        }
        setVisible(true);
        setManaged(true);
        refine(true);
        query.requestFocus();
        query.selectAll();
    }

    boolean isOpen() {
        return isVisible();
    }

    /** Closes the bar: the pending search is dropped, the marks go, and the text has the keyboard (FIND-07). */
    void close() {
        searching.cancel();
        textChanged.cancel();
        searches.cancel();
        pendingStep = null;
        setVisible(false);
        setManaged(false);
        target.unpaint();
        target.deselect();
        target.node().requestFocus();
    }

    TextField field() {
        return query;
    }

    ToggleButton matchCase() {
        return matchCase;
    }

    String countText() {
        return count.getText();
    }

    /** Whether a search is waiting for the typing pause or running: the tests wait on it. */
    boolean searching() {
        return searching.pending() || textChanged.pending() || searches.pending();
    }

    /**
     * Searches for the query as it is now: narrowed from the last search when the query only grew, on the FX thread
     * in O(matches); otherwise in the background, its result applied only if no later request superseded it.
     * {@code move} selects the match the search starts on; a search for changed text keeps the caret.
     */
    private void refine(boolean move) {
        if (!isOpen()) {
            return;
        }
        String needle = query.getText();
        boolean matchCaseNow = matchCase.isSelected();
        TextSearch last = result;
        TextSearch narrowed = last == null ? null : last.narrow(textVersion, needle, matchCaseNow);
        if (narrowed != null || needle.isEmpty()) {
            searches.cancel();
            found(narrowed != null ? narrowed : TextSearch.of(searchText(), textVersion, needle, matchCaseNow), move);
            return;
        }
        String searched = searchText();
        long version = textVersion;
        searches.submit(() -> TextSearch.of(searched, version, needle, matchCaseNow), s -> found(s, move));
    }

    /** Applies a search: the match at or after the anchor is what typing keeps in view. */
    private void found(TextSearch search, boolean move) {
        result = search;
        List<int[]> matches = search.matches();
        if (matches.isEmpty()) {
            show(search, -1);
        } else if (move) {
            select(search, firstAtOrAfter(matches, anchor));
        } else {
            show(search, indexOf(matches, target.selection()));
        }
        Boolean step = pendingStep;
        pendingStep = null;
        if (step != null) {
            step(step);
        }
    }

    private static int firstAtOrAfter(List<int[]> matches, int from) {
        for (int i = 0; i < matches.size(); i++) {
            if (matches.get(i)[0] >= from) {
                return i;
            }
        }
        return 0;
    }

    private static int indexOf(List<int[]> matches, IndexRange selection) {
        for (int i = 0; i < matches.size(); i++) {
            if (matches.get(i)[0] == selection.getStart() && matches.get(i)[1] == selection.getEnd()) {
                return i;
            }
        }
        return -1;
    }

    /** Whether the last search applied is for the text, the query and the case setting as they are now. */
    private boolean current(@Nullable TextSearch search) {
        return search != null
                && search.version() == textVersion
                && search.needle().equals(query.getText())
                && search.matchCase() == matchCase.isSelected();
    }

    /** The next match after the selection ({@code forward}) or the last one before it, wrapping around (FIND-06). */
    void step(boolean forward) {
        if (!isOpen()) {
            return;
        }
        TextSearch search = result;
        if (search == null || searches.pending() || !current(search)) {
            pendingStep = forward; // taken up when the search lands
            if (!searches.pending()) {
                refine(false);
            }
            return;
        }
        List<int[]> matches = search.matches();
        if (matches.isEmpty()) {
            show(search, -1);
            return;
        }
        int from = target.selection().getStart();
        int at = forward ? 0 : matches.size() - 1;
        if (forward) {
            for (int i = 0; i < matches.size(); i++) {
                if (matches.get(i)[0] > from) {
                    at = i;
                    break;
                }
            }
        } else {
            for (int i = matches.size() - 1; i >= 0; i--) {
                if (matches.get(i)[0] < from) {
                    at = i;
                    break;
                }
            }
        }
        select(search, at);
    }

    private void select(TextSearch search, int at) {
        int[] match = search.matches().get(at);
        target.select(match[0], match[1]);
        show(search, at);
    }

    private void show(TextSearch search, int at) {
        List<int[]> matches = search.matches();
        String total = search.capped() ? matches.size() + "+" : Integer.toString(matches.size());
        if (search.needle().isEmpty()) {
            count.setText("");
        } else if (matches.isEmpty()) {
            count.setText(tr("find.none"));
        } else if (at < 0) {
            count.setText(search.capped() ? tr("find.manyMatches", total) : tr("find.matches", matches.size()));
        } else {
            count.setText(tr("find.count", at + 1, total));
        }
        target.unpaint();
        if (!matches.isEmpty()) {
            target.paint(matches, at);
        }
    }

    // ------------------------------------------------------------------------------------------------- targets

    /** A text field or text area: it draws one selection, so the active match is all it shows (FIND-05). */
    static Target over(TextInputControl control) {
        return new Target() {
            @Override
            public Node node() {
                return control;
            }

            @Override
            public String text() {
                String t = control.getText();
                return t == null ? "" : t;
            }

            @Override
            public void onTextChanged(Runnable listener) {
                control.textProperty().addListener((o, was, now) -> listener.run());
            }

            @Override
            public IndexRange selection() {
                return control.getSelection();
            }

            @Override
            public String selectedText() {
                return control.getSelectedText();
            }

            @Override
            public void select(int start, int end) {
                control.selectRange(start, end);
            }

            @Override
            public void deselect() {
                control.deselect();
            }
        };
    }

    /** The response body: every match near the active one is marked, the active one distinctly (FIND-05). */
    static Target over(CodeArea area) {
        return new CodeAreaTarget(area);
    }

    /** Marks matches by adding a style class to the text's own spans, and takes exactly those marks off again. */
    private static final class CodeAreaTarget implements Target {

        /** How many matches around the active one are marked: a query that matches everywhere stays quick. */
        static final int PAINT_LIMIT = 300;

        static final String MATCH = "find-match";
        static final String CURRENT = "find-current";

        private final CodeArea area;
        /** The ranges marked now, to unmark. */
        private final List<int[]> painted = new ArrayList<>();

        CodeAreaTarget(CodeArea area) {
            this.area = area;
        }

        @Override
        public Node node() {
            return area;
        }

        @Override
        public String text() {
            return area.getText();
        }

        /**
         * Not listened for: a listener on the area's text would rebuild the whole text on every mark. The body is
         * read-only, and the response pane calls {@link FindBar#textChanged} when it replaces it.
         */
        @Override
        public void onTextChanged(Runnable listener) {}

        @Override
        public void forget() {
            painted.clear();
        }

        @Override
        public IndexRange selection() {
            return area.getSelection();
        }

        @Override
        public String selectedText() {
            return area.getSelectedText();
        }

        @Override
        public void select(int start, int end) {
            area.selectRange(start, end);
            area.requestFollowCaret();
        }

        @Override
        public void deselect() {
            area.deselect();
        }

        @Override
        public void paint(List<int[]> matches, int active) {
            int length = area.getLength();
            int centre = Math.max(active, 0);
            int from = Math.max(0, Math.min(centre - PAINT_LIMIT / 2, matches.size() - PAINT_LIMIT));
            int to = Math.min(matches.size(), from + PAINT_LIMIT);
            for (int i = from; i < to; i++) {
                int[] m = matches.get(i);
                if (m[1] > length) {
                    break;
                }
                restyle(m[0], m[1], i == active ? CURRENT : MATCH, true);
                painted.add(m);
            }
        }

        @Override
        public void unpaint() {
            int length = area.getLength();
            for (int[] m : painted) {
                if (m[1] <= length) {
                    restyle(m[0], m[1], null, false);
                }
            }
            painted.clear();
        }

        private void restyle(int start, int end, @Nullable String add, boolean adding) {
            StyleSpans<Collection<String>> spans = area.getStyleSpans(start, end);
            area.setStyleSpans(start, spans.mapStyles(style -> {
                List<String> out = new ArrayList<>(style.size() + 1);
                for (String s : style) {
                    if (!s.equals(MATCH) && !s.equals(CURRENT)) {
                        out.add(s);
                    }
                }
                if (adding && add != null) {
                    out.add(add);
                }
                return out;
            }));
        }
    }

    /** Whether {@code node} is {@code parent} or sits inside it. */
    static boolean within(@Nullable Node node, Node parent) {
        for (Node n = node; n != null; n = n.getParent()) {
            if (n == parent) {
                return true;
            }
        }
        return false;
    }
}
