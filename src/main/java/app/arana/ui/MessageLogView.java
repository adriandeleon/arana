package app.arana.ui;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import atlantafx.base.theme.Styles;
import org.jspecify.annotations.Nullable;

import static app.arana.i18n.Catalog.tr;

/**
 * The Message Log (DIAG-01, MLOG-08): this session's echo messages, newest first, as an in-scene card just above the
 * status bar. The filter is focused on open and narrows the list as it is typed (FIND-03); Esc or a click outside
 * closes it; Copy copies the selected entries, or the listed ones; Clear empties the log.
 */
final class MessageLogView {

    static final double WIDTH = 773;
    static final double LIST_HEIGHT = 336;
    static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final MessageLog log;
    private final OverlayHost host;
    private final TextField filter = new TextField();
    private final ListView<MessageLog.Entry> list = new ListView<>();
    /** Says how many older messages the bounded log no longer holds (PERF-11). */
    private final Label cut = new Label();

    private final VBox card;

    MessageLogView(MessageLog log, OverlayHost host, Commands commands) {
        this.log = log;
        this.host = host;

        var title = new Label(tr("messageLog.title"));
        title.getStyleClass().addAll(Styles.TEXT_BOLD, "message-log-title");
        filter.setPromptText(tr("messageLog.filterPrompt"));
        filter.setAccessibleText(tr("messageLog.filterName"));
        filter.textProperty().addListener((obs, old, text) -> refresh());
        filter.setOnKeyPressed(e -> {
            if ((e.getCode() == KeyCode.DOWN || e.getCode() == KeyCode.ENTER)
                    && !list.getItems().isEmpty()) {
                list.requestFocus();
                list.getSelectionModel().selectFirst();
                e.consume();
            }
        });

        list.getStyleClass().addAll("message-log-list", Styles.DENSE);
        list.setAccessibleText(tr("messageLog.title"));
        Appearance.bind(list.prefHeightProperty(), LIST_HEIGHT); // follows the UI zoom (WIN-12)
        list.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        list.setPlaceholder(new Label(tr("messageLog.empty")));
        list.setCellFactory(v -> new EntryCell());
        list.setContextMenu(new ContextMenu(
                AppMenus.row(commands, "messageLog.copy", null),
                new SeparatorMenuItem(),
                AppMenus.row(commands, "messageLog.clear", null)));
        list.setOnKeyPressed(e -> {
            if (e.isShortcutDown() && e.getCode() == KeyCode.C) {
                commands.run("messageLog.copy");
                e.consume();
            }
        });

        var copy = new Button(tr("button.copy"));
        copy.getStyleClass().add(Styles.FLAT);
        copy.setOnAction(e -> commands.run("messageLog.copy"));
        Icons.command(copy, commands, "messageLog.copy");
        var clear = new Button(tr("button.clear"));
        clear.getStyleClass().add(Styles.FLAT);
        clear.setOnAction(e -> commands.run("messageLog.clear"));
        Icons.command(clear, commands, "messageLog.clear");
        cut.getStyleClass().addAll(Styles.TEXT_SMALL, Styles.TEXT_MUTED);
        var hint = new Label(tr("overlay.escToClose"));
        hint.getStyleClass().addAll(Styles.TEXT_SMALL, Styles.TEXT_MUTED);
        var spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        var footer = new HBox(6, copy, clear, cut, spacer, hint);
        footer.setAlignment(Pos.CENTER_LEFT);

        card = new VBox(8, title, filter, list, footer);
        card.getStyleClass().add("message-log");
        Appearance.bind(card.prefWidthProperty(), WIDTH);
        Appearance.bind(card.maxWidthProperty(), WIDTH);
        card.setMaxHeight(Region.USE_PREF_SIZE);
    }

    /** Opens the log above the status bar, marks its errors read and puts the focus in the filter. */
    void show() {
        log.markRead();
        filter.clear();
        refresh();
        host.show(card, Pos.BOTTOM_LEFT, new Insets(0, 0, 30, 8));
        filter.requestFocus();
    }

    boolean isShowing() {
        return card.getParent() != null;
    }

    /** What Copy copies: while the log is open, the selected entries or else the listed ones; closed, every one. */
    List<MessageLog.Entry> listed() {
        if (!isShowing()) {
            return log.entries();
        }
        List<MessageLog.Entry> selected = list.getSelectionModel().getSelectedItems();
        return List.copyOf(selected.isEmpty() ? list.getItems() : selected);
    }

    void refresh() {
        int dropped = log.dropped();
        cut.setText(dropped == 0 ? "" : tr("messageLog.cut", dropped));
        String query = filter.getText().toLowerCase(Locale.ROOT).strip();
        list.getItems()
                .setAll(log.entries().stream()
                        .filter(e -> query.isEmpty()
                                || e.text().toLowerCase(Locale.ROOT).contains(query))
                        .toList());
    }

    static String asText(List<MessageLog.Entry> entries) {
        return entries.stream()
                .map(e -> TIME.format(e.time()) + "  " + e.text())
                .collect(Collectors.joining("\n"));
    }

    ListView<MessageLog.Entry> list() {
        return list;
    }

    TextField filter() {
        return filter;
    }

    private static final class EntryCell extends ListCell<MessageLog.Entry> {
        @Override
        protected void updateItem(MessageLog.@Nullable Entry entry, boolean empty) {
            super.updateItem(entry, empty);
            if (empty || entry == null) {
                setGraphic(null);
                setText(null);
                return;
            }
            var time = new Label(TIME.format(entry.time()));
            time.getStyleClass().addAll("mono", Styles.TEXT_MUTED);
            var text = new Label(entry.text());
            text.setWrapText(true);
            text.getStyleClass().add(entry.severity().name().toLowerCase(Locale.ROOT));
            var row = new HBox(10, time, text);
            row.setAccessibleText(time.getText() + " " + entry.text()); // the row reads as its message (ACC-01)
            row.setAlignment(Pos.TOP_LEFT);
            setText(null);
            setGraphic(row);
        }
    }
}
