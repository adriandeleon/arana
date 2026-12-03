# Architecture

One JPMS module, `app.arana`, over one engine. The rule of thumb: **the `.http` file is the source of
truth, the engine decides what it means, and Arana is a form over it.** Anything about how a `.http` file
is parsed, resolved, run or recorded belongs to `editora-http`, not here.

## The engine boundary

`editora-http` (module `com.editora.http`) is the engine Editora uses: parsing and layout (`HttpLayout`,
`HttpFile`), environments and variables (`HttpEnvironments`, `RunEnvironment`), secrets and script trust
(`SecretGate`), JavaScript handlers through Node.js, sending (`HttpClientService`), response history
(`com.editora.http.history`), cURL import and export, and the command-line runner (`HttpCli`). Arana pins a
release of it (`editora-http.version` in `pom.xml`), vendored in `m2-repo/`. Arana never forks its
behavior: a change there is made in `editora-http`, released, and pinned here. To try an unreleased
engine, `mvn install` a snapshot in `../editora-http` and pass `-Deditora-http.version=<its version>`.

## Packages

| Package | What | Key classes |
|---|---|---|
| `app.arana` | Entry point and identity | `Main` (the command line, then `Application.launch`), `AranaApp`, `AppInfo` (version, commit, Pauta edition from `build-info.properties`), `Os` (the one class that reads `os.name`; tests run as another OS with `Os.override` or `-Darana.os`), `DebugLog` (every `java.util.logging` record and uncaught exception, in a bounded buffer and in `arana-session.log`), `PautaConformance` (the exceptions in `pauta.json` and the conformance computed from them) |
| `cli` | The command line, pure | `CommandLine` (`--help`, `--version`, `--report`, `--config-dir`, `--dev`, folders; no toolkit, no I/O) |
| `config` | Where the config folder is | `ConfigDir` (the one resolver, and the one-time copy from the old folder) |
| `doc` | The files, pure of JavaFX | `HttpDocument` (one file's lines, its requests as the engine lays them out, line replacements, undo, save jobs; files over 10 MB are refused), `Relayout` (lays out only the sections an edit touched, with the variables each later request inherits), `RequestForm` (one request's editable parts, read from and written back to its lines), `Sections` (directives, `###` titles, `# @name`), `Workspace` (a folder of `.http`/`.rest` files), `FolderWatcher` (file-system events on a thread of its own) |
| `keys` | Keymaps and bindings (KBD-09, KBD-11, KBD-21) | `KeyStroke` (one key in CUA or Emacs notation), `Keymap` (a bundled `keymaps/<id>.json`: `cua`, `emacs`, `intellij`, `vscode`, `sublime`; its `.mac.json` on macOS), `Keybindings` (the keymap, then the user's own bindings on top; a chord may run several commands, the first that can wins) |
| `i18n` | The message catalog (KBD-03, INTL-01) | `Catalog` (`app/arana/i18n/messages.properties` and its five translations: every string the UI shows) |
| `instance` | One Arana per config folder (CLI-07) | `SingleInstance` (a Unix-domain socket in the config folder; `AranaApp.init` listens, `Main` hands a second launch's folders over and exits unless `--new-instance`) |
| `run` | Running and remembering | `Runner` (sends through the engine as Editora does: env lookup, one chaining session per file, the secret and script questions), `History` (per-file history in Editora's files, on its own thread), `Io` (the one background thread for file work, and `Io.then` back to the FX thread), `Doctor` (DIAG-07: Node.js, Java, JavaFX and the folders Arana reads and writes, each OK, a warning or failed with its fix; it starts `node`, so it runs off the FX thread), `AppState` (Arana's own settings and window state), `ConfigBackup` (Export and Import Configuration: a timestamped `.zip` of the config folder, read back with size, path and version checks, applied by part) |
| `report` | Report a Problem, pure of JavaFX | `ProblemReport` (the report and the prefilled `bug_report.yml` link, with the report left out past 7,500 characters), `Redactor` (home paths, user and host names, e-mail, credentials, tokens, IPs), `ReportCommand` (`--report`), `Browser` (opens a link without the toolkit) |
| `update` | The update check, pure of JavaFX | `UpdateService` (GitHub's `releases/latest`, blocking, run off the FX thread), `UpdateCheck` (parsing, version order, once a day) |
| `ui` | Everything JavaFX | see below |

## Start-up

1. `Main.main` installs `DebugLog` first, allows a request's own `Host` header before any `java.net.http`
   use (`HttpClientService.allowHostHeader`), then handles the command line. `arana http …` and `arana run …`
   go straight to the engine's `HttpCli` and exit with its status; `--help`, `--version`, `--report` and an
   unknown option (status 2) answer and exit; anything else launches the app.
2. Before `launch`, still off the FX thread, `main` resolves the config folder (`ConfigDir`), copies the old
   one the first time, attaches the session log file there, reads `settings.json` and `session.json` (`AppState.load`),
   starts the message catalog in the chosen language (or the system's, else English), sets the locale that
   formats dates and numbers (INTL-14), initialises the engine's messages in the same language and reads
   `pauta.json`, so the FX thread reads no file at start.
3. `AranaApp.start` takes the state `main` read, builds `MainWindow` and shows it. Which folder to open (the one named,
   else the last one) is decided off the FX thread, then `MainWindow.openFolder` scans it in the background
   and starts a `FolderWatcher`.
4. `-Darana.tour=<dir>` runs `MainWindow.runTour` once the folder is shown: it drives the app through its
   commands, saves a PNG at each step and quits.
5. Quit (`Ctrl+Q`, File → Quit or the window's close request) is one method, `MainWindow.quit`: it asks
   about edits that clash with a change on disk, closes dialogs, makes the last save and releases the
   window's timers, watcher, workers and listeners.

## The UI package

- `MainWindow`: the window (top bar with the menu bar, sidebar, request and response panes, status bar,
  palette overlay), and `registerCommands`, where every command is registered. It owns the open
  `Workspace`, the `Runner` and the `History`, and the generation counters that drop late answers.
- `Commands`: the one registry. A command has an id (`request.send`), a category, a title, an optional
  key (`KeyCombination` syntax, `Shortcut+Enter`) and an enabled supplier. One scene-wide key filter runs
  the first enabled command whose key matches, so a shortcut works wherever focus is; it is suspended
  while the palette is open.
- `AppMenus`: the menu bar, built from the registry. Every row is a command with its title, chord and
  enabled state read when its menu opens; no row has an accelerator of its own. On macOS the system menu
  bar is used.
- `CommandPalette`: one search box over commands, requests (`#`) and environments (`@`), with a
  subsequence match.
- `Sidebar`: the workspace's files and requests; it refreshes once per pass through a pending flag.
- `RequestPane` and `KeyValueEditor`: the form. Edits are queued per field and committed to the
  `HttpDocument` when typing pauses (`RequestPane.COMMIT_DELAY`); anything that reads the file calls
  `flushEdits` first. `KeyValueEditor` builds at most `MAX_ROWS` header or param rows.
- `ResponsePane`, `Highlight`, `Json`: the response (body, headers, tests, the request sent, notes, Run
  All's results). Formatting and highlighting run off the FX thread; `Highlight` is a single pass that
  emits `.hl-*` style classes for RichTextFX.
- `Dialogs`: every question Arana asks: `confirm` (red action, Cancel the default), the secrets and
  scripts trust questions, the environment editor, the unsaved-edits choice at quit.
- `SettingsWindow`: pages with icons, a search above them (`SettingsSearch` ranks a row by title, then
  description and visible text, then page and keywords; whole words above word starts), rows that apply and
  save each change as it is made. Each setting row names the palette command that changes it.
- Diagnostics: every message goes through `MainWindow.echo`, which styles the status bar's echo area by
  severity and adds it to `MessageLog` (bounded, in memory). `MessageLogView` is its card above the status bar,
  shown through `OverlayHost` (an in-scene card, never a `Popup`). `DebugLogWindow` is modeless;
  `ReportProblemWindow` shows the redacted report; `DoctorWindow` shows the Doctor's rows, run on a thread of
  its own. `UpdateCoordinator` runs the check once a session, five
  seconds after the first frame, and tells the status bar and About what it found.
- Narrow windows (INTL-04): rows wrap rather than cut. A list or tree cell that wraps is as wide as its list
  (`setPrefWidth(0)`) and measures its height at the width its graphic really gets; `Wrapping` holds the
  table cell that does the same and the tip that ends a bar of buttons or moves under it when it no longer fits.
  `NarrowWindowFxTest` opens the window 1024 px wide in German and fails on any label drawn with an ellipsis.
- Start-up builds only what the first window shows (PERF-14): the palette (`MainWindow.palette()`), the
  Message Log card, each request tab's content (on first selection) and the response's result, running and
  Run All views (on first show) come when first used.
- `Appearance`: the theme, Caret & Ink (`editora-light.css` and `editora-dark.css`, Editora's AtlantaFX themes
  copied unchanged; System follows `Platform.getPreferences().colorSchemeProperty()`; High contrast lays
  `high-contrast.css` over Caret & Ink Dark, and Windows' `Windows.SPI.HighContrast` preference turns it on while it is
  set) and the UI zoom:
  at any zoom but 100% the theme and `arana.css` are swapped for copies with every `px` multiplied, built off the
  FX thread (`AranaApp.init` for the saved zoom); sizes fixed in code bind to `Appearance.factor()`. On Windows
  and Linux the main window is `StageStyle.EXTENDED` with the menus in a `HeaderBar` when the platform supports it
  and `titleBarMenus` is on.
- `FindBar`: the find bar over a text (Pauta's find bar template): a row above the text, never a popup. A
  `Target` adapts a `TextInputControl` or the response body's `CodeArea` (which marks every match near the
  active one with `.find-match` / `.find-current` style classes). Searches run off the FX thread through
  `LatestOnly`, wait for typing to pause (`Debounce`) and narrow a growing query in place (`TextSearch`).
  `find.show` (`Ctrl+F`) opens the bar over the text in hand; `Commands.setYield` leaves Enter and Esc in a
  find field to the bar. The Debug Log window binds `Ctrl+F` itself (`debugLog.find`).
- `AboutDialog`, `PautaWindow`, `PautaPage` (generates `docs/pauta.md`): after Pauta's templates.
- `FxBatcher`: hands items from other threads to the FX thread in batches at least 16 ms apart.
- `Icons`, `Methods`: names for icon-only buttons, colored method badges (`GRAPHQL` among them).

## How things flow

- **A form edit**: `RequestPane` queues the edit; when typing pauses it builds the request's lines through
  `RequestForm` and calls `HttpDocument.replaceLines` for that request alone. The document re-lays out its
  requests with `HttpLayout` and notifies its listeners. `MainWindow`'s autosave waits for a pause, takes a
  `SaveJob` on the FX thread and writes it on `Io` (staged and moved into place), checking first that the
  file did not change on disk since it was read.
- **A send**: `request.send` → `Runner`, which reads the env files off the FX thread, asks the trust
  questions through `Runner.Prompts` (the worker waits for the answer on the FX thread), and sends through
  `HttpClientService`, whose results arrive on the FX thread. The exchange is recorded in `History`. Run All
  uses a second service whose progress goes into an `FxBatcher`.
- **A change on disk**: `FolderWatcher` (thread `arana-watch`) → `FxBatcher` → `MainWindow.onDiskChanges`,
  which flushes pending edits, reads changed files on `Io` and applies them unless the user has unsaved
  edits there. A changed env file makes the `Runner` forget its cached environments.
- **History**: `History` reads and saves on its own thread (`arana-history`) through the engine's
  `HttpHistory`, which takes a file lock and merges with what is on disk, so Arana and Editora never drop
  each other's entries.

## Config folder

`ConfigDir.resolve` decides it, in this order: `--config-dir <dir>`, `--dev` (`~/.arana-dev`),
`ARANA_CONFIG_DIR`, the `arana.configDir` system property (the tests use it), then `~/.arana`. When the
default `~/.arana` does not exist yet, the first run copies the old folder (`$XDG_CONFIG_HOME/arana`, else
`~/.config/arana`) into it and leaves the old one as it was.

It holds:

- `settings.json` and `session.json` (`AppState`, SET-08): one object in memory, two files on disk.
  `session.json` holds the keys in `AppState.SESSION_KEYS` (the window's size, place and maximized state, the
  dividers, whether the sidebar shows, the last folder and request, the recent folders, the environment chosen for
  files with no history yet, the last update check); `settings.json` holds the rest, what Settings changes and
  the trusted folders. Each carries `schemaVersion`, with one step per older version in `AppState.MIGRATIONS`
  (version 2 turned `darkMode` into `theme`, which can also be `system`); every value is clamped to its range as it
  is read. A file from a newer Arana is kept as `<file>.v<n>.bak` and a damaged one as `<file>.corrupt.bak`, and
  that file's part loads its defaults. A `state.json` from before the split is divided into the two on the first
  run and kept as `state.json.split.bak`.
- `arana.lock`, the advisory lock that tells a second Arana on the folder it isn't alone (CLI-08).
- `arana-session.log` (`DebugLog`), and the previous run's as `arana-session.prev.log`.
- The engine's Node.js script cache (`arana http` points the engine's `ConfigManager` here).

Response history is not there by default: it is shared with Editora in `~/.editora/http-history/` (or
`$EDITORA_CONFIG_DIR`). Settings → History moves it to Arana's own folder. The `.http` files and
`http-client*.env.json` hold everything else.
