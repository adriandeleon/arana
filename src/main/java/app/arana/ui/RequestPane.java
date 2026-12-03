package app.arana.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.PasswordField;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.util.Duration;

import app.arana.doc.HttpDocument;
import app.arana.doc.RequestForm;
import app.arana.doc.RequestForm.Auth;
import app.arana.doc.RequestForm.AuthKind;
import app.arana.doc.RequestForm.Header;
import app.arana.doc.Sections;
import atlantafx.base.theme.Styles;
import com.editora.http.HttpLayout;
import org.jspecify.annotations.Nullable;
import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.material2.Material2MZ;

import static app.arana.i18n.Catalog.tr;

/**
 * The selected request as a form. Every edit is written straight back into the request's lines in the file
 * (see {@link RequestForm}), so the file is always what Editora would read; the Source tab shows those lines.
 */
public final class RequestPane extends VBox {

    public enum Section {
        PARAMS,
        HEADERS,
        BODY,
        AUTH,
        OPTIONS,
        SCRIPTS,
        SOURCE
    }

    /** The request's title: a double-click, or a screen reader's activation, renames it (ACC-02). */
    private final Label title = new Label() {
        @Override
        public void executeAccessibleAction(javafx.scene.AccessibleAction action, @Nullable Object... parameters) {
            if (action == javafx.scene.AccessibleAction.FIRE) {
                startRename();
            } else {
                super.executeAccessibleAction(action, parameters);
            }
        }
    };

    private final TextField titleEditor = new TextField();
    private final Label location = new Label();
    private final Label dirtyMark = new Label("●");
    private final StackPane titleSlot = new StackPane(title, titleEditor);

    private final ComboBox<String> method = new ComboBox<>();
    private final TextField url = new TextField();
    private final Button send = new Button(tr("request.sendButton"));

    private final KeyValueEditor params = new KeyValueEditor(tr("kv.name"), tr("kv.value"), false);
    private final KeyValueEditor headers = new KeyValueEditor("Header-Name", tr("kv.value"), true);

    /** The Content-Type rows of the Body tab: command id suffix, title, header value. */
    static final String[][] CONTENT_TYPES = {
        {"json", "JSON", "application/json"},
        {"form", "Form URL-encoded", "application/x-www-form-urlencoded"},
        {"multipart", "Multipart form", "multipart/form-data; boundary=WebAppBoundary"},
        {"xml", "XML", "application/xml"},
        {"text", "Plain text", "text/plain"},
    };

    /** How long typing pauses before an edit is written into the file (PERF-08, PERF-23). */
    static final Duration COMMIT_DELAY = Duration.millis(250);

    private final javafx.animation.PauseTransition commitTimer = new javafx.animation.PauseTransition(COMMIT_DELAY);
    /** Edits typed but not yet written into the file, by what they write ("form", "prelude"…), oldest first. */
    private final java.util.LinkedHashMap<String, Runnable> pending = new java.util.LinkedHashMap<>();

    private @Nullable Commands commands;
    private java.util.function.Consumer<String> onUndoable = s -> {};
    private String beforeRemove = "";
    private final TextArea body = new TextArea();
    // A GRAPHQL request's body, shown as two texts: the query, then its variables (RequestForm#graphQl).
    private final TextArea query = new TextArea();
    private final TextArea variables = new TextArea();
    /** The Body tab: the plain body, or the query over the variables for a GraphQL request. */
    private final StackPane bodySlot = new StackPane();

    private @Nullable Node plainBody;
    private @Nullable Node graphQlBody;
    private final ComboBox<AuthKind> authKind = new ComboBox<>();
    private final TextField authUser = new TextField();
    private final PasswordField authSecret = new PasswordField();
    private final TextField authToken = new TextField();
    private final TextField authRaw = new TextField();
    private final StackPane authFields = new StackPane();
    private final Map<String, CheckBox> flags = new LinkedHashMap<>();
    private final TextField timeout = new TextField();
    private final TextField connectTimeout = new TextField();
    private final TextField referenceName = new TextField();
    private final TextArea prelude = new TextArea();
    private final TextArea trailer = new TextArea();
    private final TextArea source = new TextArea();
    // FIND-01: a find bar over each text the request has, a row above it.
    private final FindBar bodyFind = new FindBar(FindBar.over(body), tr("find.target.body"));
    private final FindBar queryFind = new FindBar(FindBar.over(query), tr("find.target.query"));
    private final FindBar variablesFind = new FindBar(FindBar.over(variables), tr("find.target.variables"));
    private final FindBar preludeFind = new FindBar(FindBar.over(prelude), tr("find.target.prelude"));
    private final FindBar trailerFind = new FindBar(FindBar.over(trailer), tr("find.target.trailer"));
    private final FindBar sourceFind = new FindBar(FindBar.over(source), tr("find.target.source"));

    private final TabPane tabs = new TabPane();
    private final Map<Section, Tab> tabBySection = new LinkedHashMap<>();
    private final StackPane emptyState = new StackPane();
    private final VBox editor;

    private @Nullable HttpDocument doc;
    private int index = -1;
    private RequestForm form = new RequestForm();
    private boolean loading;
    private boolean writing;
    private final Runnable docListener = this::onDocChanged;

    private Runnable onSend = () -> {};
    private Runnable onTitleChanged = () -> {};

    public RequestPane() {
        getStyleClass().add("request-pane");

        // --- header: title, file, unsaved mark ------------------------------------------------------------
        title.getStyleClass().addAll(Styles.TITLE_4, "request-title");
        title.setAccessibleRole(javafx.scene.AccessibleRole.BUTTON);
        title.setAccessibleHelp(tr("command.request.rename"));
        titleEditor.getStyleClass().add("title-editor");
        titleEditor.setVisible(false);
        // Hidden, the editor takes no room: the header's width goes to the title and the file (INTL-04).
        titleEditor.managedProperty().bind(titleEditor.visibleProperty());
        titleSlot.setAlignment(Pos.CENTER_LEFT);
        location.getStyleClass().addAll(Styles.TEXT_MUTED, Styles.TEXT_SMALL, "mono");
        dirtyMark.getStyleClass().add("dirty-mark");
        dirtyMark.setTooltip(new Tooltip(tr("request.notSaved")));
        // INTL-04: the title and the file's path wrap in a narrow window rather than being cut.
        title.setWrapText(true);
        title.setMinWidth(0);
        location.setWrapText(true);
        location.setMinWidth(0);
        titleSlot.setMinWidth(0);
        dirtyMark.setMinWidth(Region.USE_PREF_SIZE);
        var header = new HBox(10, titleSlot, location, dirtyMark);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(12, 12, 0, 12));

        // --- URL bar ----------------------------------------------------------------------------------------
        method.getItems().setAll(Methods.ALL);
        method.setButtonCell(new MethodCell());
        method.setCellFactory(lv -> new MethodCell());
        method.getStyleClass().add("method-combo");
        url.setPromptText(tr("request.urlPrompt"));
        url.getStyleClass().addAll("mono", "url-field");
        url.setAccessibleText(tr("request.url")); // ACC-01: the prompt goes once there is a URL
        HBox.setHgrow(url, Priority.ALWAYS);
        send.getStyleClass().add(Styles.ACCENT);
        send.setGraphic(new FontIcon(Material2MZ.SEND));
        send.setOnAction(e -> onSend.run());
        url.setOnAction(e -> onSend.run());
        var urlBar = new HBox(6, method, url, send);
        urlBar.setAlignment(Pos.CENTER_LEFT);
        urlBar.setPadding(new Insets(10, 12, 6, 12));

        // --- tabs ---------------------------------------------------------------------------------------------
        // PERF-14: a tab's content is built when the tab is first selected, not with the window.
        addTab(Section.PARAMS, tr("tab.params"), () -> params);
        addTab(Section.HEADERS, tr("tab.headers"), () -> headers);
        addTab(Section.BODY, tr("tab.body"), this::buildBody);
        addTab(Section.AUTH, tr("tab.auth"), this::buildAuth);
        addTab(Section.OPTIONS, tr("tab.options"), this::buildOptions);
        addTab(Section.SCRIPTS, tr("tab.scripts"), this::buildScripts);
        addTab(Section.SOURCE, tr("tab.source"), this::buildSource);
        tabs.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> buildContent(n));
        buildContent(tabs.getSelectionModel().getSelectedItem());
        bodyFind.revealWith(() -> showTab(Section.BODY));
        queryFind.revealWith(() -> showTab(Section.BODY));
        variablesFind.revealWith(() -> showTab(Section.BODY));
        preludeFind.revealWith(() -> showTab(Section.SCRIPTS));
        trailerFind.revealWith(() -> showTab(Section.SCRIPTS));
        sourceFind.revealWith(() -> showTab(Section.SOURCE));
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.getStyleClass().add(Styles.DENSE);
        VBox.setVgrow(tabs, Priority.ALWAYS);
        tabs.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> {
            flushEdits();
            reloadPending = false; // this reload covers one queued in the same pass (PERF-06)
            reloadFromDoc();
        });
        commitTimer.setOnFinished(e -> flushEdits());

        editor = new VBox(header, urlBar, tabs);
        VBox.setVgrow(editor, Priority.ALWAYS);
        emptyState.getStyleClass().add("empty-state");
        getChildren().addAll(editor, emptyState);
        VBox.setVgrow(emptyState, Priority.ALWAYS);
        wire();
        show(null, -1);
    }

    public void setOnSend(Runnable r) {
        onSend = r;
    }

    public void setOnTitleChanged(Runnable r) {
        onTitleChanged = r;
    }

    public void setEmptyState(Node content) {
        emptyState.getChildren().setAll(content);
    }

    public @Nullable HttpDocument document() {
        return doc;
    }

    public int index() {
        return index;
    }

    // ------------------------------------------------------------------------------------------ for the tests

    /** The document shown; the tests drive edits through it. */
    HttpDocument shownDocument() {
        return java.util.Objects.requireNonNull(doc, "no request is shown");
    }

    /** Leaves the title field without renaming, as Esc does. */
    void cancelRenameForTest() {
        finishRename(false);
    }

    /** Puts the keyboard in the first header row, as Tab would. */
    void focusFirstHeader() {
        headers.focusFirst();
    }

    /** Fills the Auth tab as a user would: {@code kind} by name, {@code value} its token, or user:password. */
    void setAuthForTest(String kind, String value) {
        authKind.setValue(RequestForm.AuthKind.valueOf(kind.toUpperCase(java.util.Locale.ROOT)));
        switch (authKind.getValue()) {
            case BEARER -> authToken.setText(value);
            case BASIC, DIGEST -> {
                String[] parts = value.split(":", 2);
                authUser.setText(parts[0]);
                authSecret.setText(parts.length > 1 ? parts[1] : "");
            }
            case OTHER -> authRaw.setText(value);
            case NONE -> {}
        }
    }

    /** Types {@code q} into a GraphQL request's query and {@code v} into its variables, as a user would. */
    void setGraphQlForTest(String q, String v) {
        query.setText(q);
        variables.setText(v);
    }

    /** What the GraphQL texts hold: the query, then the variables. */
    List<String> graphQlTextsForTest() {
        return List.of(query.getText(), variables.getText());
    }

    /** Whether the Body tab shows the query over the variables (else the plain body). */
    boolean showsGraphQlBodyForTest() {
        return graphQlBody != null && bodySlot.getChildren().contains(graphQlBody);
    }

    /** Fills the Options tab's three fields as a user would. */
    void setOptionsForTest(String requestTimeout, String connectionTimeout, String name) {
        timeout.setText(requestTimeout);
        connectTimeout.setText(connectionTimeout);
        referenceName.setText(name);
    }

    public void setRunning(boolean running) {
        send.setText(running ? tr("button.cancel") : tr("request.sendButton"));
        send.setGraphic(new FontIcon(running ? Material2MZ.STOP : Material2MZ.SEND));
        send.getStyleClass().removeAll(Styles.ACCENT, Styles.DANGER);
        send.getStyleClass().add(running ? Styles.DANGER : Styles.ACCENT);
        nameSend(running);
    }

    /** Shows request {@code index} of {@code doc}, or the empty state for null. */
    public void show(@Nullable HttpDocument doc, int index) {
        flushEdits();
        if (this.doc != null) {
            this.doc.removeListener(docListener);
        }
        this.doc = doc;
        this.index = index;
        boolean has = doc != null && doc.request(index) != null;
        editor.setVisible(has);
        editor.setManaged(has);
        emptyState.setVisible(!has);
        emptyState.setManaged(!has);
        if (doc != null) {
            doc.addListener(docListener);
        }
        if (has) {
            reloadPending = false; // this reload covers a change queued in the same action (PERF-06)
            reloadFromDoc();
        }
    }

    // ----------------------------------------------------------------------------------------- focus & keys

    /**
     * The find bar Find opens here (FIND-04): the one whose text holds {@code focus}, else the first on the tab
     * showing. Null on a tab with no text to search (Params, Headers, Auth, Options).
     */
    @Nullable
    FindBar findBar(@Nullable Node focus) {
        Tab showing = tabs.getSelectionModel().getSelectedItem();
        List<FindBar> here = findBars().stream()
                .filter(b -> FindBar.within(b.text(), showing.getContent()))
                .toList();
        return here.stream().filter(b -> b.holds(focus)).findFirst().orElse(here.isEmpty() ? null : here.getFirst());
    }

    private void showTab(Section s) {
        tabs.getSelectionModel().select(tabBySection.get(s));
    }

    /** Every find bar the request has. */
    List<FindBar> findBars() {
        return List.of(bodyFind, queryFind, variablesFind, preludeFind, trailerFind, sourceFind);
    }

    FindBar sourceFind() {
        return sourceFind;
    }

    public void focusUrl() {
        url.requestFocus();
        url.selectAll();
    }

    public void select(Section s) {
        tabs.getSelectionModel().select(tabBySection.get(s));
        switch (s) {
            case PARAMS -> params.focusFirst();
            case HEADERS -> headers.focusFirst();
            case BODY -> (form.isGraphQl() ? query : body).requestFocus();
            case AUTH -> authKind.requestFocus();
            case OPTIONS -> flags.values().iterator().next().requestFocus();
            case SCRIPTS -> trailer.requestFocus();
            case SOURCE -> source.requestFocus();
        }
    }

    public void cycleMethod() {
        int i = Methods.COMMON.indexOf(form.method);
        setMethod(Methods.COMMON.get((i + 1) % Methods.COMMON.size()));
    }

    public void setMethod(String m) {
        if (!method.getItems().contains(m)) {
            method.getItems().add(m);
        }
        method.setValue(m);
    }

    public void startRename() {
        if (doc == null || doc.request(index) == null) {
            return;
        }
        titleEditor.setText(title.getText());
        title.setVisible(false);
        titleEditor.setVisible(true);
        titleEditor.requestFocus();
        titleEditor.selectAll();
    }

    private void finishRename(boolean commit) {
        if (!titleEditor.isVisible()) {
            return;
        }
        titleEditor.setVisible(false);
        title.setVisible(true);
        flushEdits();
        HttpLayout.Layout l = doc == null ? null : doc.request(index);
        if (commit
                && doc != null
                && l != null
                && !titleEditor.getText().isBlank()
                && !titleEditor.getText().equals(title.getText())) {
            Sections.rename(doc, l, titleEditor.getText());
            onTitleChanged.run();
        }
        url.requestFocus();
    }

    // ------------------------------------------------------------------------------------------- load / write

    private boolean reloadPending;

    private void onDocChanged() {
        if (!writing) {
            if (!reloadPending) {
                reloadPending = true;
                javafx.application.Platform.runLater(() -> {
                    if (reloadPending) {
                        reloadPending = false;
                        reloadFromDoc();
                    }
                });
            }
        } else {
            refreshChrome();
        }
    }

    /** Fills every field from the file. Skipped for the field being typed in (that is where the edit came from). */
    private void reloadFromDoc() {
        HttpLayout.Layout l = doc == null ? null : doc.request(index);
        if (doc == null || l == null || writing) {
            return;
        }
        loading = true;
        try {
            form = RequestForm.read(doc, l);
            setMethodQuietly(form.method);
            if (!url.getText().equals(form.url)) {
                url.setText(form.url);
            }
            params.setItems(paramRows());
            headers.setItems(form.headers);
            loadBody();
            loadAuth();
            for (var e : flags.entrySet()) {
                e.getValue().setSelected(Sections.directive(doc, l, e.getKey()).isPresent());
            }
            timeout.setText(Sections.directive(doc, l, "timeout").orElse(""));
            connectTimeout.setText(
                    Sections.directive(doc, l, "connection-timeout").orElse(""));
            referenceName.setText(Sections.directive(doc, l, "name").orElse(""));
            setIfChanged(prelude, Sections.prelude(doc, l));
            setIfChanged(trailer, Sections.trailer(doc, l));
            setIfChanged(source, Sections.source(doc, l));
        } finally {
            loading = false;
        }
        refreshChrome();
    }

    /**
     * Fills the body texts from the form and shows the plain body or, for a GraphQL request, the query over the
     * variables. Call with {@code loading} set.
     */
    private void loadBody() {
        setIfChanged(body, form.body);
        if (form.isGraphQl()) {
            RequestForm.GraphQlBody g = form.graphQl();
            setIfChanged(query, g.query());
            setIfChanged(variables, g.variables());
        }
        showBodyKind();
    }

    /** Puts the plain body or the GraphQL texts in the Body tab, for the request's method. */
    private void showBodyKind() {
        Node want = form.isGraphQl() ? graphQlBody : plainBody;
        if (want != null
                && (bodySlot.getChildren().size() != 1 || bodySlot.getChildren().getFirst() != want)) {
            bodySlot.getChildren().setAll(want);
        }
    }

    /** Whether the open request is a GraphQL request. */
    public boolean isGraphQl() {
        return form.isGraphQl();
    }

    private static void setIfChanged(TextArea area, String text) {
        if (!area.getText().equals(text)) {
            area.setText(text);
        }
    }

    private void setMethodQuietly(String m) {
        if (!method.getItems().contains(m)) {
            method.getItems().add(m);
        }
        method.setValue(m);
    }

    /** The tab of {@code section}: every section has one from the start. */
    private Tab tab(Section section) {
        return java.util.Objects.requireNonNull(tabBySection.get(section));
    }

    private void refreshChrome() {
        HttpLayout.Layout l = doc == null ? null : doc.request(index);
        if (doc == null || l == null) {
            return;
        }
        title.setText(Sections.title(l));
        location.setText(doc.fileName() + ":" + (l.requestLine() + 1));
        dirtyMark.setVisible(doc.isDirty());
        tab(Section.PARAMS).setText(counted(tr("tab.params"), form.params().size()));
        tab(Section.HEADERS).setText(counted(tr("tab.headers"), (int)
                form.headers.stream().filter(h -> h.enabled && !h.isBlank()).count()));
        String bodyTab = form.isGraphQl() ? tr("tab.query") : tr("tab.body");
        tab(Section.BODY).setText(form.body.isBlank() ? bodyTab : bodyTab + " •");
        AuthKind kind = form.auth().kind();
        tab(Section.AUTH).setText(kind == AuthKind.NONE ? tr("tab.auth") : tr("tab.auth") + " •");
        long options = flags.keySet().stream()
                        .filter(f -> Sections.directive(doc, l, f).isPresent())
                        .count()
                + (Sections.directive(doc, l, "timeout").isPresent() ? 1 : 0)
                + (Sections.directive(doc, l, "connection-timeout").isPresent() ? 1 : 0);
        tab(Section.OPTIONS).setText(counted(tr("tab.options"), (int) options));
        int scripts = l.request().preScripts().size() + (l.trailerStart() <= l.endLine() ? 1 : 0);
        tab(Section.SCRIPTS).setText(scripts == 0 ? tr("tab.scripts") : tr("tab.scripts") + " •");
    }

    private static String counted(String name, int n) {
        return n == 0 ? name : name + "  " + n;
    }

    /** Writes the param rows into the URL: the query string they make, the caret kept where it was. */
    private void urlFromParams() {
        List<RequestForm.Param> ps = new ArrayList<>();
        for (Header h : currentParamRows) {
            if (!h.isBlank()) {
                ps.add(new RequestForm.Param(h.name, h.value.isEmpty() ? null : h.value));
            }
        }
        form.setParams(ps);
        boolean was = loading;
        loading = true;
        try {
            int caret = url.getCaretPosition();
            url.setText(form.url);
            url.positionCaret(Math.min(caret, url.getLength()));
        } finally {
            loading = was;
        }
    }

    /** Writes the form over the request's lines when typing pauses. */
    private void commitForm() {
        if (loading || doc == null) {
            return;
        }
        schedule("form", () -> {
            HttpLayout.Layout l = current();
            if (doc != null && l != null) {
                form.hasTrailer = l.trailerStart() <= l.endLine();
                form.writeTo(doc, l);
            }
        });
    }

    /** Views of the form (the param and header rows) to rebuild when typing pauses, by name. */
    private final java.util.LinkedHashMap<String, Runnable> pendingViews = new java.util.LinkedHashMap<>();

    /** Queues a rebuild of part of the form's view for the pause, replacing one queued under the same {@code key}. */
    private void scheduleView(String key, Runnable rebuild) {
        pendingViews.remove(key);
        pendingViews.put(key, rebuild);
        commitTimer.playFromStart();
    }

    /** Queues {@code edit} (replacing one queued under the same {@code key}) and restarts the pause timer. */
    private void schedule(String key, Runnable edit) {
        pending.remove(key);
        pending.put(key, edit);
        commitTimer.playFromStart();
        dirtyMark.setVisible(true);
    }

    /**
     * Writes every queued edit into the file now. Everything that reads the file — Send, Save, a switch of request
     * or tab, a rename, quitting — calls this first, so it never reads a file behind what was typed.
     */
    public void flushEdits() {
        commitTimer.stop();
        if (!pendingViews.isEmpty()) {
            var views = new java.util.ArrayList<>(pendingViews.values());
            pendingViews.clear();
            boolean was = loading;
            loading = true;
            try {
                views.forEach(Runnable::run);
            } finally {
                loading = was;
            }
        }
        if (pending.isEmpty() || doc == null) {
            pending.clear();
            return;
        }
        var edits = new java.util.ArrayList<>(pending.values());
        pending.clear();
        write(() -> edits.forEach(Runnable::run));
    }

    private void write(Runnable edit) {
        writing = true;
        try {
            edit.run();
        } finally {
            writing = false;
        }
        refreshChrome();
        onTitleChanged.run();
    }

    private HttpLayout.@Nullable Layout current() {
        return doc == null ? null : doc.request(index);
    }

    // ------------------------------------------------------------------------------------------------- wiring

    private void wire() {
        // A removed row can be taken back (CONF-01): the file's text before and after it is recorded.
        for (var editor : List.of(headers, params)) {
            boolean isHeader = editor == headers;
            editor.setOnBeforeRemove(() -> {
                flushEdits();
                beforeRemove = doc == null ? "" : doc.text();
            });
            editor.setOnRemoved(h -> {
                if (doc == null) {
                    return;
                }
                flushEdits();
                String label = tr(isHeader ? "undo.removeHeader" : "undo.removeParam", h.name.strip())
                        .strip();
                doc.recordUndo(label, beforeRemove);
                onUndoable.accept(label);
            });
        }
        method.valueProperty().addListener((obs, o, n) -> {
            if (!loading && n != null && !n.equals(form.method)) {
                form.method = n;
                commitForm();
                loading = true;
                try {
                    loadBody(); // to or from GraphQL: the body is shown the other way
                } finally {
                    loading = false;
                }
            }
        });
        url.textProperty().addListener((obs, o, n) -> {
            if (loading) {
                return;
            }
            form.url = n;
            // The param rows follow the URL when typing pauses, not on every keystroke (PERF-06, PERF-08).
            scheduleView("params", () -> params.setItems(paramRows()));
            commitForm();
        });
        params.setOnChange(() -> {
            if (loading) {
                return;
            }
            // PERF-09: the URL is rebuilt from the rows when typing pauses, not on every keystroke in a param; a
            // send or a save flushes it first (flushEdits).
            scheduleView("url", this::urlFromParams);
            commitForm();
        });
        headers.setOnChange(() -> {
            if (!loading) {
                commitForm();
                loading = true;
                try {
                    loadAuth();
                } finally {
                    loading = false;
                }
            }
        });
        body.textProperty().addListener((obs, o, n) -> {
            if (!loading) {
                form.body = n;
                commitForm();
            }
        });
        for (TextArea part : List.of(query, variables)) {
            part.textProperty().addListener((obs, o, n) -> {
                if (!loading) {
                    form.setGraphQl(query.getText(), variables.getText());
                    commitForm();
                }
            });
        }

        titleEditor.setOnAction(e -> finishRename(true));
        titleEditor.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                finishRename(false);
                e.consume();
            }
        });
        titleEditor.focusedProperty().addListener((obs, o, f) -> {
            if (!f) {
                finishRename(true);
            }
        });
        title.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                startRename();
            }
        });
    }

    private List<Header> currentParamRows = new ArrayList<>();

    private List<Header> paramRows() {
        currentParamRows = new ArrayList<>();
        for (RequestForm.Param p : form.params()) {
            currentParamRows.add(new Header(true, p.key(), p.value() == null ? "" : p.value()));
        }
        return currentParamRows;
    }

    // ----------------------------------------------------------------------------------------------- body tab

    private Node buildBody() {
        body.getStyleClass().addAll("mono", "code-area");
        body.setAccessibleText(tr("request.body"));
        body.setPromptText(tr("request.bodyPrompt"));
        body.wrapTextProperty().bind(body.textProperty().isEmpty()); // INTL-04: the prompt wraps, code doesn't

        var type = contentType;
        type.getStyleClass().addAll(Styles.FLAT, Styles.SMALL);
        // Each row and button runs its command (KBD-01): the palette and the keys reach the same work. The rows are
        // built from the registry in setCommands, so each shows its command's chord (MENU-15).
        for (String[] t : CONTENT_TYPES) {
            var item = new MenuItem(tr("contentType." + t[0]) + "   " + t[2]);
            item.setOnAction(e -> run("request.contentType." + t[0]));
            type.getItems().add(item);
        }
        var format = formatJson;
        format.getStyleClass().addAll(Styles.FLAT, Styles.SMALL);
        format.setOnAction(e -> run("request.formatJson"));
        var file = bodyFromFile;
        file.getStyleClass().addAll(Styles.FLAT, Styles.SMALL);
        file.setOnAction(e -> run("request.bodyFromFile"));
        var spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        var hint = new Label(tr("request.bodyTip"));
        hint.getStyleClass().addAll(Styles.TEXT_MUTED, Styles.TEXT_SMALL);
        for (var b : List.of(type, format, file)) {
            b.setMinWidth(Region.USE_PREF_SIZE);
        }
        var bar = new HBox(4, type, format, file, spacer, hint);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(6, 8, 0, 8));
        VBox.setVgrow(body, Priority.ALWAYS);
        var box = new VBox(6, Wrapping.tipAtEndOrBelow(bar, hint), bodyFind, body); // INTL-04
        box.setPadding(new Insets(0, 8, 8, 8));
        plainBody = box;
        graphQlBody = buildGraphQlBody();
        showBodyKind();
        return bodySlot;
    }

    /** A GraphQL request's Body tab: the query over its variables (JSON), a divider between them. */
    private Node buildGraphQlBody() {
        query.getStyleClass().addAll("mono", "code-area");
        query.setAccessibleText(tr("request.query"));
        query.setPromptText(tr("request.queryPrompt"));
        query.wrapTextProperty().bind(query.textProperty().isEmpty()); // INTL-04: the prompt wraps, code doesn't
        variables.getStyleClass().addAll("mono", "code-area");
        variables.setAccessibleText(tr("request.variables"));
        variables.setPromptText(tr("request.variablesPrompt"));
        variables
                .wrapTextProperty()
                .bind(variables.textProperty().isEmpty()); // INTL-04: the prompt wraps, code doesn't

        var queryLabel = new Label(tr("request.queryLabel"));
        queryLabel.setLabelFor(query);
        queryLabel.getStyleClass().addAll(Styles.TEXT_MUTED, Styles.TEXT_SMALL);
        VBox.setVgrow(query, Priority.ALWAYS);
        var top = new VBox(6, queryLabel, queryFind, query);
        top.setPadding(new Insets(6, 8, 6, 8));

        var variablesLabel = new Label(tr("request.variablesLabel"));
        variablesLabel.setLabelFor(variables);
        variablesLabel.getStyleClass().addAll(Styles.TEXT_MUTED, Styles.TEXT_SMALL);
        var format = formatVariables;
        format.getStyleClass().addAll(Styles.FLAT, Styles.SMALL);
        format.setMinWidth(Region.USE_PREF_SIZE);
        format.setOnAction(e -> run("request.formatJson"));
        var spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        var bar = new HBox(4, variablesLabel, spacer, format);
        bar.setAlignment(Pos.CENTER_LEFT);
        VBox.setVgrow(variables, Priority.ALWAYS);
        var bottom = new VBox(6, bar, variablesFind, variables);
        bottom.setPadding(new Insets(6, 8, 8, 8));

        var split = new javafx.scene.control.SplitPane(top, bottom);
        split.setOrientation(javafx.geometry.Orientation.VERTICAL);
        split.setDividerPositions(0.65);
        return split;
    }

    /** The registry the toolbar buttons run their commands through (set by the window). */
    private final MenuButton contentType = new MenuButton(tr("menu.contentType"));

    private final Button formatJson = new Button(tr("request.formatJson"));
    private final Button formatVariables = new Button(tr("request.formatJson"));
    private final Button bodyFromFile = new Button(tr("request.bodyFromFile"));

    public void setCommands(Commands commands) {
        this.commands = commands;
        contentType.getItems().clear();
        for (String[] t : CONTENT_TYPES) {
            contentType
                    .getItems()
                    .add(AppMenus.row(
                            commands, "request.contentType." + t[0], tr("contentType." + t[0]) + "   " + t[2]));
        }
        Icons.command(formatJson, commands, "request.formatJson");
        Icons.command(formatVariables, commands, "request.formatJson");
        Icons.command(bodyFromFile, commands, "request.bodyFromFile");
        // Tooltips name the command and its chord from the registry, never typed in (TBAR-03).
        Icons.command(method, commands, "request.cycleMethod");
        nameSend(false);
        params.setNames(
                Icons.commandName(commands, "request.removeRow"),
                Icons.commandName(commands, "request.toggleRow"),
                Icons.commandName(commands, "request.tab.source"));
        headers.setNames(
                Icons.commandName(commands, "request.removeRow"),
                Icons.commandName(commands, "request.toggleRow"),
                Icons.commandName(commands, "request.tab.source"));
    }

    private void nameSend(boolean running) {
        if (commands != null) {
            Icons.command(send, commands, running ? "request.cancel" : "request.send");
        }
    }

    /** Called with a description ("Removed header Accept") when a step that can be undone was taken. */
    public void setOnUndoable(java.util.function.Consumer<String> onUndoable) {
        this.onUndoable = onUndoable;
    }

    private void run(String id) {
        if (commands != null) {
            commands.run(id);
        }
    }

    /**
     * Pretty-prints the body when it is JSON, or a GraphQL request's variables; the parsing runs off the FX thread
     * (PERF-01).
     */
    public void formatJson() {
        TextArea area = form.isGraphQl() ? variables : body;
        String text = area.getText();
        app.arana.run.Io.then(
                () -> Json.pretty(text),
                pretty -> {
                    if (area.getText().equals(text) && !pretty.equals(text)) {
                        area.setText(pretty);
                    }
                },
                e -> {});
    }

    /** Sets the Content-Type header to {@code value}. */
    public void setContentType(String value) {
        setHeader("Content-Type", value);
    }

    /** Whether a header or param row has the focus (the row commands act on it). */
    public boolean hasFocusedRow() {
        return headers.hasFocusedRow() || params.hasFocusedRow();
    }

    /** Removes the focused header or param row; it can be undone. */
    public void removeFocusedRow() {
        (headers.hasFocusedRow() ? headers : params).removeFocused();
    }

    /** Switches the focused header row on or off. */
    public void toggleFocusedRow() {
        headers.toggleFocused();
    }

    public void chooseBodyFile() {
        if (doc == null) {
            return;
        }
        var chooser = new FileChooser();
        chooser.setTitle(tr("command.request.bodyFromFile"));
        chooser.setInitialDirectory(doc.folder().toFile());
        var chosen = Choosers.open(chooser, getScene().getWindow());
        if (chosen == null) {
            return;
        }
        Path rel = doc.folder().relativize(chosen.toPath().toAbsolutePath().normalize());
        String ref = rel.startsWith("..")
                ? chosen.getAbsolutePath()
                : "./" + rel.toString().replace('\\', '/');
        body.setText("< " + ref);
    }

    private void setHeader(String name, String value) {
        Header existing = form.headers.stream()
                .filter(h -> h.enabled && h.name.equalsIgnoreCase(name))
                .findFirst()
                .orElse(null);
        if (existing != null) {
            existing.value = value;
        } else {
            form.headers.add(new Header(true, name, value));
        }
        commitForm();
        loading = true;
        try {
            headers.setItems(form.headers);
        } finally {
            loading = false;
        }
    }

    // ----------------------------------------------------------------------------------------------- auth tab

    private Node buildAuth() {
        authKind.getItems().setAll(AuthKind.values());
        authKind.setAccessibleText(tr("auth.name"));
        authKind.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(@Nullable AuthKind kind) {
                return kind == null ? "" : tr("auth.kind." + kind.name().toLowerCase(java.util.Locale.ROOT));
            }

            @Override
            public @Nullable AuthKind fromString(String text) {
                return null;
            }
        });
        authUser.setPromptText(tr("auth.userPrompt"));
        authSecret.setPromptText(tr("auth.passwordPrompt"));
        authToken.setPromptText(tr("auth.tokenPrompt"));
        authRaw.setPromptText(tr("auth.rawPrompt"));
        for (TextField f : List.of(authUser, authSecret, authToken, authRaw)) {
            f.getStyleClass().add("mono");
            f.textProperty().addListener((obs, o, n) -> writeAuth());
        }
        authKind.valueProperty().addListener((obs, o, n) -> {
            layoutAuthFields();
            writeAuth();
        });
        var note = new Label(tr("auth.note"));
        note.getStyleClass().addAll(Styles.TEXT_MUTED, Styles.TEXT_SMALL);
        var box = new VBox(12, authKind, authFields, note);
        box.setPadding(new Insets(12));
        authFields.setAlignment(Pos.TOP_LEFT);
        return box;
    }

    /** The kind the auth fields are laid out for: typing in a header row doesn't build them again (PERF-08). */
    private @Nullable AuthKind authLaidOut;

    private void layoutAuthFields() {
        AuthKind k = authKind.getValue();
        if (k == authLaidOut
                && (k == null || k == AuthKind.NONE || !authFields.getChildren().isEmpty())) {
            return;
        }
        authLaidOut = k;
        var grid = new GridPane(10, 8);
        grid.setMaxWidth(560);
        if (k == null || k == AuthKind.NONE) {
            authFields.getChildren().clear();
            return;
        }
        switch (k) {
            case BEARER -> grid.addRow(0, new Label(tr("auth.token")), authToken);
            case BASIC, DIGEST -> {
                grid.addRow(0, new Label(tr("auth.user")), authUser);
                grid.addRow(1, new Label(tr("auth.password")), authSecret);
            }
            case OTHER -> grid.addRow(0, new Label(tr("auth.value")), authRaw);
            default -> {}
        }
        grid.getChildren().stream()
                .filter(n -> n instanceof TextField)
                .forEach(n -> GridPane.setHgrow(n, Priority.ALWAYS));
        authFields.getChildren().setAll(grid);
    }

    private void loadAuth() {
        Auth a = form.auth();
        boolean was = loading;
        loading = true;
        try {
            authKind.setValue(a.kind());
            authUser.setText(a.user());
            authSecret.setText(a.kind() == AuthKind.BASIC || a.kind() == AuthKind.DIGEST ? a.secret() : "");
            authToken.setText(a.kind() == AuthKind.BEARER ? a.secret() : "");
            authRaw.setText(a.kind() == AuthKind.OTHER ? a.secret() : "");
            layoutAuthFields();
        } finally {
            loading = was;
        }
    }

    private void writeAuth() {
        if (loading || authKind.getValue() == null) {
            return;
        }
        AuthKind k = authKind.getValue();
        String secret = switch (k) {
            case BEARER -> authToken.getText();
            case BASIC, DIGEST -> authSecret.getText();
            case OTHER -> authRaw.getText();
            case NONE -> "";
        };
        form.setAuth(new Auth(k, authUser.getText(), secret));
        commitForm();
        scheduleView("headers", () -> headers.setItems(form.headers));
    }

    // -------------------------------------------------------------------------------------------- options tab

    private Node buildOptions() {
        var box = new VBox(10);
        box.setPadding(new Insets(12));
        String[][] labels = {
            {"no-redirect", tr("option.noRedirect"), "# @no-redirect"},
            {"no-cookie-jar", tr("option.noCookieJar"), "# @no-cookie-jar"},
            {"no-log", tr("option.noLog"), "# @no-log"},
            {"no-auto-encoding", tr("option.noAutoEncoding"), "# @no-auto-encoding"},
        };
        for (String[] l : labels) {
            var cb = new CheckBox(l[1]);
            var code = new Label(l[2]);
            code.getStyleClass().addAll("mono", Styles.TEXT_MUTED, Styles.TEXT_SMALL);
            flags.put(l[0], cb);
            cb.selectedProperty().addListener((obs, o, n) -> {
                HttpLayout.Layout lay = current();
                HttpDocument d = doc;
                if (!loading && d != null && lay != null) {
                    write(() -> Sections.setDirective(d, lay, l[0], n ? "" : null));
                }
            });
            var row = new HBox(10, cb, code);
            row.setAlignment(Pos.CENTER_LEFT);
            box.getChildren().add(row);
        }
        var grid = new GridPane(10, 8);
        grid.setPadding(new Insets(8, 0, 0, 0));
        timeout.setPromptText(tr("option.timeoutPrompt"));
        connectTimeout.setPromptText(tr("option.connectTimeoutPrompt"));
        referenceName.setPromptText(tr("option.namePrompt"));
        grid.addRow(0, labelFor(tr("option.timeout"), timeout), timeout, hint("# @timeout"));
        grid.addRow(
                1,
                labelFor(tr("option.connectTimeout"), connectTimeout),
                connectTimeout,
                hint("# @connection-timeout"));
        grid.addRow(2, labelFor(tr("option.name"), referenceName), referenceName, hint("# @name"));
        for (var f : List.of(timeout, connectTimeout, referenceName)) {
            f.getStyleClass().add("mono");
            GridPane.setHgrow(f, Priority.ALWAYS);
        }
        timeout.textProperty().addListener((obs, o, n) -> writeValueDirective("timeout", n));
        connectTimeout.textProperty().addListener((obs, o, n) -> writeValueDirective("connection-timeout", n));
        referenceName.textProperty().addListener((obs, o, n) -> writeValueDirective("name", n));
        var note = new Label(tr("option.note"));
        note.getStyleClass().addAll(Styles.TEXT_MUTED, Styles.TEXT_SMALL);
        note.setWrapText(true);
        box.getChildren().addAll(grid, note);
        box.setMaxWidth(720);
        return box;
    }

    private void writeValueDirective(String name, String typed) {
        HttpLayout.Layout l = current();
        if (loading || l == null) {
            return;
        }
        String value = typed == null || typed.isBlank() ? null : Sections.normalizeDuration(typed);
        if ("name".equals(name)) {
            value = typed == null || typed.isBlank() ? null : typed.strip();
        }
        String v = value;
        schedule("directive:" + name, () -> {
            HttpLayout.Layout now = current();
            if (doc != null && now != null) {
                Sections.setDirective(doc, now, name, v);
            }
        });
    }

    private static Label hint(String text) {
        var l = new Label(text);
        l.getStyleClass().addAll("mono", Styles.TEXT_MUTED, Styles.TEXT_SMALL);
        return l;
    }

    // -------------------------------------------------------------------------------------------- scripts tab

    private Node buildScripts() {
        prelude.getStyleClass().addAll("mono", "code-area");
        prelude.setAccessibleText(tr("scripts.before"));
        trailer.setAccessibleText(tr("scripts.after"));
        trailer.getStyleClass().addAll("mono", "code-area");
        prelude.setPromptText("""
                # @assert status == 200
                # @capture token = $.access_token
                @local = value
                < {% request.variables.set("ts", Date.now().toString()) %}""");
        trailer.setPromptText("""
                > {%
                  client.test("ok", () => client.assert(response.status === 200));
                  client.global.set("id", response.body.id);
                %}
                >> ./last-response.json""");
        prelude.textProperty().addListener((obs, o, n) -> {
            if (!loading && current() != null) {
                schedule("prelude", () -> {
                    HttpLayout.Layout l = current();
                    if (doc != null && l != null) {
                        Sections.setPrelude(doc, l, prelude.getText());
                    }
                });
            }
        });
        trailer.textProperty().addListener((obs, o, n) -> {
            if (!loading && current() != null) {
                schedule("trailer", () -> {
                    HttpLayout.Layout l = current();
                    if (doc != null && l != null) {
                        Sections.setTrailer(doc, l, trailer.getText());
                    }
                });
            }
        });
        var top = labelled(tr("scripts.beforeLabel"), preludeFind, prelude);
        var bottom = labelled(tr("scripts.afterLabel"), trailerFind, trailer);
        VBox.setVgrow(top, Priority.ALWAYS);
        VBox.setVgrow(bottom, Priority.ALWAYS);
        var box = new VBox(10, top, bottom);
        box.setPadding(new Insets(8));
        return box;
    }

    /** A label that names {@code control} for a screen reader (ACC-01). */
    private static Label labelFor(String text, javafx.scene.control.Control control) {
        var label = new Label(text);
        label.setLabelFor(control);
        return label;
    }

    private static VBox labelled(String text, FindBar find, TextArea area) {
        var l = new Label(text);
        l.getStyleClass().addAll(Styles.TEXT_MUTED, Styles.TEXT_SMALL);
        VBox.setVgrow(area, Priority.ALWAYS);
        return new VBox(4, l, find, area);
    }

    // --------------------------------------------------------------------------------------------- source tab

    private Node buildSource() {
        source.getStyleClass().addAll("mono", "code-area");
        source.setAccessibleText(tr("request.source"));
        source.textProperty().addListener((obs, o, n) -> {
            if (!loading && current() != null) {
                schedule("source", () -> {
                    HttpLayout.Layout l = current();
                    if (doc != null && l != null) {
                        Sections.setSource(doc, l, source.getText());
                    }
                });
            }
        });
        var l = new Label(tr("request.sourceNote"));
        l.getStyleClass().addAll(Styles.TEXT_MUTED, Styles.TEXT_SMALL);
        VBox.setVgrow(source, Priority.ALWAYS);
        var box = new VBox(4, l, sourceFind, source);
        box.setPadding(new Insets(8));
        return box;
    }

    /** Each tab's content, until it is first selected and built. */
    private final Map<Tab, java.util.function.Supplier<Node>> unbuilt = new java.util.HashMap<>();

    private void addTab(Section s, String name, java.util.function.Supplier<Node> content) {
        var t = new Tab(name);
        unbuilt.put(t, content);
        tabBySection.put(s, t);
        tabs.getTabs().add(t);
    }

    /** Builds {@code tab}'s content the first time it is shown (PERF-14). */
    private void buildContent(@Nullable Tab tab) {
        if (tab == null) {
            return;
        }
        var content = unbuilt.remove(tab);
        if (content != null) {
            tab.setContent(content.get());
        }
    }

    /** Whether {@code section}'s content has been built: the start-up test asks. */
    boolean built(Section section) {
        return !unbuilt.containsKey(tabBySection.get(section));
    }

    private static final class MethodCell extends ListCell<String> {
        @Override
        protected void updateItem(String item, boolean empty) {
            super.updateItem(item, empty);
            if (empty || item == null) {
                setText(null);
                setGraphic(null);
                return;
            }
            var badge = Methods.badge(item);
            badge.setText(item);
            Cells.show(this, badge);
        }
    }
}
