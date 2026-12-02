package app.arana.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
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

import static app.arana.i18n.Catalog.tr;

/**
 * About, after Pauta's About template: identity, update status, copyright, links (the Pauta edition and the
 * conformance among them), the environment block with Copy details, and one Close button that Enter and Esc both
 * press. Every link runs a command (KBD-01), so the palette reaches the same pages.
 */
final class AboutDialog {

    private final Dialog<Void> dialog = new Dialog<>();

    AboutDialog(Commands commands, String environment, Window owner, UpdateCoordinator updates) {
        Dialogs.styled(dialog, owner);
        dialog.setTitle(tr("about.title", AppInfo.NAME));

        var name = new Label(AppInfo.NAME);
        name.getStyleClass().addAll(Styles.TITLE_2, "about-name");
        var version = new Label(tr("about.version", AppInfo.VERSION));
        version.getStyleClass().add(Styles.TEXT_MUTED);
        var tagline = new Label(tr("about.tagline"));
        tagline.setWrapText(true);
        var identity = new VBox(2, name, version, tagline);
        // The about template's identity: the app icon at 72 px beside the name.
        var icon = new javafx.scene.image.ImageView();
        AppIcons.images().stream().filter(i -> i.getWidth() >= 128).findFirst().ifPresent(icon::setImage);
        icon.setFitWidth(72);
        icon.setFitHeight(72);
        icon.setSmooth(true);
        icon.getStyleClass().add("about-icon");
        var head = new javafx.scene.layout.HBox(14, icon, identity);
        head.setAlignment(Pos.CENTER_LEFT);

        // ABOUT-02: the update check's last answer, whatever it was, kept current while About is open; a newer
        // release links its page.
        var update = new Label(updates.summary());
        var getIt = link(commands, tr("about.download"), "help.releases");
        Runnable onUpdate = () -> {
            update.setText(updates.summary());
            update.getStyleClass().setAll("label", updateStyle(updates.state()));
            getIt.setVisible(updates.state() == UpdateCoordinator.State.AVAILABLE);
            getIt.setManaged(getIt.isVisible());
        };
        onUpdate.run();
        updates.addListener(onUpdate);
        dialog.setOnHidden(e -> updates.removeListener(onUpdate)); // a closed About leaves no listener (PERF-13)
        var updateRow = new javafx.scene.layout.HBox(8, update, getIt);
        updateRow.setAlignment(Pos.CENTER_LEFT);

        var copyright = new Label(AppInfo.COPYRIGHT);
        copyright.getStyleClass().add(Styles.TEXT_MUTED);

        // ABOUT-05, ABOUT-09: the edition, and the conformance as the helper computes it, never higher.
        Conformance conformance = PautaConformance.conformance();
        String edition = tr(
                conformance == Conformance.PARTIAL ? "about.pautaWorking" : "about.pautaBuilt", AppInfo.PAUTA_EDITION);
        var links = new VBox(
                2,
                link(commands, tr("about.license"), "help.license"),
                link(commands, tr("about.homepage"), "help.homepage"),
                link(commands, tr("about.source"), "help.releases"),
                link(commands, edition, "help.pautaRules"),
                link(commands, tr("about.conformance", tr("pauta.conformance." + conformance.key())), "help.pauta"));

        var env = new Label(environment);
        env.getStyleClass().addAll("mono", "about-env");
        env.setWrapText(true);
        var copy = new Button(tr("about.copyDetails"));
        copy.setOnAction(e -> {
            commands.run("help.copyDetails");
            copy.setText(tr("about.copied"));
        });

        var content = new VBox(14, head, updateRow, copyright, links, env, copy);
        content.setPadding(new Insets(6, 8, 2, 8));
        content.setPrefWidth(480);
        content.setAlignment(Pos.TOP_LEFT);
        dialog.getDialogPane().setContent(content);
        var closeType = new ButtonType(tr("button.close"), ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().add(closeType);
        if (dialog.getDialogPane().lookupButton(closeType) instanceof Button close) {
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

    /**
     * ABOUT-10: an available update stands out, bold in amber, a colour nothing else in About uses; up to date is
     * green, a failed check red, and the rest (never checked, checking) muted. The links keep the accent.
     */
    static String updateStyle(UpdateCoordinator.State state) {
        return switch (state) {
            case AVAILABLE -> "about-update-available";
            case UP_TO_DATE -> "about-update-current";
            case FAILED -> "about-update-failed";
            case NEVER, CHECKING -> "about-update-muted";
        };
    }
}
