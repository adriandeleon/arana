package app.arana.report;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

import app.arana.AppInfo;
import app.arana.run.AppState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** DIAG-06, DIAG-13, REPO-09. */
class ProblemReportTest {

    @Test
    void itCarriesASummaryOfTheSettingsAndTheEndOfTheLog() {
        var state = new AppState();
        state.theme = AppState.THEME_LIGHT;
        String log = "x".repeat(ProblemReport.LOG_TAIL) + "THE END";
        String report = ProblemReport.build(state, log);
        assertTrue(report.contains("theme=light"), report);
        assertTrue(report.contains("updateCheck=true"), report);
        assertTrue(report.endsWith("THE END"), "the log's end is kept");
        assertTrue(report.length() < log.length() + 400, "only the end of a long log");
    }

    @Test
    void aShortReportGoesIntoTheIssueLinkItself() {
        String url = ProblemReport.issueUrl("Arana 1.0", "it broke");
        assertTrue(url.startsWith(AppInfo.NEW_ISSUE + "?template=bug_report.yml&"), url);
        String decoded = URLDecoder.decode(url, StandardCharsets.UTF_8);
        assertTrue(decoded.contains("&environment=Arana 1.0"), decoded);
        assertTrue(decoded.contains("&report=it broke"), decoded);
        assertTrue(ProblemReport.fitsInUrl("Arana 1.0", "it broke"));
    }

    @Test
    void aLongReportLeavesThePasteHintInstead() {
        String report = "y".repeat(ProblemReport.MAX_URL);
        String url = ProblemReport.issueUrl("Arana 1.0", report);
        assertTrue(url.length() <= ProblemReport.MAX_URL);
        String decoded = URLDecoder.decode(url, StandardCharsets.UTF_8);
        assertTrue(decoded.endsWith("&report=" + ProblemReport.PASTE_HINT), decoded);
        assertEquals(false, ProblemReport.fitsInUrl("Arana 1.0", report));
    }
}
