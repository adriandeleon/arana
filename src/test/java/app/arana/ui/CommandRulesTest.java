package app.arana.ui;

import app.arana.run.AppState;
import app.arana.ui.CommandRules.Rule;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** QUAL-05: when a command can run is decided without a window, and each rule says why it can't. */
class CommandRulesTest {

    /** A window, as the rules see it: every answer set by hand. */
    private record Window(
            boolean folderOpen,
            boolean fileOpen,
            boolean requestOpen,
            boolean sending,
            boolean responseShown,
            boolean responseFailed,
            boolean showingRunAll,
            boolean runAllDone,
            boolean graphQlRequest,
            boolean rowFocused,
            boolean findBarOpen,
            boolean textToFind,
            boolean debugLogOpen,
            boolean undoable,
            int uiZoom,
            double codeFontSize,
            boolean ownShortcuts,
            boolean trustedFolders)
            implements CommandRules.Context {

        static Window empty() {
            return new Window(
                    false,
                    false,
                    false,
                    false,
                    false,
                    false,
                    false,
                    false,
                    false,
                    false,
                    false,
                    false,
                    false,
                    false,
                    AppState.DEFAULT_UI_ZOOM,
                    AppState.DEFAULT_CODE_FONT,
                    false,
                    false);
        }

        static Window working() {
            return new Window(
                    true, true, true, false, true, false, false, true, false, true, true, true, true, true, 120, 14,
                    true, true);
        }
    }

    @Test
    void anEmptyWindowSaysWhatIsMissing() {
        var w = Window.empty();
        assertEquals("noFolder", CommandRules.why(Rule.FOLDER, w));
        assertEquals("noFile", CommandRules.why(Rule.FILE, w));
        assertEquals("noRequest", CommandRules.why(Rule.REQUEST, w));
        assertEquals("noResponse", CommandRules.why(Rule.BODY_TO_SAVE, w));
        assertEquals("noRunAll", CommandRules.why(Rule.BACK_TO_RUN_ALL, w));
        assertEquals("zoomDefault", CommandRules.why(Rule.UI_ZOOM_RESET, w));
        assertEquals("textDefault", CommandRules.why(Rule.TEXT_ZOOM_RESET, w));
        assertEquals("listsOnly", CommandRules.why(Rule.LISTS_ONLY, w));
    }

    @Test
    void aWorkingWindowRunsAll() {
        var w = Window.working();
        for (Rule rule : Rule.values()) {
            if (rule != Rule.LISTS_ONLY && rule != Rule.SENDING) {
                assertNull(CommandRules.why(rule, w), rule + " runs");
            }
        }
        assertEquals("notRunning", CommandRules.why(Rule.SENDING, w), "nothing to cancel");
    }

    @Test
    void aRuleOfTwoConditionsSaysWhichOneStopsIt() {
        var sending = new Window(
                true,
                true,
                true,
                true,
                true,
                true,
                false,
                true,
                true,
                false,
                false,
                false,
                false,
                false,
                AppState.MAX_UI_ZOOM,
                AppState.MIN_CODE_FONT,
                false,
                false);
        assertEquals("running", CommandRules.why(Rule.FILE_IDLE, sending));
        assertEquals("running", CommandRules.why(Rule.BACK_TO_RUN_ALL, sending));
        assertEquals("failedResponse", CommandRules.why(Rule.BODY_TO_SAVE, sending));
        assertEquals("graphQlBodyFile", CommandRules.why(Rule.BODY_FROM_FILE, sending));
        assertEquals("zoomLargest", CommandRules.why(Rule.UI_ZOOM_IN, sending));
        assertEquals("textSmallest", CommandRules.why(Rule.TEXT_ZOOM_OUT, sending));
        assertNull(CommandRules.why(Rule.SENDING, sending));
    }

    /** ACC-06: the next area round the window, and where the keys go from outside every area. */
    @Test
    void theNextAreaGoesRound() {
        assertEquals(1, CommandRules.nextArea(0, 3, 1));
        assertEquals(0, CommandRules.nextArea(2, 3, 1));
        assertEquals(2, CommandRules.nextArea(0, 3, -1));
        assertEquals(0, CommandRules.nextArea(-1, 3, 1));
        assertEquals(2, CommandRules.nextArea(-1, 3, -1));
        assertEquals(-1, CommandRules.nextArea(0, 0, 1));
    }
}
