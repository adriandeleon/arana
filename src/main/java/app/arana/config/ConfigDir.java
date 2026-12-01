package app.arana.config;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.jspecify.annotations.Nullable;

/**
 * Where the config folder is (SET-07, CLI-02). Pure where it decides, so the precedence is unit-tested. Adapted from
 * the Pauta app template's {@code ConfigDir}.
 */
public final class ConfigDir {

    /** The environment variable naming the config folder. */
    public static final String ENV = "ARANA_CONFIG_DIR";

    /** A system property with the same meaning; the test suite points it into {@code target/}. */
    public static final String PROPERTY = "arana.configDir";

    private static final Logger LOG = Logger.getLogger(ConfigDir.class.getName());

    private ConfigDir() {}

    /**
     * One resolver, in the order {@code --config-dir}, {@code --dev} ({@code ~/.arana-dev}), the environment
     * variable, the system property, then the default {@code ~/.arana} (SET-07): a flag is typed for this run, so it
     * wins over the variable. The same on every OS.
     */
    public static Path resolve(
            @Nullable String flag, boolean dev, Map<String, String> env, @Nullable String property, String home) {
        if (flag != null && !flag.isBlank()) {
            return Path.of(flag).toAbsolutePath();
        }
        if (dev) {
            return Path.of(home, ".arana-dev");
        }
        String fromEnv = env.get(ENV);
        if (fromEnv != null && !fromEnv.isBlank()) {
            return Path.of(fromEnv).toAbsolutePath();
        }
        if (property != null && !property.isBlank()) {
            return Path.of(property).toAbsolutePath();
        }
        return Path.of(home, ".arana");
    }

    /** {@link #resolve} with this process's environment, properties and home folder. */
    public static Path resolve(@Nullable String flag, boolean dev) {
        return resolve(flag, dev, System.getenv(), System.getProperty(PROPERTY), System.getProperty("user.home", "."));
    }

    /**
     * Where Arana kept its config before 0.1 moved it to {@code ~/.arana}: {@code $XDG_CONFIG_HOME/arana}, else
     * {@code ~/.config/arana}.
     */
    public static Path legacy(Map<String, String> env, String home) {
        String xdg = env.get("XDG_CONFIG_HOME");
        Path base = xdg != null && !xdg.isBlank() ? Path.of(xdg) : Path.of(home, ".config");
        return base.resolve("arana");
    }

    /**
     * Copies the old config folder into {@code dir} once: only when {@code dir} does not exist yet and {@code legacy}
     * does. The old folder is left as it is. Returns whether anything was copied. Never on the FX thread.
     */
    public static boolean migrate(Path legacy, Path dir) {
        if (Files.exists(dir) || !Files.isDirectory(legacy)) {
            return false;
        }
        try {
            Files.walkFileTree(legacy, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(Path d, BasicFileAttributes attrs) throws IOException {
                    Files.createDirectories(dir.resolve(legacy.relativize(d).toString()));
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    Files.copy(file, dir.resolve(legacy.relativize(file).toString()));
                    return FileVisitResult.CONTINUE;
                }
            });
            LOG.info("Copied the config folder " + legacy + " to " + dir);
            return true;
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Could not copy the config folder " + legacy + " to " + dir, e);
            return false;
        }
    }

    /** {@link #migrate} from this user's old folder, when {@code dir} is the default one. */
    public static void migrateDefault(Path dir) {
        String home = System.getProperty("user.home", ".");
        if (dir.equals(Path.of(home, ".arana"))) {
            migrate(legacy(System.getenv(), home), dir);
        }
    }
}
