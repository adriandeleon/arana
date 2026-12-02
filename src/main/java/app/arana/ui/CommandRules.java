package app.arana.ui;

import app.arana.run.AppState;
import org.jspecify.annotations.Nullable;

/**
 * When a command can run, decided apart from the window (QUAL-05): each {@link Rule} reads what it needs from a
 * {@link Context} and answers with the catalog's reason ({@code unavailable.<reason>}) when the command can't run,
 * or null when it can. No JavaFX here: the window answers the context's questions, and the rules are tested on their
 * own.
 */
public final class CommandRules {

    private CommandRules() {}

    /** What the rules ask about the window right now. Each answer is read only when a rule needs it. */
    public interface Context {
        boolean folderOpen();

        boolean fileOpen();

        boolean requestOpen();

        boolean sending();

        boolean responseShown();

        /** The response shown is a failure: nothing arrived to save. */
        boolean responseFailed();

        /** The response pane shows Run All's results. */
        boolean showingRunAll();

        /** A Run All has finished in this window, so there are results to go back to. */
        boolean runAllDone();

        /** The open request is a GraphQL one, whose body is its query. */
        boolean graphQlRequest();

        boolean rowFocused();

        boolean findBarOpen();

        boolean textToFind();

        boolean debugLogOpen();

        boolean undoable();

        int uiZoom();

        double codeFontSize();

        boolean ownShortcuts();

        boolean trustedFolders();
    }

    /** A condition a command waits for, and the reason it gives while the condition doesn't hold. */
    public enum Rule {
        FOLDER("noFolder"),
        FILE("noFile"),
        FILE_OR_FOLDER("noFolder"),
        REQUEST("noRequest"),
        SENDING("notRunning"),
        /** A file open and nothing being sent: Run All. */
        FILE_IDLE("noFile"),
        RESPONSE("noResponse"),
        /** A response that arrived: Save response body. */
        BODY_TO_SAVE("noResponse"),
        /** Run All's results to go back to, and nothing being sent. */
        BACK_TO_RUN_ALL("noRunAll"),
        /** A request whose body can be a file: not a GraphQL one. */
        BODY_FROM_FILE("noRequest"),
        ROW("noRow"),
        FIND_OPEN("findClosed"),
        TEXT("noText"),
        DEBUG_LOG("debugLogClosed"),
        UNDO("nothingToUndo"),
        UI_ZOOM_IN("zoomLargest"),
        UI_ZOOM_OUT("zoomSmallest"),
        UI_ZOOM_RESET("zoomDefault"),
        TEXT_ZOOM_IN("textLargest"),
        TEXT_ZOOM_OUT("textSmallest"),
        TEXT_ZOOM_RESET("textDefault"),
        OWN_SHORTCUTS("noOwnShortcuts"),
        TRUSTED("noTrusted"),
        /** The palette and pickers' line and page moves: they run in those lists only. */
        LISTS_ONLY("listsOnly");

        final String reason;

        Rule(String reason) {
            this.reason = reason;
        }
    }

    /** Why a command under {@code rule} can't run now, as the catalog's reason, or null when it can. */
    public static @Nullable String why(Rule rule, Context c) {
        boolean ok = switch (rule) {
            case FOLDER -> c.folderOpen();
            case FILE -> c.fileOpen();
            case FILE_OR_FOLDER -> c.fileOpen() || c.folderOpen();
            case REQUEST -> c.requestOpen();
            case SENDING -> c.sending();
            case FILE_IDLE -> c.fileOpen() && !c.sending();
            case RESPONSE -> c.responseShown();
            case BODY_TO_SAVE -> c.responseShown() && !c.responseFailed();
            case BACK_TO_RUN_ALL -> !c.sending() && !c.showingRunAll() && c.runAllDone();
            case BODY_FROM_FILE -> c.requestOpen() && !c.graphQlRequest();
            case ROW -> c.rowFocused();
            case FIND_OPEN -> c.findBarOpen();
            case TEXT -> c.textToFind();
            case DEBUG_LOG -> c.debugLogOpen();
            case UNDO -> c.undoable();
            case UI_ZOOM_IN -> c.uiZoom() < AppState.MAX_UI_ZOOM;
            case UI_ZOOM_OUT -> c.uiZoom() > AppState.MIN_UI_ZOOM;
            case UI_ZOOM_RESET -> c.uiZoom() != AppState.DEFAULT_UI_ZOOM;
            case TEXT_ZOOM_IN -> c.codeFontSize() < AppState.MAX_CODE_FONT;
            case TEXT_ZOOM_OUT -> c.codeFontSize() > AppState.MIN_CODE_FONT;
            case TEXT_ZOOM_RESET -> c.codeFontSize() != AppState.DEFAULT_CODE_FONT;
            case OWN_SHORTCUTS -> c.ownShortcuts();
            case TRUSTED -> c.trustedFolders();
            case LISTS_ONLY -> false;
        };
        if (ok) {
            return null;
        }
        // A rule of two conditions says which one stops it.
        return switch (rule) {
            case FILE_IDLE -> c.fileOpen() ? "running" : rule.reason;
            case BODY_TO_SAVE -> c.responseShown() ? "failedResponse" : rule.reason;
            case BACK_TO_RUN_ALL -> c.sending() ? "running" : rule.reason;
            case BODY_FROM_FILE -> c.requestOpen() ? "graphQlBodyFile" : rule.reason;
            default -> rule.reason;
        };
    }

    /**
     * ACC-06: which of {@code count} areas comes {@code step} after area {@code current} (-1 when focus is in none),
     * round the window. Pure.
     */
    public static int nextArea(int current, int count, int step) {
        if (count <= 0) {
            return -1;
        }
        if (current < 0) {
            return step > 0 ? 0 : count - 1;
        }
        return Math.floorMod(current + step, count);
    }
}
