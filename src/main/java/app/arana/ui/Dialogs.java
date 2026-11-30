package app.arana.ui;

import app.arana.run.Runner;

import atlantafx.base.theme.Styles;

import com.editora.http.HttpEnv;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import javafx.scene.control.Alert;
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

/** The few questions Arana asks. Each is answerable from the keyboard: Enter for the default, Esc to cancel. */
final class Dialogs {

    private Dialogs() {}

    static Runner.Answer trust(Window owner, String title, String header, String detail) {
        var allowOnce = new ButtonType("Allow once", ButtonBar.ButtonData.OK_DONE);
        var trustFolder = new ButtonType("Trust folder", ButtonBar.ButtonData.OTHER);
        var cancel = new ButtonType("Don't send", ButtonBar.ButtonData.CANCEL_CLOSE);
        var alert = new Alert(Alert.AlertType.WARNING, detail, allowOnce, trustFolder, cancel);
        alert.initOwner(owner);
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
        return trust(owner, "Run scripts?",
                "This file has JavaScript handlers or pre-request scripts.",
                "They run with Node.js on this computer.\n\nFolder: " + folder);
    }

    static boolean confirm(Window owner, String title, String text, String okLabel) {
        var ok = new ButtonType(okLabel, ButtonBar.ButtonData.OK_DONE);
        var alert = new Alert(Alert.AlertType.CONFIRMATION, text, ok, ButtonType.CANCEL);
        alert.initOwner(owner);
        alert.setTitle(title);
        alert.setHeaderText(null);
        return alert.showAndWait().filter(b -> b == ok).isPresent();
    }

    static Optional<String> ask(Window owner, String title, String label, String initial) {
        var d = new TextInputDialog(initial);
        d.initOwner(owner);
        d.setTitle(title);
        d.setHeaderText(null);
        d.setContentText(label);
        return d.showAndWait().map(String::strip).filter(s -> !s.isEmpty());
    }

    static void error(Window owner, String title, String text) {
        var alert = new Alert(Alert.AlertType.ERROR, text, ButtonType.OK);
        alert.initOwner(owner);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.showAndWait();
    }

    /**
     * Edits {@code http-client.env.json} and {@code http-client.private.env.json} in {@code dir} — the same files,
     * in the same folder, Editora reads. Saves only valid JSON; an empty private file is not created.
     */
    static boolean editEnvironments(Window owner, Path dir) {
        Path pub = dir.resolve(HttpEnv.PUBLIC_FILE);
        Path priv = dir.resolve(HttpEnv.PRIVATE_FILE);
        var pubArea = envArea(read(pub, """
                {
                  "dev": {
                    "base_url": "http://localhost:8080"
                  },
                  "prod": {
                    "base_url": "https://api.example.com"
                  }
                }
                """));
        var privArea = envArea(read(priv, ""));
        privArea.setPromptText("""
                {
                  "dev": { "token": "…" }
                }

                Secrets go here: keep this file out of version control.""");
        var tabs = new TabPane(
                new Tab(HttpEnv.PUBLIC_FILE, pubArea),
                new Tab(HttpEnv.PRIVATE_FILE + "  (secrets)", privArea));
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
        dialog.initOwner(owner);
        dialog.setTitle("Environments");
        dialog.setResizable(true);
        dialog.getDialogPane().setContent(box);
        var save = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().setAll(save, ButtonType.CANCEL);
        var mapper = new ObjectMapper();
        dialog.getDialogPane().lookupButton(save).addEventFilter(javafx.event.ActionEvent.ACTION, e -> {
            for (var area : List.of(pubArea, privArea)) {
                if (area.getText().isBlank()) {
                    continue;
                }
                try {
                    mapper.readTree(area.getText());
                } catch (IOException ex) {
                    error.setText((area == pubArea ? HttpEnv.PUBLIC_FILE : HttpEnv.PRIVATE_FILE) + ": " + ex.getMessage());
                    e.consume();
                    return;
                }
            }
        });
        if (dialog.showAndWait().filter(b -> b == save).isEmpty()) {
            return false;
        }
        try {
            write(pub, pubArea.getText());
            write(priv, privArea.getText());
            return true;
        } catch (IOException e) {
            error(owner, "Environments", "Could not save: " + e.getMessage());
            return false;
        }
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
