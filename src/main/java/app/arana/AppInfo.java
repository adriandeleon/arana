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
    public static final String TAGLINE = "A keyboard-first HTTP client for .http files, compatible with Editora.";
    public static final String COPYRIGHT = "© 2026 Adrián Arturo De León Saldivar";
    /** The repository on GitHub, where pending exceptions link their issue (PAUTA-07). */
    public static final String GITHUB_REPO = "adriandeleon/arana";

    public static final String HOMEPAGE = "https://github.com/" + GITHUB_REPO;
    public static final String RELEASES = HOMEPAGE + "/releases";
    public static final String LICENSE = HOMEPAGE + "/blob/master/LICENSE";
    /** The user docs until Arana has a website (DOCS-01 is pending): the read-me. */
    public static final String DOCUMENTATION = HOMEPAGE + "#readme";
    /** Where Report a Problem opens its prefilled issue (DIAG-12). */
    public static final String NEW_ISSUE = HOMEPAGE + "/issues/new";
    /** What the update check asks (DIAG-05). */
    public static final String LATEST_RELEASE_API = "https://api.github.com/repos/" + GITHUB_REPO + "/releases/latest";
    /** The conformance page until Arana has a website (PAUTA-13 is pending). */
    public static final String PAUTA_DOCS = HOMEPAGE + "/blob/master/docs/pauta.md";

    private static final Properties BUILD = read();

    public static final String VERSION = value("version");
    public static final String COMMIT = value("build.commit");
    public static final String BUILD_TIME = value("build.time");
    /** The Pauta edition, from {@code pauta.version} in the pom: its one source (ABOUT-08). */
    public static final String PAUTA_EDITION = value("pauta.version");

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
