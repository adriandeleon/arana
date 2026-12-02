package app.arana;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** DOCS-03, PAL-08: the app opens its own version's docs, and a command's page there. */
class AppInfoTest {

    @Test
    void theDocsAreTheReleaseThisBuildIsFor() {
        assertEquals(AppInfo.HOMEPAGE + "docs/v-0.2.0/", AppInfo.docsUrl("0.2.0-SNAPSHOT"));
        assertEquals(AppInfo.HOMEPAGE + "docs/v-1.0.0/", AppInfo.docsUrl("1.0.0"));
        assertEquals(AppInfo.HOMEPAGE + "docs/", AppInfo.docsUrl("dev"), "an unfiltered build knows no version");
    }

    @Test
    void thisBuildOpensItsOwnVersionsDocs() {
        assertEquals(AppInfo.docsUrl(AppInfo.VERSION), AppInfo.DOCUMENTATION);
        assertTrue(AppInfo.DOCUMENTATION.contains("/docs/v-" + AppInfo.releaseVersion(AppInfo.VERSION) + "/"));
        assertEquals(AppInfo.DOCUMENTATION + "pauta/", AppInfo.PAUTA_DOCS);
        assertEquals(AppInfo.DOCUMENTATION + "commands/request.send/", AppInfo.commandDocs("request.send"));
    }
}
