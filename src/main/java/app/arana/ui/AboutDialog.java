package app.arana.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import app.arana.AppInfo;
import app.arana.PautaConformance;
import app.arana.PautaConformance.Conformance;
import atlantafx.base.theme.Styles;

/**
 * About, after Pauta's About template: identity, update status, copyright, links (the Pauta edition and the
 * conformance among them), the environment block with Copy details, and one Close button that Enter and Esc both
 * press. Every link runs a command (KBD-01), so the palette reaches the same pages.
 */
final class AboutDialog {

    private final Dialog<Void> dialog = new Dialog<>();

    AboutDialog(Commands commands, String environment, Window owner, UpdateCoordinator updates) {
        Dialogs.styled(dialog, owner);
        dialog.setTitle("About " + AppInfo.NAME);

        var name = new Label(AppInfo.NAME);
        name.getStyleClass().addAll(Styles.TITLE_2, "about-name");
        var version = new Label("Version " + AppInfo.VERSION);
        version.getStyleClass().add(Styles.TEXT_MUTED);
        var tagline = new Label(AppInfo.TAGLINE);
        tagline.setWrapText(true);
        var head = new VBox(2, name, version, tagline);

        // ABOUT-02: the update check's last answer, whatever it was, kept current while About is open; a newer
        // release links its page.
        var update = new Label(updates.summary());
        update.getStyleClass().add(Styles.TEXT_MUTED);
        var getIt = link(commands, "Download page", "help.releases");
        getIt.setVisible(updates.state() == UpdateCoordinator.State.AVAILABLE);
        getIt.setManaged(getIt.isVisible());
        Runnable onUpdate = () -> {
            update.setText(updates.summary());
            getIt.setVisible(updates.state() == UpdateCoordinator.State.AVAILABLE);
            getIt.setManaged(getIt.isVisible());
        };
        updates.addListener(onUpdate);
        dialog.setOnHidden(e -> updates.removeListener(onUpdate)); // a closed About leaves no listener (PERF-13)
        var updateRow = new javafx.scene.layout.HBox(8, update, getIt);
        updateRow.setAlignment(Pos.CENTER_LEFT);

        var copyright = new Label(AppInfo.COPYRIGHT);
        copyright.getStyleClass().add(Styles.TEXT_MUTED);

        // ABOUT-05, ABOUT-09: the edition, and the conformance as the helper computes it, never higher.
        Conformance conformance = PautaConformance.conformance();
        String edition = (conformance == Conformance.PARTIAL ? "Working toward Pauta " : "Built to Pauta ")
                + AppInfo.PAUTA_EDITION;
        var links = new VBox(
                2,
                link(commands, "MIT License", "help.license"),
                link(commands, "Homepage", "help.homepage"),
                link(commands, "Source code and releases", "help.releases"),
                link(commands, edition, "help.pautaRules"),
                link(commands, "Pauta conformance: " + conformance.english(), "help.pauta"));

        var env = new Label(environment);
        env.getStyleClass().addAll("mono", "about-env");
        env.setWrapText(true);
        var copy = new Button("Copy details");
        copy.setOnAction(e -> {
            commands.run("help.copyDetails");
            copy.setText("Copied");
        });

        var content = new VBox(14, head, updateRow, copyright, links, env, copy);
        content.setPadding(new Insets(6, 8, 2, 8));
        content.setPrefWidth(480);
        content.setAlignment(Pos.TOP_LEFT);
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        if (dialog.getDialogPane().lookupButton(ButtonType.CLOSE) instanceof Button close) {
            close.setDefaultButton(true);
        }
    }

    static Hyperlink link(Commands commands, String text, String commandId) {
        var link = new Hyperlink(text);
        link.setOnAction(e -> commands.run(commandId));
        return link;
    }

    /** Shows the dialog, modal to its window, without blocking the caller. */
    void show() {
        dialog.show();
    }

    Dialog<Void> dialog() {
        return dialog;
    }
}
