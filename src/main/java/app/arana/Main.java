package app.arana;

import app.arana.run.AppState;

import com.editora.http.HttpCli;
import com.editora.http.HttpClientService;
import com.editora.http.support.ConfigManager;
import com.editora.http.support.Messages;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

import javafx.application.Application;

/**
 * Entry point. {@code arana http [options] FILE...} (or {@code arana run …}) runs .http files on the command line
 * with Editora's runner — same options, output, JUnit report and exit codes as {@code editora http}; anything else
 * starts the desktop app.
 */
public final class Main {

    private static final Set<String> CLI = Set.of("http", "run");

    private Main() {}

    public static void main(String[] args) {
        // Before any java.net.http use: a .http request may set its own Host header, as in Editora.
        HttpClientService.allowHostHeader();
        if (args.length > 0 && CLI.contains(args[0])) {
            ConfigManager.useConfigDir(AppState.configDir()); // the Node script cache lives under Arana's config
            List<String> rest = Arrays.asList(args).subList(1, args.length);
            System.exit(HttpCli.main("arana " + args[0], rest));
        }
        if (args.length > 0 && (args[0].equals("--help") || args[0].equals("-h"))) {
            System.out.println("""
                    Usage: arana [FOLDER]                 open the desktop app on a folder of .http files
                           arana http [options] FILE...   run .http files from the command line
                           arana http --help              command-line options""");
            return;
        }
        Messages.init("en");
        Application.launch(AranaApp.class, args);
    }
}
