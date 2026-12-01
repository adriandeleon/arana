package app.arana.ui;

import java.util.List;
import java.util.Map;
import java.util.StringJoiner;
import java.util.function.Consumer;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.stage.Window;

import app.arana.AppInfo;
import app.arana.PautaConformance;
import app.arana.PautaConformance.Conformance;
import app.arana.PautaConformance.Entry;
import app.arana.PautaConformance.Kind;
import atlantafx.base.theme.Styles;

/**
 * The Pauta window, after Pauta's template of that name: the edition, the conformance with what it means, a count
 * of exceptions by kind, and every exception. It reads {@code pauta.json} and {@link AppInfo} alone and takes the
 * conformance from {@link PautaConformance} (PWIN-03): no rule ID or conformance is written here.
 */
final class PautaWindow {

    private final Dialog<Void> dialog = new Dialog<>();
    private final List<Entry> exceptions;

    PautaWindow(Commands commands, Consumer<String> openUrl, Window owner) {
        this(commands, openUrl, owner, PautaConformance.exceptions());
    }

    PautaWindow(Commands commands, Consumer<String> openUrl, Window owner, List<Entry> all) {
        this.exceptions = PautaConformance.sorted(all);
        Conformance conformance = PautaConformance.of(all);
        Dialogs.styled(dialog, owner);
        dialog.setTitle("Pauta Conformance");
        dialog.setResizable(true);

        var edition = new Label("Pauta " + AppInfo.PAUTA_EDITION);
        edition.getStyleClass().addAll(Styles.TITLE_2, "about-name");
        var pill = new Label(conformance.english());
        pill.getStyleClass().addAll("pauta-pill", conformance.key());
        var meaning = new Label(meaning(conformance, all));
        meaning.setWrapText(true);
        var content = new VBox(12, new VBox(4, edition, new HBox(pill), meaning));

        String counts = counts(all);
        if (!counts.isEmpty()) {
            var c = new Label(counts);
            c.getStyleClass().add(Styles.TEXT_MUTED);
            content.getChildren().add(c);
        }
        var list = new VBox(2);
        fill(list, openUrl);
        var scroll = new ScrollPane(list);
        scroll.setFitToWidth(true);
        scroll.setPrefHeight(380);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        content.getChildren().add(scroll);

        var copy = new Button("Copy as text");
        copy.setOnAction(e -> {
            commands.run("help.copyPauta");
            copy.setText("Copied");
        });
        content.getChildren()
                .addAll(
                        new VBox(
                                2,
                                AboutDialog.link(
                                        commands, "Pauta " + AppInfo.PAUTA_EDITION + " rules", "help.pautaRules"),
                                AboutDialog.link(commands, "Conformance in the docs", "help.pautaDocs")),
                        copy);
        content.setPadding(new Insets(6, 8, 2, 8));
        content.setPrefWidth(720);
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        if (dialog.getDialogPane().lookupButton(ButtonType.CLOSE) instanceof Button close) {
            close.setDefaultButton(true);
        }
    }

    /** One header per kind present, then its rows (PWIN-05's order); one line when there are none (PWIN-08). */
    private void fill(VBox list, Consumer<String> openUrl) {
        if (exceptions.isEmpty()) {
            var none = new Label(none());
            none.setWrapText(true);
            list.getChildren().add(none);
            return;
        }
        Kind group = null;
        for (Entry entry : exceptions) {
            if (entry.kind() != group) {
                group = entry.kind();
                var header = new Label(kindName(group));
                header.getStyleClass().addAll(Styles.TEXT_BOLD, "pauta-group");
                list.getChildren().add(header);
            }
            list.getChildren().add(row(entry, openUrl));
        }
    }

    /** The rule's ID linked to its address in this edition (PWIN-04), its level, the reason and the entry's link. */
    private static Node row(Entry entry, Consumer<String> openUrl) {
        var id = new Hyperlink(entry.rule());
        id.getStyleClass().add("mono");
        id.setMinWidth(84);
        id.setOnAction(e -> openUrl.accept(entry.url()));
        var level = new Label(entry.level());
        level.getStyleClass().add(Styles.TEXT_MUTED);
        level.setMinWidth(60);
        var reason = new TextFlow(new Text(entry.reason()));
        reason.getStyleClass().add("pauta-reason");
        String target = entry.link();
        if (target != null) {
            var link = new Hyperlink(linkText(target));
            link.setOnAction(e -> openUrl.accept(target));
            reason.getChildren().addAll(new Text(" "), link);
        }
        HBox.setHgrow(reason, Priority.ALWAYS);
        var row = new HBox(8, id, level, reason);
        row.setAlignment(Pos.TOP_LEFT);
        return row;
    }

    static String linkText(String link) {
        String issue = PautaConformance.issueNumber(link);
        if (issue != null) {
            return issue;
        }
        String decision = PautaConformance.decisionNumber(link);
        return decision != null ? "Decision " + decision : "Details";
    }

    static String kindName(Kind kind) {
        return switch (kind) {
            case PENDING -> "Pending";
            case DEVIATION -> "Deviation";
            case APP_ONLY -> "For each app made from it";
            case NOT_APPLICABLE -> "Not applicable";
        };
    }

    static String none() {
        return "No exceptions: " + AppInfo.NAME + " meets every MUST and SHOULD of Pauta " + AppInfo.PAUTA_EDITION
                + ".";
    }

    /** What the conformance means for Arana, in one sentence. */
    static String meaning(Conformance conformance, List<Entry> exceptions) {
        return switch (conformance) {
            case COMPLETE -> AppInfo.NAME + " meets every MUST and SHOULD of this edition.";
            case CORE -> {
                long n = PautaConformance.pending(exceptions, "SHOULD");
                yield AppInfo.NAME + " meets every MUST of this edition; "
                        + (n == 1 ? "1 SHOULD is" : n + " SHOULDs are") + " pending.";
            }
            case PARTIAL -> {
                long n = PautaConformance.pending(exceptions, "MUST");
                yield AppInfo.NAME + " does not meet every MUST yet: " + (n == 1 ? "1 is" : n + " are") + " pending.";
            }
        };
    }

    /** "3 pending · 1 deviation · 1 not applicable"; a kind with none is left out. */
    static String counts(List<Entry> exceptions) {
        var line = new StringJoiner(" · ");
        for (Map.Entry<Kind, Integer> c : PautaConformance.counts(exceptions).entrySet()) {
            int n = c.getValue();
            line.add(
                    switch (c.getKey()) {
                        case PENDING -> n + " pending";
                        case DEVIATION -> n == 1 ? "1 deviation" : n + " deviations";
                        case APP_ONLY -> n + " for each app";
                        case NOT_APPLICABLE -> n + " not applicable";
                    });
        }
        return line.toString();
    }

    /** Copy as text (PWIN-06): the edition, the conformance and the list as Markdown, one line per exception. */
    static String markdown(List<Entry> all) {
        Conformance conformance = PautaConformance.of(all);
        var text = new StringBuilder("# Pauta ")
                .append(AppInfo.PAUTA_EDITION)
                .append(": ")
                .append(conformance.english())
                .append("\n\n")
                .append(meaning(conformance, all))
                .append('\n');
        if (all.isEmpty()) {
            text.append('\n').append(none()).append('\n');
        }
        Kind group = null;
        for (Entry entry : PautaConformance.sorted(all)) {
            if (entry.kind() != group) {
                group = entry.kind();
                text.append("\n## ").append(kindName(group)).append("\n\n");
            }
            text.append("- [")
                    .append(entry.rule())
                    .append("](")
                    .append(entry.url())
                    .append(") ")
                    .append(entry.level())
                    .append(": ")
                    .append(entry.reason());
            if (entry.link() != null) {
                text.append(" [")
                        .append(linkText(entry.link()))
                        .append("](")
                        .append(entry.link())
                        .append(')');
            }
            text.append('\n');
        }
        text.append('\n').append(AppInfo.pautaUrl()).append('\n');
        return text.toString();
    }

    /** Shows the window, modal to its owner, without blocking the caller. */
    void show() {
        dialog.show();
    }
}
