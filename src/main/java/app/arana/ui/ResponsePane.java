package app.arana.ui;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.Consumer;

import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

import atlantafx.base.theme.Styles;
import com.editora.http.HttpClientService;
import com.editora.http.HttpExchange;
import com.editora.http.HttpResponseFormat;
import com.editora.http.HttpResult;
import com.editora.http.HttpTests;
import org.fxmisc.flowless.VirtualizedScrollPane;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.LineNumberFactory;
import org.jspecify.annotations.Nullable;
import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.material2.Material2AL;
import org.kordamp.ikonli.material2.Material2MZ;

import static app.arana.i18n.Catalog.tr;

/** The response of the selected request, a Run All list, a run in progress, or the keyboard cheat sheet. */
public final class ResponsePane extends StackPane {

    public enum Section {
        BODY,
        HEADERS,
        TESTS,
        REQUEST,
        NOTES
    }

    private static final int MAX_BODY_CHARS = 2_000_000;
    /** How much of a sent body the Request tab shows. */
    static final int MAX_REQUEST_CHARS = 200_000;

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final Label status = new Label();
    private final Label stats = new Label();
    private final Label when = new Label();
    private final Button copyCurl = iconButton(Material2AL.CONTENT_COPY, tr("command.response.copyCurl"));
    private final Button saveBody = iconButton(Material2MZ.SAVE_ALT, tr("command.response.saveBody"));
    private final CodeArea body = new CodeArea();
    private final VirtualizedScrollPane<CodeArea> bodyScroll = new VirtualizedScrollPane<>(body);
    private final TableView<HeaderRow> headers = new TableView<>();
    private final ListView<String> tests = new ListView<>();
    private final TextArea request = new TextArea();
    private final TextArea notes = new TextArea();
    private final TabPane tabs = new TabPane();
    /** The find bar over the body (FIND-01), a row above it. */
    private final FindBar bodyFind = new FindBar(FindBar.over(body), tr("find.target.response"));

    private final VBox bodyBox = new VBox(bodyFind, bodyScroll);
    private final Tab bodyTab = new Tab(tr("tab.body"), bodyBox);
    private final Tab headersTab = new Tab(tr("tab.headers"), headers);
    private final Tab testsTab = new Tab(tr("tab.tests"), tests);
    private final FindBar requestFind = new FindBar(FindBar.over(request), tr("find.target.sent"));
    private final FindBar notesFind = new FindBar(FindBar.over(notes), tr("find.target.notes"));
    private final Tab requestTab = new Tab(tr("tab.request"), findable(requestFind, request));
    private final Tab notesTab = new Tab(tr("tab.notes"), findable(notesFind, notes));
    private final VBox resultView;

    private final Label runningLabel = new Label();
    private final VBox runningView;

    private final ListView<HttpExchange> runAllList = new ListView<>();
    private final Label runAllTitle = new Label();
    private final VBox runAllView;

    private final StackPane emptyView = new StackPane();

    private @Nullable HttpExchange shown;
    private List<String> runAllTitles = List.of();
    /** Whether the selected tab was chosen for the user (Tests or Notes, after a failure), not by them. */
    private boolean autoSelected;

    public record HeaderRow(String name, String value) {
        public String getName() {
            return name;
        }

        public String getValue() {
            return value;
        }
    }

    public ResponsePane() {
        getStyleClass().add("response-pane");

        status.getStyleClass().add("status-pill");
        status.setMinWidth(Region.USE_PREF_SIZE);
        stats.getStyleClass().addAll(Styles.TEXT_MUTED, "mono");
        when.getStyleClass().addAll(Styles.TEXT_MUTED, Styles.TEXT_SMALL);
        // INTL-04: in a narrow window the line wraps rather than cuts: the stats break onto a second line, while the
        // pill, the time and the buttons keep their width.
        stats.setWrapText(true);
        stats.setMinWidth(0);
        stats.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(stats, Priority.ALWAYS);
        for (var keep : List.of(when, copyCurl, saveBody)) {
            keep.setMinWidth(Region.USE_PREF_SIZE);
        }
        var bar = new HBox(10, status, stats, when, copyCurl, saveBody);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(12, 12, 4, 12));

        request.setAccessibleText(tr("response.requestSent"));
        notes.setAccessibleText(tr("tab.notes"));
        headers.setAccessibleText(tr("response.headers"));
        tests.setAccessibleText(tr("response.tests"));
        for (TextArea a : List.of(request, notes)) {
            a.setEditable(false);
            a.getStyleClass().addAll("mono", "code-area");
        }
        body.setEditable(false);
        body.getStyleClass().addAll("mono", "response-body");
        setLineNumbers(true);
        notes.setWrapText(true);
        var nameCol = new TableColumn<HeaderRow, String>(tr("response.headerName"));
        nameCol.setCellValueFactory(new PropertyValueFactory<>("name"));
        nameCol.setPrefWidth(200);
        var valueCol = new TableColumn<HeaderRow, String>(tr("response.headerValue"));
        valueCol.setCellValueFactory(new PropertyValueFactory<>("value"));
        valueCol.prefWidthProperty()
                .bind(headers.widthProperty().subtract(nameCol.widthProperty()).subtract(4));
        headers.getColumns().setAll(List.of(nameCol, valueCol));
        headers.getStyleClass().addAll(Styles.DENSE, "mono");
        headers.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        tests.getStyleClass().add(Styles.DENSE);

        tabs.getTabs().setAll(bodyTab, headersTab, testsTab, requestTab, notesTab);
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.getStyleClass().add(Styles.DENSE);
        VBox.setVgrow(tabs, Priority.ALWAYS);
        VBox.setVgrow(bodyScroll, Priority.ALWAYS);
        bodyFind.revealWith(() -> tabs.getSelectionModel().select(bodyTab));
        requestFind.revealWith(() -> tabs.getSelectionModel().select(requestTab));
        notesFind.revealWith(() -> tabs.getSelectionModel().select(notesTab));
        resultView = new VBox(bar, tabs);

        var progress = new ProgressBar();
        progress.setMaxWidth(320);
        runningLabel.getStyleClass().add(Styles.TEXT_MUTED);
        var esc = new Label(tr("response.escToCancel"));
        esc.getStyleClass().add("kbd");
        runningView = new VBox(14, runningLabel, progress, esc);
        runningView.setAlignment(Pos.CENTER);

        runAllTitle.getStyleClass().add(Styles.TITLE_4);
        runAllTitle.setWrapText(true); // INTL-04
        runAllList.setCellFactory(lv -> new ExchangeCell());
        runAllList.getStyleClass().addAll(Styles.DENSE, "run-all-list");
        VBox.setVgrow(runAllList, Priority.ALWAYS);
        var back = new Label(tr("response.runAllHint"));
        back.setWrapText(true); // INTL-04
        back.getStyleClass().addAll(Styles.TEXT_MUTED, Styles.TEXT_SMALL);
        runAllView = new VBox(8, runAllTitle, back, runAllList);
        runAllView.setPadding(new Insets(12));

        emptyView.getStyleClass().add("empty-state");
        // PERF-14: the result, the running and the Run All views join the scene when they first show.
        for (Node view : List.of(resultView, runningView, runAllView)) {
            view.setVisible(false);
            view.setManaged(false);
        }
        getChildren().add(emptyView);
        showOnly(emptyView);
    }

    /** Names the buttons after the commands they run, chords read from the registry (TBAR-03). */
    public void setCommands(Commands commands) {
        Icons.command(copyCurl, commands, "response.copyCurl");
        Icons.command(saveBody, commands, "response.saveBody");
        saveHint = Icons.chord(commands, "response.saveBody");
    }

    /** The save command's chord, for the binary-body note. */
    private volatile String saveHint = "";

    public void setOnCopyCurl(Runnable r) {
        copyCurl.setOnAction(e -> r.run());
    }

    public void setOnSaveBody(Runnable r) {
        saveBody.setOnAction(e -> r.run());
    }

    public @Nullable HttpExchange shown() {
        return shown;
    }

    public void select(Section s) {
        tabs.getSelectionModel()
                .select(
                        switch (s) {
                            case BODY -> bodyTab;
                            case HEADERS -> headersTab;
                            case TESTS -> testsTab;
                            case REQUEST -> requestTab;
                            case NOTES -> notesTab;
                        });
        switch (s) {
            case BODY -> body.requestFocus();
            case HEADERS -> headers.requestFocus();
            case TESTS -> tests.requestFocus();
            case REQUEST -> request.requestFocus();
            case NOTES -> notes.requestFocus();
        }
    }

    /** Puts the keys in the response (ACC-06): Run All's list when it shows, else the open tab's content. */
    public void focusContent() {
        if (isShowingRunAll()) {
            runAllList.requestFocus();
            return;
        }
        var tab = tabs.getSelectionModel().getSelectedItem();
        javafx.scene.Node content = tab == null ? null : tab.getContent();
        if (shown != null && content != null) {
            content.requestFocus();
        } else {
            // No response yet: the pane itself holds the keys, so the next area is still one step away.
            setFocusTraversable(true);
            requestFocus();
        }
    }

    public void setWrap(boolean wrap) {
        body.setWrapText(wrap);
    }

    public void setLineNumbers(boolean on) {
        body.setParagraphGraphicFactory(on ? LineNumberFactory.get(body) : null);
    }

    private void setBody(String text, Highlight.Kind kind) {
        setBody(text, text.isEmpty() || kind == Highlight.Kind.PLAIN ? null : Highlight.spans(kind, text));
    }

    private void setBody(
            String text, org.fxmisc.richtext.model.@Nullable StyleSpans<java.util.Collection<String>> spans) {
        body.replaceText(text);
        if (spans != null && !text.isEmpty()) {
            body.setStyleSpans(0, spans);
        }
        body.moveTo(0);
        body.showParagraphAtTop(0);
        bodyFind.textChanged();
    }

    /** What the body view shows: its text, and the colours worked out for it. */
    private record Rendered(
            String text, org.fxmisc.richtext.model.@Nullable StyleSpans<java.util.Collection<String>> spans) {}

    /** Counts body renders, so a slow render of an older response never replaces a newer one (PERF-03). */
    private long renderGeneration;

    /** Formats and colours {@code r}'s body off the FX thread (PERF-01), then shows it if it is still the latest. */
    private void renderBody(HttpResult r) {
        long generation = ++renderGeneration;
        setBody("", (org.fxmisc.richtext.model.StyleSpans<java.util.Collection<String>>) null);
        app.arana.run.Io.then(
                () -> {
                    HttpResponseFormat.BodyView view = HttpResponseFormat.view(r, MAX_BODY_CHARS);
                    if (view.binary()) {
                        return new Rendered(
                                saveHint.isEmpty()
                                        ? tr(
                                                "response.binary",
                                                HttpResponseFormat.humanSize(r.sizeBytes()),
                                                r.contentType())
                                        : tr(
                                                "response.binaryChord",
                                                HttpResponseFormat.humanSize(r.sizeBytes()),
                                                r.contentType(),
                                                saveHint),
                                null);
                    }
                    String text = view.text()
                            + (view.clipped() ? "\n\n" + tr("response.cut", MAX_BODY_CHARS, view.totalChars()) : "");
                    Highlight.Kind kind = Highlight.kindOf(r.contentType(), view.text());
                    return new Rendered(
                            text, kind == Highlight.Kind.PLAIN || text.isEmpty() ? null : Highlight.spans(kind, text));
                },
                rendered -> {
                    if (generation == renderGeneration) {
                        setBody(rendered.text(), rendered.spans());
                    }
                },
                e -> {
                    if (generation == renderGeneration) {
                        setBody(tr("response.cannotShow", e.getMessage()), Highlight.Kind.PLAIN);
                    }
                });
    }

    public void showEmpty(Node content) {
        shown = null;
        emptyView.getChildren().setAll(content);
        showOnly(emptyView);
    }

    public void showRunning(String what) {
        runningLabel.setText(what);
        showOnly(runningView);
    }

    public void showRunAll(
            String fileName,
            List<HttpExchange> exchanges,
            List<String> titles,
            long millis,
            boolean takeFocus,
            Consumer<HttpExchange> open) {
        runAllTitles = titles;
        long failed = exchanges.stream().filter(ResponsePane::failed).count();
        runAllTitle.setText(
                failed == 0
                        ? tr("runAll.titlePassed", fileName, exchanges.size(), seconds(millis))
                        : tr("runAll.titleFailed", fileName, failed, exchanges.size(), seconds(millis)));
        runAllList.setItems(FXCollections.observableArrayList(exchanges));
        runAllList.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER && runAllList.getSelectionModel().getSelectedItem() != null) {
                open.accept(runAllList.getSelectionModel().getSelectedItem());
            }
        });
        runAllList.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2 && runAllList.getSelectionModel().getSelectedItem() != null) {
                open.accept(runAllList.getSelectionModel().getSelectedItem());
            }
        });
        showOnly(runAllView);
        runAllList.getSelectionModel().selectFirst();
        if (takeFocus) {
            runAllList.requestFocus();
        }
    }

    /** Whether a response is shown, so its body can be searched. */
    public boolean isShowingResult() {
        return resultView.isVisible();
    }

    /** A text with its find bar a row above it (FIND-01). */
    private static VBox findable(FindBar find, Node text) {
        VBox.setVgrow(text, Priority.ALWAYS);
        return new VBox(find, text);
    }

    /**
     * The find bar Find opens here (FIND-04): the one over the tab showing, or the body's from a tab with no text to
     * search (Headers, Tests).
     */
    FindBar findBar() {
        Tab showing = tabs.getSelectionModel().getSelectedItem();
        if (showing == requestTab) {
            return requestFind;
        }
        return showing == notesTab ? notesFind : bodyFind;
    }

    /** Every find bar the response has. */
    List<FindBar> findBars() {
        return List.of(bodyFind, requestFind, notesFind);
    }

    FindBar bodyFind() {
        return bodyFind;
    }

    /** Opens Run All's row {@code i}, as Enter on it would: for the tests. */
    void openRunAllRow(int i) {
        runAllList.getSelectionModel().select(i);
        runAllList.requestFocus();
        runAllList.fireEvent(new javafx.scene.input.KeyEvent(
                javafx.scene.input.KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
    }

    public boolean isShowingRunAll() {
        return runAllView.isVisible();
    }

    public void backToRunAll() {
        if (!runAllList.getItems().isEmpty()) {
            showOnly(runAllView);
            runAllList.requestFocus();
        }
    }

    public void showExchange(HttpExchange ex, @Nullable LocalTime at) {
        showExchange(ex, at, "");
    }

    /** {@code note} goes before the time ({@code "from history ·"}). */
    public void showExchange(HttpExchange ex, @Nullable LocalTime at, String note) {
        shown = ex;
        HttpResult r = ex.result();
        status.getStyleClass().removeAll("ok", "redirect", "client-error", "server-error", "failed");
        if (r.failed()) {
            status.setText(
                    HttpClientService.CANCELLED.equals(r.error()) ? tr("response.cancelled") : tr("response.error"));
            status.getStyleClass().add("failed");
        } else {
            status.setText(r.status() + " " + reason(r.status()));
            status.getStyleClass()
                    .add(
                            r.status() < 300
                                    ? "ok"
                                    : r.status() < 400
                                            ? "redirect"
                                            : r.status() < 500 ? "client-error" : "server-error");
        }
        // Each value keeps its unit when the line wraps (INTL-04): a no-break space joins them.
        stats.setText(r.elapsedMs() + "\u00a0ms  ·  "
                + HttpResponseFormat.humanSize(r.sizeBytes()).replace(' ', '\u00a0')
                + (r.protocol() == null || r.protocol().isBlank() ? "" : "  ·  " + r.protocol()));
        when.setText(at == null ? note : (note.isEmpty() ? "" : note + " ") + at.format(TIME));

        if (r.failed()) {
            renderGeneration++;
            setBody(String.valueOf(r.shownError()), Highlight.Kind.PLAIN);
        } else {
            renderBody(r);
        }

        headers.setItems(FXCollections.observableArrayList(
                r.headers().stream().map(h -> new HeaderRow(h[0], h[1])).toList()));
        headersTab.setText(
                r.headers().isEmpty()
                        ? tr("tab.headers")
                        : tr("tab.headers") + "  " + r.headers().size());

        HttpTests t = r.tests();
        var lines = FXCollections.<String>observableArrayList();
        if (t != null && !t.isEmpty()) {
            for (HttpTests.Test test : t.tests()) {
                lines.add((test.passed() ? "✓  " : "✗  ")
                        + test.name()
                        + (test.message() == null || test.message().isBlank() ? "" : "   — " + test.message()));
            }
            if (t.error() != null && !t.error().isBlank()) {
                lines.add("⚠  " + t.error());
            }
            t.log().forEach(l -> lines.add("   " + l));
            testsTab.setText(tr("tab.tests") + "  " + t.passed() + "/" + (t.passed() + t.failed()));
        } else {
            lines.add(tr("response.noTests"));
            testsTab.setText(tr("tab.tests"));
        }
        tests.setItems(lines);

        var sent = new StringBuilder(ex.method()).append(' ').append(ex.url()).append('\n');
        ex.headers().forEach(h -> sent.append(h[0]).append(": ").append(h[1]).append('\n'));
        String body = ex.requestBody();
        if (body != null && !body.isEmpty()) {
            // A body sent from a file can be any size: the view shows its first part (PERF-12).
            if (body.length() > MAX_REQUEST_CHARS) {
                sent.append('\n')
                        .append(body, 0, MAX_REQUEST_CHARS)
                        .append("\n\n")
                        .append(tr("response.sentCut", MAX_REQUEST_CHARS, body.length()));
            } else {
                sent.append('\n').append(body);
            }
        }
        request.setText(sent.toString());

        var n = new StringBuilder();
        if (r.failed()) {
            n.append(r.shownError()).append("\n\n");
        }
        r.warnings().forEach(w -> n.append("⚠ ").append(w).append('\n'));
        if (r.written() != null) {
            r.written().forEach(w -> n.append(tr("response.saved", w)).append('\n'));
        }
        if (r.truncated()) {
            n.append(tr("response.truncated")).append('\n');
        }
        notes.setText(n.isEmpty() ? tr("response.nothingToNote") : n.toString());
        notesTab.setText(
                r.warnings().isEmpty() && !r.failed()
                        ? tr("tab.notes")
                        : tr("tab.notes") + "  " + Math.max(1, r.warnings().size()));

        showOnly(resultView);
        boolean testFailed = t != null && t.hasFailures();
        if (testFailed) {
            tabs.getSelectionModel().select(testsTab); // as Editora does: jump to Tests only when one failed
        } else if (r.failed()) {
            tabs.getSelectionModel().select(notesTab);
        } else if (autoSelected) {
            tabs.getSelectionModel().select(bodyTab); // undo a jump made for an earlier failure
        }
        autoSelected = testFailed || r.failed();
    }

    private void showOnly(Node view) {
        if (!getChildren().contains(view)) {
            getChildren().add(view); // first shown: built into the scene now (PERF-14)
        }
        for (Node n : getChildren()) {
            n.setVisible(n == view);
            n.setManaged(n == view);
        }
    }

    static boolean failed(HttpExchange ex) {
        HttpResult r = ex.result();
        return r.failed() || (r.tests() != null && r.tests().hasFailures());
    }

    private static String seconds(long millis) {
        return millis < 1000 ? millis + " ms" : String.format("%.1f s", millis / 1000.0);
    }

    private static Button iconButton(org.kordamp.ikonli.Ikon icon, String tip) {
        var b = new Button(null, new FontIcon(icon));
        b.getStyleClass().addAll(Styles.BUTTON_ICON, Styles.FLAT);
        Icons.name(b, tip);
        b.setFocusTraversable(false);
        return b;
    }

    static String reason(int status) {
        return switch (status) {
            case 200 -> "OK";
            case 201 -> "Created";
            case 202 -> "Accepted";
            case 204 -> "No Content";
            case 301 -> "Moved Permanently";
            case 302 -> "Found";
            case 304 -> "Not Modified";
            case 307 -> "Temporary Redirect";
            case 308 -> "Permanent Redirect";
            case 400 -> "Bad Request";
            case 401 -> "Unauthorized";
            case 403 -> "Forbidden";
            case 404 -> "Not Found";
            case 405 -> "Method Not Allowed";
            case 409 -> "Conflict";
            case 415 -> "Unsupported Media Type";
            case 422 -> "Unprocessable Content";
            case 429 -> "Too Many Requests";
            case 500 -> "Internal Server Error";
            case 502 -> "Bad Gateway";
            case 503 -> "Service Unavailable";
            case 504 -> "Gateway Timeout";
            default -> "";
        };
    }

    private final class ExchangeCell extends ListCell<HttpExchange> {
        /**
         * INTL-04: the row is as wide as the list and its title and address wrap, so it grows taller rather than
         * wider; the list never scrolls sideways and nothing is cut.
         */
        ExchangeCell() {
            setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            setPrefWidth(0);
        }

        /** As tall as the wrapped row: the dense list's fixed cell size would cut its second line. */
        @Override
        protected double computePrefHeight(double width) {
            double pref = super.computePrefHeight(width);
            Node graphic = getGraphic();
            if (graphic == null || width <= 0) {
                return pref;
            }
            double room = width - snappedLeftInset() - snappedRightInset();
            return Math.max(pref, snappedTopInset() + graphic.prefHeight(room) + snappedBottomInset());
        }

        @Override
        protected void updateItem(HttpExchange ex, boolean empty) {
            super.updateItem(ex, empty);
            if (empty || ex == null) {
                setGraphic(null);
                setText(null);
                return;
            }
            HttpResult r = ex.result();
            var mark = new Label(failed(ex) ? "✗" : "✓");
            mark.getStyleClass().add(failed(ex) ? Styles.DANGER : Styles.SUCCESS);
            var code = new Label(r.failed() ? "ERR" : String.valueOf(r.status()));
            code.getStyleClass().add("mono");
            int i = getIndex();
            // The title and the address are one paragraph: one line when there is room, wrapped when not (INTL-04).
            var name = new Text(i >= 0 && i < runAllTitles.size() ? runAllTitles.get(i) : ex.label());
            name.getStyleClass().add("run-all-name");
            var path = new Text(ex.method() + " " + ex.url());
            path.getStyleClass().add("run-all-address");
            var what = new TextFlow(name, new Text("   "), path);
            what.getStyleClass().add("run-all-what");
            what.setMinWidth(0);
            what.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(what, Priority.ALWAYS);
            HttpTests t = r.tests();
            var tl = new Label(t == null || t.isEmpty() ? "" : tr("runAll.tests", t.passed(), t.passed() + t.failed()));
            tl.getStyleClass().addAll(Styles.TEXT_MUTED, Styles.TEXT_SMALL);
            var ms = new Label(r.elapsedMs() + " ms");
            ms.getStyleClass().addAll(Styles.TEXT_MUTED, Styles.TEXT_SMALL, "mono");
            for (var keep : List.of(mark, code, tl, ms)) {
                keep.setMinWidth(Region.USE_PREF_SIZE);
            }
            var row = new HBox(10, mark, code, what, tl, ms);
            row.setAlignment(Pos.CENTER_LEFT);
            Cells.show(this, row);
        }
    }
}
