# Changelog

All notable changes to Arana are documented in this file.

The format is based on [Keep a Changelog 1.1](https://keepachangelog.com/en/1.1.0/), and this project
adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html). Each entry opens with a bold
one-line summary written for users.

## [Unreleased]

## [0.1.0] - 2026-12-03

The first release of Arana, a keyboard-first desktop HTTP client for `.http` files. It opens each request as a
form, sends it, and writes back only the lines you change, so comments, scripts and spacing stay as they were.
It shares its engine, environments and response history with Editora.

- **Send, cancel and Run All,** with `@assert` checks and JavaScript handlers, and GraphQL requests.
- **Environments** from `http-client.env.json` and `http-client.private.env.json`, chosen per file and edited
  in the app.
- **Every action is a command** in one palette, with the CUA, Emacs, IntelliJ, VS Code and Sublime Text keymaps.
- **`arana http`** runs the same files from a terminal or CI, with a JUnit report.
- **Six languages,** light, dark and high-contrast themes, and a Doctor, Debug Log and Report a Problem for
  when something goes wrong.

### Added

- **Edit `.http` files through a form.** Method, URL, params, headers, body, auth, options, scripts and the
  request's source, each in its own tab (`Ctrl+1` … `Ctrl+7`). Only the lines an edit touches are rewritten,
  so comments, scripts and spacing stay as they were, and the file stays what Editora reads.
- **GraphQL requests.** Choose GRAPHQL in the method list and the Body tab, now called Query, shows the query
  above its variables (JSON), with a divider between them; Format JSON lays out the variables. The file keeps
  the JetBrains form Editora reads, the query then a blank line and the variables, and the request goes out as
  a JSON `POST`. Queries and mutations only: a subscription needs a WebSocket and is not sent.
- **A sidebar of your files and their requests.** Enter opens a request, Space sends it, F2 renames it and
  Delete deletes it; new, duplicate, move up and move down are commands with keys too.
- **A command palette over everything.** `Ctrl+K` searches commands, requests and environments at once;
  `Ctrl+Shift+P` lists commands only, `Ctrl+P` goes to a request and `Ctrl+E` chooses an environment.
- **Environments from `http-client.env.json` and `http-client.private.env.json`,** chosen per file and
  edited in the app (`Ctrl+Shift+E`).
- **Send, cancel and Run All.** `Ctrl+Enter` sends, Esc cancels, and `Ctrl+Shift+Enter` runs every request
  in the file with its progress and results in one list. Secrets (`$env`, `$dotenv`) and Node.js scripts
  ask before they are used, once or for the whole folder.
- **Response history shared with Editora.** The last 10 responses of each file, in Editora's history files,
  so what you run in either app shows up in both; `Ctrl+H` lists them. Credential headers and secrets are
  masked before anything is saved, and `# @no-log` requests are never saved.
- **Highlighted JSON, XML and HTML responses,** with line numbers and wrapping you set in Settings.
- **Settings (`Ctrl+,`) that apply as you change them:** theme, code font size, response wrap, line numbers,
  the Node.js path and script timeout, history sharing, trusted folders, and a list of every shortcut.
- **`arana http`, the command-line runner,** with the same options, output, JUnit report and exit codes as
  `editora http`.
- **A menu bar:** File, Edit, Request, Response, Environment, View and Help, each row a command with its
  shortcut. F10 or Alt opens it; on macOS the system menu bar is used.
- **About Arana and a Pauta Conformance window** (Help menu) show the version, the build, the Pauta edition
  Arana works toward (6.2.0) and every rule it does not meet yet. Copy details copies the environment block
  for a bug report.
- **`--help` and `--version`.** An unknown option stops with status 2 and says how to get help.
- **Undo a removed header or param row** with `Ctrl+Alt+Z`.
- **Files changed by another program are picked up as they change** (Editora, git), unless you have unsaved
  edits there; Reload (`Ctrl+R`) reads every file again.
- **The Inter typeface,** bundled and used across the window, dialogs and tooltips.
- **Keymaps and your own shortcuts.** Settings → Keyboard picks the CUA or the Emacs keymap (`C-x C-s`,
  `C-s`, `M-x`), and changes any command's shortcut or gives it the keymap's back; a shortcut that another
  command has is named before you take it. macOS gets its own CUA keymap: Cmd for Ctrl, and other keys where
  macOS keeps the chord (History is `Cmd+Y`, since `Cmd+H` hides the app). Your shortcuts are kept, exported
  and imported with your settings.
- **The palette lists every command,** greyed when it can't run right now, and the line under the list says
  what the selected command does, or why it can't run ("Open a request first."). Every command has a
  one-line description.
- **One Arana per config folder.** Running `arana some/folder` while Arana is open hands the folder to the
  open window, which opens it and comes to the front, instead of starting a second copy. `--new-instance`
  starts a second one anyway.
- **Zoom the whole interface** (View → Zoom In / Zoom Out / Reset Zoom, `Ctrl+Alt+=`, `Ctrl+Alt+-`,
  `Ctrl+Alt+0`, or Settings → Appearance → Zoom), from 80% to 200%, menus included. It is kept between runs.
- **A theme that follows the system.** Settings → Appearance → Theme now offers System, Light and Dark;
  System (the new default) switches with your operating system's light or dark mode.
- **Hide the status bar** with View → Toggle Status Bar, or in Settings → Appearance.
- **Menus in the title bar** on Windows and Linux, where the system supports it; Settings → Appearance turns
  it off (after a restart). macOS keeps its system menu bar.
- **An app icon:** an eight-legged spider (araña) dropping on its thread, in the Pauta family's colors, on
  every window, in About and in the task bar.
- **Settings search, page icons and backup.** A search field above the Settings pages finds a setting by
  its name, description or a related word, opens its page and hides the rest. Each page has an icon. A new
  Backup page exports your settings to a timestamped `.zip` and imports them back, asking which parts to take
  (trusted folders only if you tick them).
- **A palette command for every setting:** toggle line wrap and line numbers in the response body, sharing
  history with Editora and automatic update checks; set the code font size and the script timeout; export and
  import settings.
- **Find (`Ctrl+F`).** A find bar opens above the text you're in: the request body, the scripts, the Source
  tab, the response body, the request sent and the notes, and the Debug Log. It searches as you type and
  shows "3 of 12"; Enter and Shift+Enter (or F3 and Shift+F3) step through the matches, wrapping, and Esc
  closes it. In the response body every match is highlighted. Edit → Find, Find Next and Find Previous.
- **A Message Log.** Click the status bar's message, or choose Help → Message Log, to see every message of
  this session with its time, newest first; type to filter it, `Ctrl+C` copies, Esc closes. Errors show in red
  and warnings in amber, in the status bar and the log.
- **A Debug Log window** (Help → Debug Log) to read, copy, clear or export the session log, without leaving
  the main window.
- **Report a Problem** (Help menu, or `arana --report` when the app won't start). It builds a report from the
  version, your settings and the end of the log, takes out home paths, user names, e-mail addresses,
  credentials and tokens, and lets you edit it before it opens a prefilled GitHub issue. Nothing is uploaded:
  you submit the issue. `--report` writes the report to `arana-problem-report.txt` in the current folder.
- **A Doctor that checks your setup.** Run Doctor from the command palette, or Open the Doctor in Settings →
  Requests & scripts. It shows a row each for Node.js, Java, JavaFX, the config and history folders and the open
  folder: OK, a warning or failed, and for a problem, what to do about it and where to get what is missing.
- **Update check.** Once a day, a few seconds after it starts, Arana asks GitHub for the latest release and
  says in the status bar and in About when a newer one is out. Help → Check for Updates asks now, and
  Settings → Updates turns the automatic check off. Arana never downloads or installs anything itself.
- **About and Settings in the macOS application menu,** where every Mac app keeps them, Settings with its key.
- **A website with the user documentation**, [adriandeleon.github.io/arana-website](https://adriandeleon.github.io/arana-website/):
  getting started, a page per feature area, every command and key, Settings, an FAQ and the Pauta conformance.
  Help → Documentation opens it, and Help → Homepage the site itself.
- **Installers, built by a release workflow.** A version tag builds a `.dmg` (Apple Silicon and Intel), an
  `.msi`, and a `.deb`, `.rpm`, `.AppImage` and `.tar.gz` (x64 and arm64), each with its own Java runtime
  and a start-up cache, launches every one before publishing, and attaches checksums, signatures and build
  provenance to the GitHub release. On Windows, `arana-cli` runs `--help`, `--version` and `arana-cli http`
  in the console; on macOS, a `.http` file opened from Finder opens in the running Arana.
- **Arana in six languages:** English, Spanish, Portuguese, French, Italian and German. It starts in your
  system's language when it has it, else in English; Settings → Appearance → Language (or the palette's
  "Language…" command) picks one, from the next start. Dates and numbers keep your system's region, and every
  dialog's buttons are worded in the language you chose.
- **A session log for bug reports.** `arana-session.log` in the config folder keeps this run's log and any
  unexpected error; the previous run's is kept as `arana-session.prev.log`.
- **A demo workspace,** `samples/demo`, with two `.http` files, an env file and a small echo server to run
  them against.
- **Contributor docs:** this changelog, `NOTICE` (every bundled component and its licence),
  `CONTRIBUTING.md`, and the guides in `docs/` (architecture, conventions, testing, gotchas, building,
  releasing, decision records).
- **The Maven Wrapper,** so `./mvnw verify` builds a checkout with no Maven installed.
- **Compile-time null checks** (NullAway on Error Prone), **formatting** (Palantir Java Format through
  Spotless, `./mvnw spotless:apply`), **headless JavaFX tests** tagged `fx`, and **JaCoCo coverage floors**
  that `./mvnw verify` enforces.

### Changed

- **Long names and paths wrap rather than being cut in a narrow window,** in every language at 1024 px wide:
  the sidebar's request titles and file names, the request's title and file, the response's status line, Run
  All's title and rows, the Body tab's tip, the shortcuts table's command names and the Debug Log's file. A row
  grows a line taller instead, and a tip that no longer fits beside its buttons moves under them.
- **The family's Caret & Ink look,** the light and dark themes Editora wears, with its teal accent, in place of
  GitHub's Primer. High contrast now lays its colors over Caret & Ink's dark one.
- **Green, amber and red mean only success, warning and failure.** Method badges are in two colors, the accent for
  GET and violet for the methods that change data; the active environment is in the accent; JSON strings are in
  the text color, numbers and XML attributes in violet; find's other matches are a neutral grey.
- **Help opens this version's docs,** and the palette's help key opens the selected command's own page there, with
  its keys in every keymap.
- **A high-contrast theme,** black ground and white ink, every color 7:1 or more: choose it in Settings →
  Appearance or the palette, and Windows' own high-contrast mode turns it on while it lasts.
- **Settings' switches work from the keyboard:** Tab reaches each, Space or Enter flips it, and a screen reader
  hears an on/off button with its state.
- **Menus have the family's rows:** taller rows, rounded corners and a shadow that stays below the menu.
- **PATCH and JSON's true, false and null are a violet that follows the theme's background,** lighter the darker it
  is.
- **IntelliJ, VS Code and Sublime Text keymaps,** each with its macOS variant, beside CUA and Emacs: Settings →
  Keyboard picks one, and your own keys stay on top of it.
- **`F6` and `Shift+F6` move between the sidebar, the request and the response** (`C-x o` in Emacs, `Alt+F6` in
  IntelliJ).
- **A screen reader can rename a request and open the Message Log** from the request's title and the status bar's
  message, as a click does, and close the palette from outside it.
- **Arana starts sooner:** it reads its settings while the window toolkit starts, and its stylesheets come
  precompiled. Typing in a query param no longer rebuilds the URL on every key.
- **Your settings and your session are two files** in the config folder: `settings.json` holds what you choose
  in Settings, `session.json` where the window was and what was open. The first start after the change divides
  the old `state.json` and keeps it as `state.json.split.bak`.
- **The window comes back where it was:** its size, its place (on a screen that is still there) and whether it
  was maximized, with the sidebar shown or hidden as you left it.
- **The window's title names the open file,** then the folder and Arana, with `●` while the file has unsaved
  edits.
- **Zoom the text** of the request, the scripts and the response with `Ctrl+=`, `Ctrl+-` and `Ctrl+0` (`Cmd` on
  macOS; `C-c C-=`, `C-c C--`, `C-c C-0` in Emacs). Focus Sidebar moves to `Alt+0` (Control+0 on macOS).
- **Hiding the sidebar while it has the keys** gives them back to where you were in the request or response.
- **`arana --no-session`** starts without reopening the last folder and request, and **`arana a.http b.http`**
  opens their folder with the first one's request open.
- **The palette and its pickers.** Go to Request, Choose Environment, the history and every "Which …?" choice
  name what they choose above the field, open on the value in force, and say so when there is nothing to list.
  A command is found by the words of its id too, and one whose title holds what you typed comes first. The
  palette is a little narrower (eight rows), and its prompt reads "Run command…".
- **Keys in the palette follow your keymap:** in Emacs `C-n`, `C-p`, `C-v` and `M-v` move (they are commands
  you can rebind in Settings → Keyboard), `Ctrl+Home` and `Ctrl+End` go to the ends, and a help key (`Shift+F1`
  in CUA, `F1` in Emacs) opens the selected command on the website. A keymap change reaches an open palette at
  once.
- **A waiting Emacs prefix lists what can follow it:** `C-x` shows `C-s Save`, `C-f Open folder…` and the rest
  in the status bar.
- **Help → Keyboard shortcuts (`F1`) opens Settings → Keyboard,** where every command is listed with its category
  and key, searchable and changeable. The palette's list of commands is still `Ctrl+Shift+P`.
- **About shows an available update in bold amber,** "up to date" in green and a failed check in red.
- **Deleting a request and clearing a file's history say they can't be undone.**
- **Tooltips appear sooner,** after 400 ms everywhere.
- **A second Arana on the same config folder** (`--new-instance`) warns that the settings each saves may overwrite
  the other's.
- **The gear at the top right opens Settings,** in place of the theme button. The theme is in Settings →
  Appearance, in the View menu and on `Ctrl+Alt+T`.

- **Arana keeps its settings in `~/.arana`.** Point it elsewhere with `ARANA_CONFIG_DIR` or
  `--config-dir <dir>`, or use `--dev` for `~/.arana-dev`. The first run copies your settings from the old
  `~/.config/arana` (or `$XDG_CONFIG_HOME/arana`) and leaves that folder as it was.
- **Settings files carry a version and are upgraded as they are read.** A file written by a newer Arana is kept
  as `<file>.v<n>.bak`, and a damaged one as `<file>.corrupt.bak`, instead of being overwritten; out-of-range
  values are corrected as the file is read.
- **The `.http` engine is a pinned release,** `editora-http` 0.2.0, vendored in `m2-repo/` with the RichTextFX
  and Flowless forks, so a checkout builds on its own.
- **CI checks formatting and runs the tests on Linux, macOS and Windows,** keeps the test and coverage
  reports, and runs the demo requests through `arana http`. Dependabot proposes Maven and GitHub Actions
  updates weekly.

- **Shortcuts shown in tooltips, menus and hints come from the shortcut table,** so they say ⌘ on macOS and
  never drift from what the keys do; the menus' and key chips' shortcuts are drawn in one keyboard color.
- **Dialog buttons are in one order on every OS,** Cancel to the left of every action.
- **A clear focus ring for the keyboard** on every button, field, check box and link, in one color that stands
  out on every background, and easier-to-read comments, line numbers and palette labels.
- **The palette command is `palette.show` and the sidebar's is `tool.sidebar`,** the standard names shared
  keymaps look for.

### Fixed

- **The last zoom you choose is the one you get.** Choosing a zoom and going straight back, or zooming in twice
  quickly, no longer ends at a step in between.
- **A row you select shows its text at once.** In the sidebar, the command palette, history, Run All, the
  message log and Settings, a newly selected row could show its highlight with no text for about half a
  second, and screenshots taken at that moment showed it empty.
- Opening a file or folder from a chooser, and quitting, are now covered by tests that drive the real
  window; the build fails below 90% of lines and methods covered.
- **Large `.http` files no longer make typing or sending stutter.** An edit lays out only the requests it
  touched instead of re-reading the whole file. Sending, Run All, a file changed on disk, a saved response
  shown again, Copy as cURL and Save Response Body now do their parsing and encoding in the background.
- **Oversized input is refused instead of read in:** `.http` files over 10 MB (a folder opens at most 2,000;
  the status bar says what it skipped), environment files over 1 MB in the editor, and curl commands over
  1 MB from the clipboard. The Request tab shows the first 200,000 characters of a body sent from a file.
- **The window opens faster:** the command palette, the Message Log, the request tabs you haven't opened and
  the response views are built when first used.
- Typing in the palette, in a header row or in the find bar no longer re-reads every request, rebuilds the
  auth fields or copies the whole text on each key; saving no longer rebuilds the sidebar.
- Screen readers now name the URL field, the header and param fields, the body and script editors, the
  sidebar's files and requests, the palette's rows and the response's headers and test results, which they
  read as nothing before. A test sweeps every window, dialog and menu for an unnamed control.
- Right-click menus opened from the code font (a response, a URL) were drawn in that font's size; every menu
  is now Inter 14 px, with 11 px shortcuts.

- **Questions before something is lost default to Cancel,** with the action button in red, so Enter never
  throws anything away.
- **Reload asks before it discards unsaved edits, and Save asks before it replaces a file another program
  changed.** Stopping trusting a folder asks too.
- **Quit, `Ctrl+Q` and closing the window all quit the same way:** they ask about edits that clash with a
  change on disk, close open dialogs and make the last save.
- **The window no longer waits on the disk.** Files, settings and env files are read and written in the
  background, as are response formatting, JSON formatting, cURL import and history; a late answer that a
  newer one replaced is dropped.
- **Typing stays quick in long requests.** Form edits reach the file when typing pauses, the sidebar, request
  pane and palette redraw once per action, and the header and param tables build at most 100 rows (more
  are edited in the Source tab).
- **Memory stays bounded in long sessions.** Kept responses, environment choices, trusted folders, chaining
  sessions, history files and undo steps each have a cap.
- **A bad Node.js path or number in Settings is marked and not saved.**
- **Every icon-only button has a tooltip and a name a screen reader says.**

### Removed

- **Polling for file changes.** The 1.5-second poll and the rescan when the window gains focus are replaced
  by a file watcher that does nothing while nothing changes.

[Unreleased]: https://github.com/adriandeleon/arana/compare/v0.1.0...HEAD
[0.1.0]: https://github.com/adriandeleon/arana/releases/tag/v0.1.0
