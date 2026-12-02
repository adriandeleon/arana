package app.arana;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * The app's identity, from {@code build-info.properties} (filtered from the pom at build time): its version, the
 * build's commit and time, and the Pauta edition it works toward ({@code pauta.version}, ABOUT-08), plus its
 * fixed addresses. Nothing here is written anywhere else in the code.
 */
public final class AppInfo {

    public static final String NAME = "Arana";
    public static final String COPYRIGHT = "© 2026 Adrián Arturo De León Saldivar";
    /** The repository on GitHub, where pending exceptions link their issue (PAUTA-07). */
    public static final String GITHUB_REPO = "adriandeleon/arana";

    /** The source, the releases and the issues. */
    public static final String REPOSITORY = "https://github.com/" + GITHUB_REPO;
    /** The website, with the user docs (DOCS-01): its own repository, adriandeleon/arana-website. */
    public static final String HOMEPAGE = "https://adriandeleon.github.io/arana-website/";

    public static final String RELEASES = REPOSITORY + "/releases";
    public static final String LICENSE = REPOSITORY + "/blob/master/LICENSE";
    /** Where Report a Problem opens its prefilled issue (DIAG-12). */
    public static final String NEW_ISSUE = REPOSITORY + "/issues/new";
    /** What the update check asks (DIAG-05). */
    public static final String LATEST_RELEASE_API = "https://api.github.com/repos/" + GITHUB_REPO + "/releases/latest";

    private static final Properties BUILD = read();

    public static final String VERSION = value("version");
    public static final String COMMIT = value("build.commit");
    public static final String BUILD_TIME = value("build.time");
    /** The Pauta edition, from {@code pauta.version} in the pom: its one source (ABOUT-08). */
    public static final String PAUTA_EDITION = value("pauta.version");

    /**
     * The user docs of this version (DOCS-03, DOCS-06), which Help › Documentation opens: the website's {@code
     * /docs/v-<version>/}, so a release opens its own docs and a development build the release it works toward. An
     * unfiltered build, which knows no version, opens the unversioned {@code /docs/}, which the site sends to its
     * current version.
     */
    public static final String DOCUMENTATION = docsUrl(VERSION);

    /** The conformance page in this version's docs (PAUTA-13), which the Pauta window opens (PWIN-07). */
    public static final String PAUTA_DOCS = DOCUMENTATION + "pauta/";

    private AppInfo() {}

    private static Properties read() {
        Properties p = new Properties();
        try (InputStream in = AppInfo.class.getResourceAsStream("/app/arana/build-info.properties")) {
            if (in != null) {
                p.load(in);
            }
        } catch (IOException ignored) {
            // an unfiltered build: every value reads "dev"
        }
        return p;
    }

    private static String value(String key) {
        String v = BUILD.getProperty(key, "dev");
        return v.startsWith("${") ? "dev" : v;
    }

    /** {@code version} as released: without {@code -SNAPSHOT}. Pure. */
    static String releaseVersion(String version) {
        return version.endsWith("-SNAPSHOT") ? version.substring(0, version.length() - "-SNAPSHOT".length()) : version;
    }

    /** The docs address for {@code version} (DOCS-03): {@code /docs/v-<release version>/}, or {@code /docs/}. Pure. */
    static String docsUrl(String version) {
        String release = releaseVersion(version);
        return release.isEmpty() || release.equals("dev") ? HOMEPAGE + "docs/" : HOMEPAGE + "docs/v-" + release + "/";
    }

    /** Command {@code id}'s page in this version's docs, which the palette's help key opens (PAL-08). */
    public static String commandDocs(String id) {
        return DOCUMENTATION + "commands/" + id + "/";
    }

    /** The edition's own, fixed address (ABOUT-06, PWIN-04): never {@code latest/}. */
    public static String pautaUrl() {
        return "https://pauta-project.dev/" + PAUTA_EDITION + "/";
    }

    /**
     * The environment block About shows and Copy details copies (ABOUT-05, ABOUT-09): plain English, since it
     * goes into bug reports. The Pauta lines follow the commit.
     */
    public static String environment(String configDir) {
        return String.join(
                "\n",
                NAME + " " + VERSION,
                "Commit: " + COMMIT + " (" + BUILD_TIME + ")",
                "Pauta: " + PAUTA_EDITION,
                PautaConformance.environmentLine(PautaConformance.exceptions()),
                "Java: " + System.getProperty("java.version") + " (" + System.getProperty("java.vendor") + ")",
                "JavaFX: " + System.getProperty("javafx.runtime.version", "?"),
                "OS: " + Os.description(),
                "Config: " + configDir.replace(System.getProperty("user.home"), "~"));
    }
}
