package app.arana.run;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.jspecify.annotations.Nullable;

import static app.arana.i18n.Catalog.tr;

/**
 * The Doctor (DIAG-07): what Arana depends on outside itself, each with a status and, for a problem, what to do about
 * it and where to read more. Node.js (request scripts), the Java and JavaFX Arana runs on, the folders it writes its
 * settings and history to, and the open folder. It reads the disk and starts {@code node}: run it off the FX thread.
 */
public final class Doctor {

    /** A row's verdict: works, works without something, or does not work. */
    public enum Status {
        OK,
        WARNING,
        FAILED
    }

    /** One row: what was checked, how it went, what was found, and the fix and its link for a problem. */
    public record Check(
            String name,
            Status status,
            String detail,
            @Nullable String fix,
            @Nullable String link) {}

    /** The oldest Java Arana runs on. */
    static final int JAVA = 25;

    static final String NODE_DOWNLOAD = "https://nodejs.org/";
    static final String JAVA_DOWNLOAD = "https://adoptium.net/";

    /** How long {@code node --version} may take before the row says it would not run. */
    private static final long VERSION_SECONDS = 5;

    private Doctor() {}

    /**
     * Every check, in order: the Node.js Settings names (or the one on the PATH when it names none), Java, JavaFX,
     * the config and history folders, and {@code folder} when one is open.
     */
    public static List<Check> run(String nodePath, Path configDir, Path historyDir, @Nullable Path folder) {
        List<Check> checks = new ArrayList<>();
        checks.add(node(
                nodePath,
                com.editora.http.support.ProcessRunner.resolveExecutable(List.of("node"))
                        .getFirst()));
        checks.add(java(Runtime.version().feature()));
        String javafx = System.getProperty("javafx.runtime.version");
        checks.add(new Check(
                "JavaFX",
                javafx == null ? Status.WARNING : Status.OK,
                javafx == null ? tr("doctor.javafx.notStarted") : javafx,
                null,
                null));
        boolean config = writable(configDir);
        checks.add(new Check(
                tr("doctor.config"),
                config ? Status.OK : Status.FAILED,
                shown(configDir),
                config ? null : tr("doctor.config.fix"),
                null));
        boolean history = writable(historyDir);
        checks.add(new Check(
                tr("doctor.history"),
                history ? Status.OK : Status.FAILED,
                shown(historyDir),
                history ? null : tr("doctor.history.fix"),
                null));
        if (folder != null) {
            boolean readable = Files.isDirectory(folder) && Files.isReadable(folder);
            checks.add(new Check(
                    tr("doctor.folder"),
                    readable ? Status.OK : Status.FAILED,
                    shown(folder),
                    readable ? null : tr("doctor.folder.fix"),
                    null));
        }
        return List.copyOf(checks);
    }

    /**
     * Node.js: the program Settings names, or {@code onPath} (what a PATH search for {@code node} returned, the bare
     * name when it found none). Missing from the PATH is a warning, since only request scripts need it; a chosen path
     * that is no program, or a program that won't say its version, fails.
     */
    static Check node(String nodePath, String onPath) {
        String chosen = nodePath.strip();
        if (chosen.isEmpty() && onPath.equals("node")) {
            return new Check(
                    "Node.js", Status.WARNING, tr("doctor.node.notFound"), tr("doctor.node.install"), NODE_DOWNLOAD);
        }
        if (!chosen.isEmpty() && !isProgram(chosen)) {
            return new Check(
                    "Node.js",
                    Status.FAILED,
                    tr("doctor.node.notAProgram", chosen),
                    tr("doctor.node.choose"),
                    NODE_DOWNLOAD);
        }
        String exe = chosen.isEmpty() ? onPath : chosen;
        String version = version(exe);
        return version == null
                ? new Check(
                        "Node.js",
                        Status.FAILED,
                        tr("doctor.node.wontRun", exe),
                        tr("doctor.node.reinstall"),
                        NODE_DOWNLOAD)
                : new Check("Node.js", Status.OK, version + " · " + exe, null, null);
    }

    /** Java: the version and vendor, failed below {@link #JAVA} with where to get a newer one. */
    static Check java(int feature) {
        boolean ok = feature >= JAVA;
        return new Check(
                "Java",
                ok ? Status.OK : Status.FAILED,
                System.getProperty("java.version") + " (" + System.getProperty("java.vendor") + ")",
                ok ? null : tr("doctor.java.fix", JAVA),
                ok ? null : JAVA_DOWNLOAD);
    }

    /**
     * Whether {@code typed} names a program: a path to an executable file, or a name found on the PATH. Blocking:
     * off the FX thread.
     */
    public static boolean isProgram(String typed) {
        if (typed.contains("/") || typed.contains("\\")) {
            Path p = Path.of(typed);
            return Files.isRegularFile(p) && Files.isExecutable(p);
        }
        return !com.editora.http.support.ProcessRunner.resolveExecutable(List.of(typed))
                .getFirst()
                .equals(typed);
    }

    /** What {@code exe --version} prints, or null when it does not start, fails, or takes too long. */
    static @Nullable String version(String exe) {
        try {
            Process p = new ProcessBuilder(exe, "--version")
                    .redirectErrorStream(true)
                    .start();
            p.getOutputStream().close();
            if (!p.waitFor(VERSION_SECONDS, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return null;
            }
            String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
            return p.exitValue() == 0 && !out.isEmpty()
                    ? out.lines().findFirst().orElse(out)
                    : null;
        } catch (IOException e) {
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    /** A folder Arana can write to, or one it can create: the nearest folder that exists is writable. */
    static boolean writable(Path dir) {
        Path at = dir.toAbsolutePath();
        while (at != null && !Files.exists(at)) {
            at = at.getParent();
        }
        return at != null && Files.isDirectory(at) && Files.isWritable(at);
    }

    /** A path as the rows show it: the home folder as {@code ~}. */
    static String shown(Path path) {
        String home = System.getProperty("user.home");
        String s = path.toAbsolutePath().toString();
        return home != null && !home.isEmpty() && s.startsWith(home) ? "~" + s.substring(home.length()) : s;
    }
}
