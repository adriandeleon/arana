package app.arana;

import app.arana.cli.CommandLine;
import app.arana.run.AppState;

import com.editora.http.HttpCli;
import com.editora.http.HttpClientService;
import com.editora.http.support.ConfigManager;
import com.editora.http.support.Messages;

import java.io.PrintStream;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import javafx.application.Application;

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

    private Main() {}

    public static void main(String[] args) {
        // Before any java.net.http use: a .http request may set its own Host header, as in Editora.
        HttpClientService.allowHostHeader();
        int code = run(args, System.out, System.err);
        if (code != LAUNCH) {
            System.exit(code);
        }
        Messages.init("en");
        PautaConformance.exceptions(); // read and parsed here, off the FX thread: About and the Pauta window parse nothing
        Application.launch(AranaApp.class);
    }

    /** Handles the command line; returns an exit status, or {@link #LAUNCH} to start the app. */
    static int run(String[] args, PrintStream out, PrintStream err) {
        if (args.length > 0 && CLI.contains(args[0])) {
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
        folders = cli.folders();
        return LAUNCH;
    }
}
