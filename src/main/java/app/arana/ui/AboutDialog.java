package app.arana.ui;

import app.arana.AppInfo;
import app.arana.PautaConformance;
import app.arana.PautaConformance.Conformance;

import atlantafx.base.theme.Styles;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

/**
 * About, after Pauta's About template: identity, update status, copyright, links (the Pauta edition and the
 * conformance among them), the environment block with Copy details, and one Close button that Enter and Esc both
 * press. Every link runs a command (KBD-01), so the palette reaches the same pages.
 */
final class AboutDialog {

    private final Dialog<Void> dialog = new Dialog<>();

    AboutDialog(Commands commands, String environment, Window owner) {
        dialog.initOwner(owner);
        dialog.setTitle("About " + AppInfo.NAME);

        var name = new Label(AppInfo.NAME);
        name.getStyleClass().addAll(Styles.TITLE_2, "about-name");
        var version = new Label("Version " + AppInfo.VERSION);
        version.getStyleClass().add(Styles.TEXT_MUTED);
        var tagline = new Label(AppInfo.TAGLINE);
        tagline.setWrapText(true);
        var head = new VBox(2, name, version, tagline);

        // ABOUT-04: no update check yet, so nothing claims "up to date".
        var update = new Label("Not checked for updates yet.");
        update.getStyleClass().add(Styles.TEXT_MUTED);

        var copyright = new Label(AppInfo.COPYRIGHT);
        copyright.getStyleClass().add(Styles.TEXT_MUTED);

        // ABOUT-05, ABOUT-09: the edition, and the conformance as the helper computes it, never higher.
        Conformance conformance = PautaConformance.conformance();
        String edition = (conformance == Conformance.PARTIAL ? "Working toward Pauta " : "Built to Pauta ")
                + AppInfo.PAUTA_EDITION;
        var links = new VBox(2,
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

        var content = new VBox(14, head, update, copyright, links, env, copy);
        content.setPadding(new Insets(6, 8, 2, 8));
        content.setPrefWidth(480);
        content.setAlignment(Pos.TOP_LEFT);
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        if (owner.getScene() != null) {
            dialog.getDialogPane().getStylesheets().addAll(owner.getScene().getStylesheets());
        }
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
