package app.arana.ui;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextInputDialog;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import app.arana.run.Runner;
import atlantafx.base.theme.Styles;
import com.editora.http.HttpEnv;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * The few questions Arana asks. Each is answerable from the keyboard: Enter for the default, Esc to cancel. Every
 * dialog goes through {@link #styled}, which gives it its owner, the app stylesheet and one button order on every
 * OS, Cancel left of every action (WIN-11).
 */
final class Dialogs {

    /**
     * One {@code ButtonBar} order for every OS (WIN-11): help at the left, then Cancel ({@code C}) before every
     * action, so an unsaved-changes question reads Cancel, Save ({@code Y}), Don't Save ({@code N}) (CONF-05).
     * JavaFX's own default changes with the OS. The Pauta app template's order.
     */
    static final String BUTTON_ORDER = "L_HE+CUYNBXIAO_R";

    private Dialogs() {}

    /** Owner, app stylesheet and the one button order (WIN-11): every dialog is made through here. */
    static <T extends javafx.scene.control.Dialog<?>> T styled(
            T dialog, @org.jspecify.annotations.Nullable Window owner) {
        if (owner != null) {
            dialog.initOwner(owner);
            if (owner.getScene() != null) {
                dialog.getDialogPane().getStylesheets().addAll(owner.getScene().getStylesheets());
            }
        }
        if (dialog.getDialogPane().lookup(".button-bar") instanceof ButtonBar bar) {
            bar.setButtonOrder(BUTTON_ORDER);
        }
        return dialog;
    }

    static Runner.Answer trust(Window owner, String title, String header, String detail) {
        var allowOnce = new ButtonType("Allow once", ButtonBar.ButtonData.OK_DONE);
        var trustFolder = new ButtonType("Trust folder", ButtonBar.ButtonData.OTHER);
        var cancel = new ButtonType("Don't send", ButtonBar.ButtonData.CANCEL_CLOSE);
        var alert = new Alert(Alert.AlertType.WARNING, detail, allowOnce, trustFolder, cancel);
        styled(alert, owner);
        alert.setTitle(title);
        alert.setHeaderText(header);
        alert.getDialogPane().setMinWidth(560);
        Optional<ButtonType> r = alert.showAndWait();
        if (r.isEmpty() || r.get() == cancel) {
            return Runner.Answer.REFUSE;
        }
        return r.get() == trustFolder ? Runner.Answer.TRUST_FOLDER : Runner.Answer.ALLOW_ONCE;
    }

    static Runner.Answer secrets(Window owner, Path folder, List<String> reads, List<String> hosts) {
        var sb = new StringBuilder();
        if (!reads.isEmpty()) {
            sb.append("It reads:\n");
            reads.forEach(r -> sb.append("   • ").append(r).append('\n'));
        }
        if (!hosts.isEmpty()) {
            sb.append(sb.isEmpty() ? "" : "\n").append("and sends them to:\n");
            hosts.forEach(h -> sb.append("   • ").append(h).append('\n'));
        }
        sb.append("\nFolder: ").append(folder);
        return trust(owner, "Use secrets?", "This request uses secrets from your environment.", sb.toString());
    }

    static Runner.Answer scripts(Window owner, Path folder) {
        return trust(
                owner,
                "Run scripts?",
                "This file has JavaScript handlers or pre-request scripts.",
                "They run with Node.js on this computer.\n\nFolder: " + folder);
    }

    /**
     * The one question before a destructive action. The action button names the action in the {@code danger}
     * style; Cancel is the default button and has the focus when the dialog opens, so Enter keeps what the user
     * has (CONF-03, CONF-13). Escape and the close button answer Cancel. True only for the action button.
     */
    static boolean confirm(Window owner, String title, String text, String actionLabel) {
        var action = new ButtonType(actionLabel, ButtonBar.ButtonData.OK_DONE);
        var cancel = new ButtonType("Cancel", ButtonBar.ButtonData.CANCEL_CLOSE);
        var alert = new Alert(Alert.AlertType.CONFIRMATION, text, action, cancel);
        styled(alert, owner);
        alert.setTitle(title);
        alert.setHeaderText(null);
        Button act = (Button) alert.getDialogPane().lookupButton(action);
        act.getStyleClass().add(Styles.DANGER);
        act.setDefaultButton(false);
        ((Button) alert.getDialogPane().lookupButton(cancel)).setDefaultButton(true);
        return alert.showAndWait().filter(b -> b == action).isPresent();
    }

    /** What to do with unsaved edits to a file that also changed on disk, as the app quits. */
    enum Unsaved {
        SAVE,
        DISCARD,
        CANCEL
    }

    /**
     * Asks about {@code file}'s unsaved edits when the file also changed on disk: Save (the default, CONF-05)
     * writes Arana's version over the other one, Don't Save drops Arana's edits, Cancel stops the quit.
     */
    static Unsaved unsavedOnQuit(Window owner, String file) {
        var save = new ButtonType("Save mine", ButtonBar.ButtonData.YES);
        var discard = new ButtonType("Don't Save", ButtonBar.ButtonData.NO);
        var cancel = new ButtonType("Cancel", ButtonBar.ButtonData.CANCEL_CLOSE);
        var alert = new Alert(
                Alert.AlertType.WARNING,
                file + " has unsaved changes here, and it was also changed on disk by another program.\n"
                        + "Save mine replaces the other changes with yours.",
                save,
                discard,
                cancel);
        styled(alert, owner);
        alert.setTitle("Unsaved changes");
        alert.setHeaderText("Save your changes to " + file + "?");
        Button dont = (Button) alert.getDialogPane().lookupButton(discard);
        dont.getStyleClass().add(Styles.DANGER);
        dont.setDefaultButton(false);
        ((Button) alert.getDialogPane().lookupButton(save)).setDefaultButton(true);
        var answer = alert.showAndWait().orElse(cancel);
        return answer == save ? Unsaved.SAVE : answer == discard ? Unsaved.DISCARD : Unsaved.CANCEL;
    }

    static Optional<String> ask(Window owner, String title, String label, String initial) {
        var d = new TextInputDialog(initial);
        styled(d, owner);
        d.setTitle(title);
        d.setHeaderText(null);
        d.setContentText(label);
        return d.showAndWait().map(String::strip).filter(s -> !s.isEmpty());
    }

    static void error(Window owner, String title, String text) {
        var alert = new Alert(Alert.AlertType.ERROR, text, ButtonType.OK);
        styled(alert, owner);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.showAndWait();
    }

    /**
     * Edits {@code http-client.env.json} and {@code http-client.private.env.json} in {@code dir} — the same files,
     * in the same folder, Editora reads. Saves only valid JSON; an empty private file is not created.
     */
    /** The two env files of a folder, as text. */
    record EnvTexts(Path dir, String publicJson, String privateJson) {
        /** Reads them (an absent public file gets an example). Blocking: off the FX thread. */
        static EnvTexts read(Path dir) {
            return new EnvTexts(
                    dir,
                    Dialogs.read(dir.resolve(HttpEnv.PUBLIC_FILE), EXAMPLE),
                    Dialogs.read(dir.resolve(HttpEnv.PRIVATE_FILE), ""));
        }

        /** Writes them; an empty private file is not created. Blocking: off the FX thread. */
        void write() throws IOException {
            Dialogs.write(dir.resolve(HttpEnv.PUBLIC_FILE), publicJson);
            Dialogs.write(dir.resolve(HttpEnv.PRIVATE_FILE), privateJson);
        }

        /** The first file that is not JSON, with why; null when both are. Off the FX thread. */
        @org.jspecify.annotations.Nullable
        String problem() {
            var mapper = new ObjectMapper();
            for (String[] f : new String[][] {{HttpEnv.PUBLIC_FILE, publicJson}, {HttpEnv.PRIVATE_FILE, privateJson}}) {
                if (f[1].isBlank()) {
                    continue;
                }
                try {
                    mapper.readTree(f[1]);
                } catch (IOException ex) {
                    return f[0] + ": " + ex.getMessage();
                }
            }
            return null;
        }
    }

    private static final String EXAMPLE = """
            {
              "dev": {
                "base_url": "http://localhost:8080"
              },
              "prod": {
                "base_url": "https://api.example.com"
              }
            }
            """;

    /**
     * Edits {@code http-client.env.json} and {@code http-client.private.env.json} — the same files, in the same
     * folder, Editora reads. Returns the edited texts, checked to be JSON off the FX thread; the caller writes them.
     */
    static Optional<EnvTexts> editEnvironments(Window owner, EnvTexts current) {
        Path dir = current.dir();
        var pubArea = envArea(current.publicJson());
        var privArea = envArea(current.privateJson());
        privArea.setPromptText("""
                {
                  "dev": { "token": "…" }
                }

                Secrets go here: keep this file out of version control.""");
        var tabs = new TabPane(
                new Tab(HttpEnv.PUBLIC_FILE, pubArea), new Tab(HttpEnv.PRIVATE_FILE + "  (secrets)", privArea));
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.getStyleClass().add(Styles.DENSE);
        var note = new Label("Folder: " + dir + "\n\"$shared\" holds values every environment gets. "
                + "Values may use {{other}} variables.");
        note.getStyleClass().addAll(Styles.TEXT_MUTED, Styles.TEXT_SMALL);
        note.setWrapText(true);
        var error = new Label();
        error.getStyleClass().add(Styles.DANGER);
        VBox.setVgrow(tabs, Priority.ALWAYS);
        var box = new VBox(8, note, tabs, error);
        box.setPrefSize(720, 520);

        var dialog = new Dialog<ButtonType>();
        styled(dialog, owner);
        dialog.setTitle("Environments");
        dialog.setResizable(true);
        dialog.getDialogPane().setContent(box);
        var save = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().setAll(save, ButtonType.CANCEL);
        boolean[] checked = {false};
        var saveButton = dialog.getDialogPane().lookupButton(save);
        saveButton.addEventFilter(javafx.event.ActionEvent.ACTION, e -> {
            if (checked[0]) {
                return; // checked and fine: let the dialog close
            }
            e.consume();
            var edited = new EnvTexts(dir, pubArea.getText(), privArea.getText());
            saveButton.setDisable(true);
            error.setText("Checking…");
            app.arana.run.Io.then(
                    edited::problem,
                    problem -> {
                        saveButton.setDisable(false);
                        if (problem != null) {
                            error.setText(problem);
                        } else {
                            checked[0] = true;
                            ((Button) saveButton).fire();
                        }
                    },
                    ex -> {
                        saveButton.setDisable(false);
                        error.setText(String.valueOf(ex.getMessage()));
                    });
        });
        if (dialog.showAndWait().filter(b -> b == save).isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new EnvTexts(dir, pubArea.getText(), privArea.getText()));
    }

    private static TextArea envArea(String text) {
        var a = new TextArea(text);
        a.getStyleClass().addAll("mono", "code-area");
        return a;
    }

    private static String read(Path p, String fallback) {
        try {
            return Files.isRegularFile(p) ? Files.readString(p, StandardCharsets.UTF_8) : fallback;
        } catch (IOException e) {
            return fallback;
        }
    }

    private static void write(Path p, String text) throws IOException {
        if (text.isBlank() && !Files.exists(p)) {
            return;
        }
        Files.writeString(p, text.endsWith("\n") ? text : text + "\n", StandardCharsets.UTF_8);
    }
}
