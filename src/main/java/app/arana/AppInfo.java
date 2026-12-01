package app.arana;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/** The app's name and version, from {@code build-info.properties} (filtered from the pom at build time). */
public final class AppInfo {

    public static final String NAME = "Arana";
    public static final String VERSION = read("version");

    private AppInfo() {}

    private static String read(String key) {
        try (InputStream in = AppInfo.class.getResourceAsStream("/app/arana/build-info.properties")) {
            if (in == null) {
                return "dev";
            }
            Properties p = new Properties();
            p.load(in);
            String v = p.getProperty(key, "dev");
            return v.startsWith("${") ? "dev" : v;
        } catch (IOException e) {
            return "dev";
        }
    }
}
