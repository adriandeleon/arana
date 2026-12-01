package app.arana.update;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** DIAG-05: what the check reads from GitHub, and when it is due. */
class UpdateCheckTest {

    @Test
    void readsTheLatestReleaseAndSkipsDraftsAndPreReleases() {
        ReleaseInfo info = UpdateCheck.parseLatest(
                "{\"tag_name\":\"v1.2.0\",\"html_url\":\"https://github.com/x/y/releases/tag/v1.2.0\"}");
        assertEquals(new ReleaseInfo("1.2.0", "https://github.com/x/y/releases/tag/v1.2.0"), info);
        assertNull(UpdateCheck.parseLatest("{\"tag_name\":\"v2.0.0\",\"prerelease\":true}"));
        assertNull(UpdateCheck.parseLatest("{\"tag_name\":\"v2.0.0\",\"draft\":true}"));
        assertNull(UpdateCheck.parseLatest("not json"));
    }

    @Test
    void comparesVersionsByNumberAndASnapshotIsTheReleaseItLeadsTo() {
        assertTrue(UpdateCheck.isNewer("0.9.0", "0.10.0"));
        assertFalse(UpdateCheck.isNewer("1.0.0-SNAPSHOT", "1.0.0"));
        assertTrue(UpdateCheck.isNewer("1.0.0-SNAPSHOT", "1.0.1"));
        assertFalse(UpdateCheck.isNewer("1.0.0", "garbage"));
    }

    @Test
    void dueOnceADay() {
        long now = 1_000_000_000_000L;
        assertTrue(UpdateCheck.isDue(0, now));
        assertFalse(UpdateCheck.isDue(now - 60_000, now));
        assertTrue(UpdateCheck.isDue(now - UpdateCheck.INTERVAL_MS, now));
        assertTrue(UpdateCheck.isDue(now + 60_000, now), "a clock that moved back counts as due");
    }
}
