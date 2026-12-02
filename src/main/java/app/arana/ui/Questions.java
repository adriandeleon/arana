package app.arana.ui;

import java.util.List;

import static app.arana.i18n.Catalog.tr;

/**
 * The words of every confirmation Arana asks (CONF-12): its title, its question and its action, built here from the
 * catalog, with no dialog. {@link Dialogs#confirm(javafx.stage.Window, Question)} shows one; a test reads the words
 * here and answers through {@link Dialogs#answer} without a screen.
 */
public final class Questions {

    private Questions() {}

    /** A confirmation: the window's title, the question, and the button that does it (Cancel is the other). */
    public record Question(String title, String text, String action) {}

    /** Saving over a file another program changed (CONF-01). */
    public static Question replaceOnDisk(String file) {
        return new Question(tr("save.title"), tr("save.replaceText", file), tr("save.replaceAction"));
    }

    /** Reading the files again, throwing away the unsaved edits in {@code files}. */
    public static Question reload(List<String> files) {
        return new Question(tr("reload.title"), tr("reload.text", String.join(", ", files)), tr("reload.action"));
    }

    /** Clearing a file's saved responses, here and in Editora; it can't be undone (CONF-10). */
    public static Question clearHistory(String file) {
        return new Question(tr("history.clearTitle"), tr("history.clearText", file), tr("history.clearAction"));
    }

    /** Deleting a request from its file; it can't be undone (CONF-10). */
    public static Question deleteRequest(String title, String file) {
        return new Question(
                tr("request.deleteTitle"), tr("request.deleteText", title, file), tr("request.deleteAction"));
    }

    /** Quitting although a file couldn't be saved: its changes are lost. */
    public static Question quitAnyway(String file, String why) {
        return new Question(tr("quit.title"), tr("quit.saveFailed", file, why), tr("quit.anyway"));
    }

    /** No longer trusting a folder: its requests ask again before secrets and scripts. */
    public static Question stopTrusting(String folder) {
        return new Question(tr("trust.stopTitle"), tr("trust.stopText", folder), tr("trust.stopAction"));
    }
}
