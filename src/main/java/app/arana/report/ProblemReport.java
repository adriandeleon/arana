package app.arana.report;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import app.arana.AppInfo;
import app.arana.run.AppState;

/**
 * Builds a problem report (DIAG-06) and the link that opens it as a prefilled GitHub issue (DIAG-12, DIAG-13,
 * REPO-09). Nothing is uploaded: the report is shown, copied to the clipboard and opened as the new-issue form, which
 * the user submits themselves.
 */
public final class ProblemReport {

    /** Past this length a link is unreliable; the report then goes by the clipboard instead (DIAG-13). */
    static final int MAX_URL = 7500;

    /** How much of the Debug Log to include, from its end. */
    static final int LOG_TAIL = 4000;

    /** What the form's report field says when the report is too long for the link. */
    static final String PASTE_HINT = "(The report is on your clipboard: paste it here.)";

    /** The ids of the {@code bug_report.yml} form's two fields the report fills (REPO-09). */
    static final String FORM = "bug_report.yml";

    static final String ENVIRONMENT_FIELD = "environment";
    static final String REPORT_FIELD = "report";

    private ProblemReport() {}

    /** The report before redaction: a summary of the settings and the end of the Debug Log. */
    public static String build(AppState state, String debugLog) {
        String log = debugLog.length() > LOG_TAIL ? "…" + debugLog.substring(debugLog.length() - LOG_TAIL) : debugLog;
        return "Settings: theme=" + state.theme + ", zoom=" + state.uiZoom + "%"
                + ", codeFontSize=" + state.codeFontSize
                + ", wrapResponse=" + state.wrapResponse
                + ", lineNumbers=" + state.lineNumbers
                + ", shareHistoryWithEditora=" + state.shareHistoryWithEditora
                + ", scriptTimeout=" + state.scriptTimeoutSeconds + "s"
                + ", node=" + (state.nodePath.isBlank() ? "auto" : "set")
                + ", trustedFolders=" + state.trustedFolders.size()
                + ", updateCheck=" + state.checkForUpdates
                + "\n\nDebug Log:\n" + (log.isBlank() ? "(empty)" : log.strip());
    }

    /**
     * The new-issue link with the form's environment and report fields filled. When that is longer than
     * {@link #MAX_URL}, the report field asks for a paste from the clipboard instead (DIAG-13).
     */
    public static String issueUrl(String environment, String report) {
        String full = url(environment, report);
        return full.length() <= MAX_URL ? full : url(environment, PASTE_HINT);
    }

    /** Whether the whole report fits in the link. */
    public static boolean fitsInUrl(String environment, String report) {
        return url(environment, report).length() <= MAX_URL;
    }

    private static String url(String environment, String report) {
        return AppInfo.NEW_ISSUE + "?template=" + FORM + "&" + ENVIRONMENT_FIELD + "=" + encode(environment) + "&"
                + REPORT_FIELD + "=" + encode(report);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
