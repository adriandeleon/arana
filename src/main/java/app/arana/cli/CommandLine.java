package app.arana.cli;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * Arana's command line, parsed before the toolkit starts (CLI-01, CLI-12). Pure: no toolkit, no I/O, so
 * {@code --help} and {@code --version} work without a display and every case is unit-tested. Adapted from the
 * Pauta app template's {@code cli/CommandLine}.
 *
 * <p>{@code arana http …} and {@code arana run …} are a subcommand with options of their own (the .http runner);
 * {@code Main} hands them on before this parser runs.
 *
 * @param report    whether {@code --report} asked for a problem report instead of the app (CLI-05)
 * @param folders   the folders or .http files named, to open (a lone {@code -} and everything after {@code --} is one)
 * @param configDir the folder {@code --config-dir} named, or null (CLI-02)
 * @param dev       whether {@code --dev} asked for {@code ~/.arana-dev} (CLI-02)
 * @param newInstance whether {@code --new-instance} asked for a second process instead of a hand-off (CLI-07)
 * @param noSession whether {@code --no-session} asked to start without the last folder and request (CLI-04)
 * @param error     why the arguments were rejected, or null
 */
public record CommandLine(
        boolean help,
        boolean version,
        boolean report,
        List<String> folders,
        @Nullable String configDir,
        boolean dev,
        boolean newInstance,
        boolean noSession,
        @Nullable String error) {

    private static CommandLine refused(String why) {
        return new CommandLine(false, false, false, List.of(), null, false, false, false, why);
    }

    public static CommandLine parse(String[] args) {
        boolean help = false;
        boolean version = false;
        boolean report = false;
        String configDir = null;
        boolean dev = false;
        boolean newInstance = false;
        boolean noSession = false;
        List<String> folders = new ArrayList<>();
        boolean onlyFiles = false;
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            if (onlyFiles || !arg.startsWith("-") || arg.equals("-")) {
                folders.add(arg);
                continue;
            }
            switch (arg) {
                case "--" -> onlyFiles = true;
                case "-h", "--help" -> help = true;
                case "-v", "-V", "--version" -> version = true;
                case "--dev" -> dev = true;
                case "--report" -> report = true;
                case "--new-instance" -> newInstance = true;
                case "--no-session" -> noSession = true;
                case "--config-dir" -> {
                    if (i + 1 >= args.length || args[i + 1].isBlank()) {
                        return refused("--config-dir needs a folder");
                    }
                    configDir = args[++i];
                }
                // JVM options a launcher can leave among the program's arguments: skipped with their value,
                // never refused, never taken for a folder.
                case "--add-exports", "--add-opens", "-p" -> i++;
                default -> {
                    if (arg.startsWith("--add-exports=") || arg.startsWith("--add-opens=")) {
                        continue;
                    }
                    if (arg.startsWith("--config-dir=")) {
                        configDir = arg.substring("--config-dir=".length());
                        if (configDir.isBlank()) {
                            return refused("--config-dir needs a folder");
                        }
                        continue;
                    }
                    return refused("unknown option " + arg);
                }
            }
        }
        return new CommandLine(
                help, version, report, List.copyOf(folders), configDir, dev, newInstance, noSession, null);
    }

    /** The {@code --help} text. Plain English, not translated. */
    public static String usage() {
        return """
                Usage: arana [options] [files…]
                       arana http [options] FILE...

                A keyboard-first desktop HTTP client for .http files, compatible with Editora.
                files… are .http files to open, or a folder of them; with none, the last folder.
                Arana shows one folder at a time: the first file's, with that file's request open.

                Options:
                  -h, --help        Show this help and exit
                  -v, -V, --version Show the version and exit
                  --config-dir DIR  Keep settings in DIR instead of ~/.arana
                  --dev             Keep settings in ~/.arana-dev
                  --new-instance    Start a second Arana instead of handing the folder to the one
                                    already running
                  --no-session      Start without reopening the last folder and request
                  --report          Write a problem report to this folder and open a GitHub issue,
                                    without starting the app
                  --                Treat every following argument as a folder or file

                The config folder is ~/.arana, or ARANA_CONFIG_DIR when it is set.

                Commands:
                  http, run         Run .http files from the command line (`arana http --help`)
                """;
    }
}
