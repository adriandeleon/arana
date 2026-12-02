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
import org.jspecify.annotations.Nullable;

import static app.arana.i18n.Catalog.tr;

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
        if (dialog.getDialogPane().getScene() != null
                && dialog.getDialogPane().getScene().getWindow() instanceof javafx.stage.Stage window) {
            AppIcons.apply(window);
        }
        return dialog;
    }

    static Runner.Answer trust(Window owner, String title, String header, String detail) {
        var allowOnce = new ButtonType(tr("trust.allowOnce"), ButtonBar.ButtonData.OK_DONE);
        var trustFolder = new ButtonType(tr("trust.trustFolder"), ButtonBar.ButtonData.OTHER);
        var cancel = new ButtonType(tr("trust.dontSend"), ButtonBar.ButtonData.CANCEL_CLOSE);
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
            sb.append(tr("secrets.reads")).append('\n');
            reads.forEach(r -> sb.append("   • ").append(r).append('\n'));
        }
        if (!hosts.isEmpty()) {
            sb.append(sb.isEmpty() ? "" : "\n").append(tr("secrets.sends")).append('\n');
            hosts.forEach(h -> sb.append("   • ").append(h).append('\n'));
        }
        sb.append('\n').append(tr("secrets.folder", folder));
        return trust(owner, tr("secrets.title"), tr("secrets.header"), sb.toString());
    }

    static Runner.Answer scripts(Window owner, Path folder) {
        return trust(owner, tr("scripts.title"), tr("scripts.header"), tr("scripts.detail", folder));
    }

    /**
     * The one question before a destructive action. The action button names the action in the {@code danger}
     * style; Cancel is the default button and has the focus when the dialog opens, so Enter keeps what the user
     * has (CONF-03, CONF-13). Escape and the close button answer Cancel. True only for the action button.
     */
    static boolean confirm(Window owner, String title, String text, String actionLabel) {
        return confirm(owner, new Questions.Question(title, text, actionLabel));
    }

    /**
     * Answers every confirmation without showing it, when set (CONF-12): a test sees the words it was asked and says
     * yes or no, and no native button is ever pressed. Null in the app.
     */
    static volatile java.util.function.@org.jspecify.annotations.Nullable Predicate<Questions.Question> answer;

    /** Asks {@code question}: its action, or Cancel, the default. True when the action was chosen. */
    static boolean confirm(Window owner, Questions.Question question) {
        var hook = answer;
        if (hook != null) {
            return hook.test(question);
        }
        String title = question.title();
        String text = question.text();
        var action = new ButtonType(question.action(), ButtonBar.ButtonData.OK_DONE);
        var cancel = new ButtonType(tr("button.cancel"), ButtonBar.ButtonData.CANCEL_CLOSE);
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

    /**
     * Which parts of an export to import (SET-12): a box per part the zip holds, Trusted folders unticked, since
     * they let requests read secrets and run scripts without asking. Import replaces what is here, so Cancel is the
     * default (CONF-03). Empty when cancelled or nothing is ticked.
     */
    static java.util.Set<app.arana.run.ConfigBackup.Part> importParts(
            Window owner, String file, java.util.Set<app.arana.run.ConfigBackup.Part> available) {
        var importButton = new ButtonType(tr("import.button"), ButtonBar.ButtonData.OK_DONE);
        var cancel = new ButtonType(tr("button.cancel"), ButtonBar.ButtonData.CANCEL_CLOSE);
        var dialog = new javafx.scene.control.Dialog<ButtonType>();
        dialog.getDialogPane().getButtonTypes().setAll(importButton, cancel);
        styled(dialog, owner);
        dialog.setTitle(tr("import.title"));
        var boxes = new java.util.EnumMap<app.arana.run.ConfigBackup.Part, javafx.scene.control.CheckBox>(
                app.arana.run.ConfigBackup.Part.class);
        var content = new javafx.scene.layout.VBox(10);
        var intro = new javafx.scene.control.Label(tr("import.intro", file));
        intro.setWrapText(true);
        content.getChildren().add(intro);
        for (var part : app.arana.run.ConfigBackup.Part.values()) {
            if (!available.contains(part)) {
                continue;
            }
            var box = new javafx.scene.control.CheckBox(
                    tr("import.part." + part.name().toLowerCase(java.util.Locale.ROOT)));
            boolean trusted = part == app.arana.run.ConfigBackup.Part.TRUSTED;
            box.setSelected(!trusted);
            var detail = new javafx.scene.control.Label(
                    tr("import.part." + part.name().toLowerCase(java.util.Locale.ROOT) + ".detail"));
            detail.getStyleClass().addAll(Styles.TEXT_MUTED, Styles.TEXT_SMALL);
            detail.setWrapText(true);
            detail.setPadding(new javafx.geometry.Insets(0, 0, 0, 26));
            boxes.put(part, box);
            content.getChildren().add(new javafx.scene.layout.VBox(2, box, detail));
        }
        content.setPrefWidth(460);
        dialog.getDialogPane().setContent(content);
        Button act = (Button) dialog.getDialogPane().lookupButton(importButton);
        act.setDefaultButton(false);
        ((Button) dialog.getDialogPane().lookupButton(cancel)).setDefaultButton(true);
        if (dialog.showAndWait().filter(b -> b == importButton).isEmpty()) {
            return java.util.Set.of();
        }
        var chosen = java.util.EnumSet.noneOf(app.arana.run.ConfigBackup.Part.class);
        boxes.forEach((part, box) -> {
            if (box.isSelected()) {
                chosen.add(part);
            }
        });
        return chosen;
    }

    /**
     * Asks for the keys of a command's new shortcut (KBD-11): the box takes the keys pressed while it has the focus
     * (two in a row for an Emacs chord like {@code C-c x}), Tab leaves it for the buttons, Esc cancels. Says which
     * command the keys run now, if any: setting them here takes them from it. Returns the chord as a user binding
     * writes it, "" to remove the shortcut, or null when cancelled.
     */
    static @Nullable String captureChord(
            Window owner, String commandId, String title, app.arana.keys.Keybindings bindings, Commands commands) {
        var set = new ButtonType(tr("shortcut.set"), ButtonBar.ButtonData.OK_DONE);
        var remove = new ButtonType(tr("shortcut.remove"), ButtonBar.ButtonData.OTHER);
        var cancel = new ButtonType(tr("button.cancel"), ButtonBar.ButtonData.CANCEL_CLOSE);
        var dialog = new javafx.scene.control.Dialog<ButtonType>();
        dialog.getDialogPane().getButtonTypes().setAll(set, remove, cancel);
        styled(dialog, owner);
        dialog.setTitle(tr("shortcut.title"));
        int most = bindings.keymap().emacs() ? 2 : 1;
        var keys = new java.util.ArrayList<app.arana.keys.KeyStroke>();
        var shown = new javafx.scene.control.Label(tr("shortcut.pressKeys"));
        shown.getStyleClass().add("kbd");
        var box = new javafx.scene.layout.StackPane(shown);
        box.getStyleClass().add("chord-capture");
        box.setFocusTraversable(true);
        box.setAccessibleText(tr("shortcut.boxName", title));
        box.setMinHeight(44);
        var note = new javafx.scene.control.Label(most == 2 ? tr("shortcut.noteTwoKeys") : tr("shortcut.noteOneKey"));
        note.getStyleClass().addAll(Styles.TEXT_MUTED, Styles.TEXT_SMALL);
        note.setWrapText(true);
        var clash = new javafx.scene.control.Label();
        clash.getStyleClass().addAll(Styles.TEXT_SMALL);
        clash.setWrapText(true);
        Button setButton = (Button) dialog.getDialogPane().lookupButton(set);
        setButton.setDisable(true);
        box.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.TAB || e.getCode() == javafx.scene.input.KeyCode.ESCAPE) {
                return; // Tab leaves the box, Esc cancels
            }
            var stroke = app.arana.keys.KeyStroke.of(e);
            e.consume();
            if (stroke == null) {
                return;
            }
            if (keys.size() >= most) {
                keys.clear();
            }
            keys.add(stroke);
            shown.setText(bindings.label(keys));
            setButton.setDisable(false);
            String holder = bindings.owner(keys);
            clash.setText(
                    holder == null || holder.equals(commandId)
                            ? ""
                            : tr(
                                    "shortcut.clash",
                                    commands.byId(holder)
                                            .map(Commands.Command::title)
                                            .orElse(holder)));
        });
        var content = new javafx.scene.layout.VBox(
                10, new javafx.scene.control.Label(tr("shortcut.for", title)), box, note, clash);
        content.setPrefWidth(440);
        dialog.getDialogPane().setContent(content);
        dialog.setOnShown(e -> box.requestFocus());
        var answer = dialog.showAndWait().orElse(cancel);
        if (answer == remove) {
            return "";
        }
        return answer == set && !keys.isEmpty() ? app.arana.keys.KeyStroke.text(keys) : null;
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
        var save = new ButtonType(tr("unsaved.saveMine"), ButtonBar.ButtonData.YES);
        var discard = new ButtonType(tr("unsaved.dontSave"), ButtonBar.ButtonData.NO);
        var cancel = new ButtonType(tr("button.cancel"), ButtonBar.ButtonData.CANCEL_CLOSE);
        var alert = new Alert(Alert.AlertType.WARNING, tr("unsaved.text", file), save, discard, cancel);
        styled(alert, owner);
        alert.setTitle(tr("unsaved.title"));
        alert.setHeaderText(tr("unsaved.header", file));
        Button dont = (Button) alert.getDialogPane().lookupButton(discard);
        dont.getStyleClass().add(Styles.DANGER);
        dont.setDefaultButton(false);
        ((Button) alert.getDialogPane().lookupButton(save)).setDefaultButton(true);
        var answer = alert.showAndWait().orElse(cancel);
        return answer == save ? Unsaved.SAVE : answer == discard ? Unsaved.DISCARD : Unsaved.CANCEL;
    }

    static Optional<String> ask(Window owner, String title, String label, String initial) {
        var d = new TextInputDialog(initial);
        // CONF-14: the buttons in the catalog's words, never JavaFX's stock OK and Cancel.
        d.getDialogPane()
                .getButtonTypes()
                .setAll(
                        new ButtonType(tr("button.ok"), ButtonBar.ButtonData.OK_DONE),
                        new ButtonType(tr("button.cancel"), ButtonBar.ButtonData.CANCEL_CLOSE));
        styled(d, owner);
        d.setTitle(title);
        d.setHeaderText(null);
        d.setContentText(label);
        return d.showAndWait().map(String::strip).filter(s -> !s.isEmpty());
    }

    static void error(Window owner, String title, String text) {
        var alert =
                new Alert(Alert.AlertType.ERROR, text, new ButtonType(tr("button.ok"), ButtonBar.ButtonData.OK_DONE));
        styled(alert, owner);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.showAndWait();
    }

    /** The two env files of a folder, as text. */
    record EnvTexts(Path dir, String publicJson, String privateJson) {
        /**
         * Reads them (an absent public file gets an example). Blocking: off the FX thread. A file over {@link
         * #MAX_ENV_BYTES} is refused, never read or replaced (PERF-12).
         */
        static EnvTexts read(Path dir) throws IOException {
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
        privArea.setPromptText(tr("env.privatePrompt"));
        var tabs = new TabPane(
                new Tab(HttpEnv.PUBLIC_FILE, pubArea), new Tab(tr("env.privateTab", HttpEnv.PRIVATE_FILE), privArea));
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.getStyleClass().add(Styles.DENSE);
        var note = new Label(tr("env.note", dir));
        note.getStyleClass().addAll(Styles.TEXT_MUTED, Styles.TEXT_SMALL);
        note.setWrapText(true);
        var error = new Label();
        error.getStyleClass().add(Styles.DANGER);
        VBox.setVgrow(tabs, Priority.ALWAYS);
        var box = new VBox(8, note, tabs, error);
        box.setPrefSize(720, 520);

        var dialog = new Dialog<ButtonType>();
        styled(dialog, owner);
        dialog.setTitle(tr("env.title"));
        dialog.setResizable(true);
        dialog.getDialogPane().setContent(box);
        var save = new ButtonType(tr("button.save"), ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane()
                .getButtonTypes()
                .setAll(save, new ButtonType(tr("button.cancel"), ButtonBar.ButtonData.CANCEL_CLOSE));
        boolean[] checked = {false};
        var saveButton = dialog.getDialogPane().lookupButton(save);
        saveButton.addEventFilter(javafx.event.ActionEvent.ACTION, e -> {
            if (checked[0]) {
                return; // checked and fine: let the dialog close
            }
            e.consume();
            var edited = new EnvTexts(dir, pubArea.getText(), privArea.getText());
            saveButton.setDisable(true);
            error.setText(tr("env.checking"));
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

    /** The largest environment file the editor opens. */
    static final long MAX_ENV_BYTES = 1024 * 1024;

    private static String read(Path p, String fallback) throws IOException {
        if (!Files.isRegularFile(p)) {
            return fallback;
        }
        long size = Files.size(p);
        if (size > MAX_ENV_BYTES) {
            throw new IOException(tr("env.tooLarge", p.getFileName(), MAX_ENV_BYTES / 1024));
        }
        return Files.readString(p, StandardCharsets.UTF_8);
    }

    private static void write(Path p, String text) throws IOException {
        if (text.isBlank() && !Files.exists(p)) {
            return;
        }
        Files.writeString(p, text.endsWith("\n") ? text : text + "\n", StandardCharsets.UTF_8);
    }
}
