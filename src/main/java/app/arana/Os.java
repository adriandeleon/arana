package app.arana;

import java.util.Locale;

import org.jspecify.annotations.Nullable;

/**
 * Which OS the app runs on (OS-02): the one class that reads {@code os.name}. Every other class asks here, so the
 * places that differ by OS are the callers of these methods. Tests can run as any OS through {@link #override} or
 * the {@code arana.os} system property. Adapted from the Pauta app template's {@code Os}.
 */
public final class Os {

    /** The three OSes the app is built for. */
    public enum Kind {
        WINDOWS,
        MAC,
        LINUX
    }

    /** A system property that runs the app as another OS: {@code windows}, {@code mac} or {@code linux}. */
    public static final String PROPERTY = "arana.os";

    private static volatile @Nullable Kind override;

    private Os() {}

    /** The OS's own name, version and architecture, for About, the environment block and a problem report. */
    public static String description() {
        return System.getProperty("os.name", "") + " " + System.getProperty("os.version", "") + " ("
                + System.getProperty("os.arch", "") + ")";
    }

    /** The OS this run behaves as: the override, else the property, else the one it runs on. */
    public static Kind current() {
        Kind forced = override;
        if (forced != null) {
            return forced;
        }
        String property = System.getProperty(PROPERTY);
        if (property != null && !property.isBlank()) {
            return parse(property);
        }
        return parse(System.getProperty("os.name", ""));
    }

    /** {@code Mac OS X} and {@code mac} are MAC, {@code Windows 11} and {@code windows} WINDOWS, the rest LINUX. */
    static Kind parse(String name) {
        String os = name.toLowerCase(Locale.ROOT);
        if (os.startsWith("mac")) {
            return Kind.MAC;
        }
        if (os.startsWith("windows")) {
            return Kind.WINDOWS;
        }
        return Kind.LINUX;
    }

    public static boolean isWindows() {
        return current() == Kind.WINDOWS;
    }

    public static boolean isMac() {
        return current() == Kind.MAC;
    }

    public static boolean isLinux() {
        return current() == Kind.LINUX;
    }

    /** For tests: behave as {@code kind} until reset with {@code null}. */
    public static void override(@Nullable Kind kind) {
        override = kind;
    }
}
