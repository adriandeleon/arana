package app.arana.ui;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import app.arana.DebugLog;
import app.arana.report.ProblemReport;
import app.arana.report.Redactor;
import app.arana.run.AppState;
import atlantafx.base.theme.Styles;

/**
 * Help → Report a Problem (DIAG-12): the redacted report (DIAG-11) in a field the user can read and edit, then copied
 * to the clipboard as edited and opened as a GitHub issue prefilled from {@code bug_report.yml}. Nothing is uploaded:
 * the user submits the issue.
 */
final class ReportProblemWindow {

    private final Dialog<ButtonType> dialog = new Dialog<>();
    private final TextArea report = new TextArea();
    private final Label environmentLabel = new Label();
    private final String environment;
    private final ButtonType submit = new ButtonType("Open GitHub Issue", ButtonBar.ButtonData.OK_DONE);
    private final Consumer<String> openUrl;
    private final BiConsumer<String, MessageLog.Severity> echo;

    ReportProblemWindow(
            AppState state,
            String environment,
            Window owner,
            Consumer<String> openUrl,
            BiConsumer<String, MessageLog.Severity> echo) {
        this(state, environment, owner, openUrl, echo, Redactor.forThisMachine());
    }

    ReportProblemWindow(
            AppState state,
            String environment,
            Window owner,
            Consumer<String> openUrl,
            BiConsumer<String, MessageLog.Severity> echo,
            Redactor redactor) {
        this.openUrl = openUrl;
        this.echo = echo;
        this.environment = redactor.redactIdentity(environment);
        report.setText(redactor.redact(ProblemReport.build(state, DebugLog.text())));
        report.setWrapText(true);
        report.setPrefRowCount(16);
        report.getStyleClass().add("mono");
        report.setAccessibleText("Problem report");

        var note = new Label("Home paths, user names, e-mail addresses, credentials and tokens have been taken out. "
                + "Read the report and edit anything else you don't want public: it is copied to your clipboard "
                + "and opened as a new GitHub issue, which you submit yourself.");
        note.setWrapText(true);
        environmentLabel.setText(this.environment);
        environmentLabel.getStyleClass().addAll("mono", Styles.TEXT_SMALL, Styles.TEXT_MUTED);
        environmentLabel.setWrapText(true);

        Dialogs.styled(dialog, owner);
        dialog.setTitle("Report a Problem");
        dialog.setResizable(true);
        var content = new VBox(10, note, environmentLabel, report);
        content.setPrefWidth(680);
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().getButtonTypes().addAll(submit, ButtonType.CANCEL);
        dialog.setResultConverter(button -> {
            if (button == submit) {
                submit();
            }
            return button;
        });
    }

    void show() {
        dialog.show();
        report.requestFocus();
    }

    /** Copies the report as edited and opens the prefilled issue. */
    void submit() {
        String text = report.getText();
        var content = new ClipboardContent();
        content.putString(environment + "\n\n" + text);
        Clipboard.getSystemClipboard().setContent(content);
        openUrl.accept(ProblemReport.issueUrl(environment, text));
        echo.accept(
                ProblemReport.fitsInUrl(environment, text)
                        ? "Opened the issue on GitHub; the report is also on your clipboard"
                        : "Opened the issue on GitHub: paste the report from your clipboard",
                MessageLog.Severity.INFO);
    }

    TextArea report() {
        return report;
    }

    Dialog<ButtonType> dialog() {
        return dialog;
    }

    ButtonType submitButton() {
        return submit;
    }
}
