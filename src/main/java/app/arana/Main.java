package app.arana;

import java.io.PrintStream;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import javafx.application.Application;

import app.arana.cli.CommandLine;
import app.arana.config.ConfigDir;
import app.arana.i18n.Catalog;
import app.arana.instance.SingleInstance;
import app.arana.report.Browser;
import app.arana.report.ReportCommand;
import app.arana.run.AppState;
import com.editora.http.HttpCli;
import com.editora.http.HttpClientService;
import com.editora.http.support.ConfigManager;
import com.editora.http.support.Messages;

/**
 * Entry point. {@code arana http [options] FILE...} (or {@code arana run …}) runs .http files on the command line
 * with Editora's runner — same options, output, JUnit report and exit codes as {@code editora http}. Otherwise the
 * command line is parsed before the toolkit starts: {@code --help} and {@code --version} print and exit, an
 * unknown option exits with status 2, and anything else starts the desktop app.
 */
public final class Main {

    static final int LAUNCH = -1;
    private static final Set<String> CLI = Set.of("http", "run");

    /** The folders or files named on the command line, for {@link AranaApp} (set once, before launch). */
    static volatile List<String> folders = List.of();

    /** The saved state, read before launch so the FX thread reads no file (PERF-01). */
    static volatile AppState state = new AppState();

    /** The config folder's advisory lock (CLI-08), kept referenced so it lives as long as the process. */
    static app.arana.instance.@org.jspecify.annotations.Nullable ConfigLock configLock;

    /** The settings being read while the toolkit starts (PERF-16), or null when nothing started a read. */
    static volatile java.util.concurrent.@org.jspecify.annotations.Nullable CompletableFuture<AppState> reading;

    /**
     * Takes the settings the read started in {@link #main} gave, then starts the language they choose (INTL-14): the
     * menus' language, the locale that formats dates and numbers as the JVM's default, and the engine's messages.
     * Called once, from {@code AranaApp.init}, before any window.
     */
    static void settingsRead() {
        var read = reading;
        if (read != null) {
            state = read.join();
            reading = null;
        }
        Catalog.start(state.language);
        Messages.init(Catalog.current());
        StartupMarks.mark("prepared"); // PERF-19
    }

    /** Whether {@code --no-session} asked to start without the last folder and request (CLI-04). */
    static volatile boolean noSession;

    /** Whether {@code --new-instance} asked for a second process: it then neither hands off nor listens. */
    static volatile boolean newInstance;

    private static List<String> absolute(List<String> args) {
        return args.stream()
                .map(a -> a.equals("-")
                        ? a
                        : Path.of(a).toAbsolutePath().normalize().toString())
                .toList();
    }

    private Main() {}

    public static void main(String[] args) {
        // CLI-09: before any AWT class loads. Arana has no tray, dock badge or AWT file handler; the tour's PNGs
        // (ImageIO) work headless too.
        System.setProperty("java.awt.headless", "true");
        StartupMarks.mark("main"); // PERF-19
        // First: every log record and uncaught exception from here on reaches the Debug Log (DIAG-02, DIAG-04).
        DebugLog.install();
        // Before any java.net.http use: a .http request may set its own Host header, as in Editora.
        HttpClientService.allowHostHeader();
        int code = run(args, System.out, System.err);
        if (code != LAUNCH) {
            System.exit(code);
        }
        Path dir = AppState.configDir();
        ConfigDir.migrateDefault(dir); // the first run after the move to ~/.arana copies ~/.config/arana (SET-07)
        DebugLog.attachFile(dir);
        // CLI-08: held for the process's life; a second Arana on this folder (--new-instance) is told it isn't alone.
        configLock = app.arana.instance.ConfigLock.take(dir);
        // PERF-16: the settings are read on a thread of their own, while the toolkit starts; AranaApp.init takes the
        // result. The Pauta exceptions are read there too, so About and the Pauta window parse nothing on the FX
        // thread.
        reading = java.util.concurrent.CompletableFuture.supplyAsync(
                () -> {
                    AppState read = AppState.load();
                    PautaConformance.exceptions();
                    return read;
                },
                r -> {
                    Thread t = new Thread(r, "arana-config-read");
                    t.setDaemon(true);
                    t.start();
                });
        Application.launch(AranaApp.class);
    }

    /** Handles the command line; returns an exit status, or {@link #LAUNCH} to start the app. */
    static int run(String[] args, PrintStream out, PrintStream err) {
        if (args.length > 0 && CLI.contains(args[0])) {
            ConfigDir.migrateDefault(AppState.configDir());
            ConfigManager.useConfigDir(AppState.configDir()); // the Node script cache lives under Arana's config
            List<String> rest = Arrays.asList(args).subList(1, args.length);
            return HttpCli.main("arana " + args[0], rest);
        }
        CommandLine cli = CommandLine.parse(args);
        if (cli.error() != null) {
            err.println("arana: " + cli.error());
            err.println("Run 'arana --help' for usage.");
            return 2;
        }
        if (cli.help()) {
            out.print(CommandLine.usage());
            return 0;
        }
        if (cli.version()) {
            out.println(AppInfo.NAME + " " + AppInfo.VERSION);
            return 0;
        }
        AppState.useConfigDir(ConfigDir.resolve(cli.configDir(), cli.dev())); // CLI-02, SET-07
        if (cli.report()) {
            // CLI-05: the report for when the app won't start, written here without the toolkit.
            return ReportCommand.run(AppState.configDir(), Path.of("").toAbsolutePath(), out, Browser::open);
        }
        folders = cli.folders();
        newInstance = cli.newInstance();
        noSession = cli.noSession();
        // CLI-07: one Arana per config folder. A second launch hands its folders to the running one and exits;
        // the paths go absolute, since the running app has a working folder of its own.
        if (!newInstance && SingleInstance.handOff(AppState.configDir(), absolute(folders))) {
            out.println(AppInfo.NAME + " is already running: it has the folder.");
            return 0;
        }
        return LAUNCH;
    }
}
