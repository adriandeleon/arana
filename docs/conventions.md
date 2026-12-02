# Conventions

## Commands

- Every user-facing action is a command, registered in `MainWindow#registerCommands` through
  `ui/Commands`. Ids are dotted and grouped by area: `request.send`, `env.choose`, `view.theme`,
  `help.about`. A command has a category (the palette's group), a title and a one-line description, and,
  where it makes sense, a key. The title and description live in the message catalog,
  `src/main/resources/app/arana/i18n/messages.properties`, as `command.<id>` and `command.<id>.desc`
  (KBD-03); a command without both fails `CommandCatalogFxTest`.
- Chords live in the keymaps, never in the code: `src/main/resources/app/arana/keymaps/cua.json`, its
  `cua.mac.json` (the same commands, Cmd for Ctrl, and other keys where macOS keeps the chord) and
  `emacs.json` (KBD-09, KBD-21). A new command with a shortcut gets a line in each; `KeymapTest` fails when
  `cua.json` and `cua.mac.json` bind different commands, `CommandCatalogFxTest` when a keymap binds a command
  that doesn't exist. The user's own bindings go on top (`keys/Keybindings`, KBD-11).
- A command that cannot run now passes a gate, `when(this::hasRequest, "noRequest")`: the palette lists it
  greyed and says why, from the catalog's `unavailable.<reason>` (PAL-02). One scene-wide key
  filter runs the **first enabled** command whose key matches; when two commands share a key (Esc cancels
  a run, else goes back to Run All), registration order decides.
- The menu bar (`ui/AppMenus`), the palette, buttons and keys all run commands by id. A button runs its
  command, never its own copy of the action; a menu row is a command id in `AppMenus`'s table, and a
  destructive row is marked red there.
- Before changing the UI's structure (a new window, menu, toolbar or pane), agree on it first.

## Threading

- No file, network, parsing or JSON work on the FX thread (Pauta PERF-01). Use `Io.run(work)` for
  fire-and-forget work and `Io.then(work, onFx, onError)` when the FX thread needs the result. `Io` is one
  daemon thread (`arana-io`), so file work stays in order.
- A blocking method says so in its comment ("Blocking: off the FX thread"), as `HttpDocument.DiskText.read`
  and `Runner.envFiles` do.
- A background answer that a newer request can supersede checks a generation counter inside its FX
  callback (`openGeneration`, `reloadGeneration`, `renderGeneration` and the like): increment on ask,
  compare on answer, drop the answer when they differ (PERF-03).
- Items that stream in from another thread (watcher events, Run All progress) reach the FX thread through
  `ui/FxBatcher`, never one `Platform.runLater` per item (PERF-07).
- A view that many events can ask to refresh sets a pending flag and refreshes once per pass (the
  sidebar's reveal, the request pane's queued views), instead of rebuilding per event.
- Only the quit method's last save may write on the FX thread (`AppState.save`, `HttpDocument.save`).

## Bounded stores

Every map, list or deque that grows with use has a named cap, `MAX_*`, with a comment citing PERF-11:
`AppState.MAX_ENVIRONMENT_CHOICES`, `MAX_TRUSTED_FOLDERS`, `MAX_RECENT_FOLDERS`, `HttpDocument.MAX_UNDO`,
`History.MAX_FILES` and `MAX_SEEN`, `Runner.MAX_SESSIONS`, `MainWindow.MAX_KEPT_RESPONSES`,
`KeyValueEditor.MAX_ROWS`. An LRU map is a `LinkedHashMap` in access order with `removeEldestEntry`.
A closed window releases its timers, watcher, workers and listeners (PERF-13).

## The `.http` file

- The file is the source of truth. A form edit becomes a line replacement (`HttpDocument.replaceLines`) of
  the one request it touches; the request's boundaries come from the engine (`HttpLayout`). Never
  re-serialise a whole file.
- What the form does not show (comments, spacing, scripts, directives it does not know) is written back
  exactly as it was. A switched-off header is `# Name: value`, a comment Editora skips.
- Directives go where Editora reads them: `# @name`, `# @no-log`, `# @timeout` and the rest directly above
  the request line (`doc/Sections`).
- Line endings and the trailing newline are the file's own.

## Asking before something is lost

Anything that discards or overwrites what the user made asks first through `Dialogs#confirm`: the action
button worded with its own verb and red, Cancel the default, so Enter keeps what is there. Where an undo
fits better than a question (removing a header row), record one instead (`HttpDocument.recordUndo`).

## Settings

- Arana's own settings are public fields of `run/AppState` with their defaults, saved to `settings.json` in
  the config folder; a field that is session rather than a choice (where the window was, what was open) goes in
  `AppState.SESSION_KEYS` too, and is saved to `session.json` (SET-08). A new field gets its range in `AppState.clamped()`, which corrects every value as the file is read
  (SET-11), and a schema change bumps
  `AppState.SCHEMA_VERSION` with a step in `AppState.MIGRATIONS` (the identity step for a purely additive
  field).
- `SettingsWindow` applies and saves each change as it is made; there is no OK or Cancel. A value it
  cannot accept (a bad Node.js path, a number out of range) is marked and not saved.
- `AppState.saveSoon()` coalesces saves onto `Io`.

## Null safety

Every package has a `package-info.java` with `@NullMarked`. Mark what may be null with
`org.jspecify.annotations.Nullable` and handle it; NullAway (on Error Prone) fails the build otherwise. Do
not suppress a report.

## Formatting

Java is formatted by Palantir Java Format through Spotless: `./mvnw spotless:apply` before you push.
CI's Format job runs `./mvnw spotless:check` and fails on unformatted code.

## OS differences

Ask `app.arana.Os` (`isMac()`, `isWindows()`, `isLinux()`), never `System.getProperty("os.name")`. Keep
the differences few and in one place; the menu bar's macOS form (`AppMenus`) is the main one.

## UI

- The stylesheet is `src/main/resources/app/arana/arana.css`, on top of Caret & Ink, the family's AtlantaFX themes
  (`editora-light.css`, `editora-dark.css`, copied from Editora unchanged: change them there first). Colors come from the
  theme's looked-up colors (`-color-*`) so light and dark both work; method badges are `method-<name>`
  (`ui/Methods`) and response highlighting `.hl-*` (`ui/Highlight`). A color no theme role covers is a `ladder()`
  of `-color-bg-default` with several stops (`-arana-purple`, `-state-key`), and `StyleContrastTest` reads every
  token on Caret & Ink Light, Dark and high contrast. Green, amber and red are for success, warning and failure
  only (ICON-18): what only decorates uses the accent or `-arana-purple`. A sidebar file's icon comes from `ui/FileIcons.keyFor`.
- The Inter typeface is bundled under `app/arana/fonts/inter/` and applied by a scene stylesheet; the
  monospaced text (URL, bodies, responses) uses the `.mono` class.
- Glyphs are Ikonli's Material2 pack. An icon-only button gets its tooltip and accessible text from one
  string through `Icons.name` (TBAR-01).
- UI text comes from the message catalog, never a literal: `tr("some.key")` (`app.arana.i18n.Catalog`, a static
  import), with English in `app/arana/i18n/messages.properties` and a `messages_<lang>.properties` for es, pt,
  fr, it and de holding every key (INTL-08). A value with a placeholder is a `MessageFormat` pattern: its
  apostrophes are doubled, and a count is a `{0,choice,…}` with a limb per form, never "(s)". Dialog buttons
  are `ButtonType`s worded from the catalog, never JavaFX's stock OK or Cancel (CONF-14). `CatalogTest` checks
  all of it, and fails a control given a literal (INTL-07). A new key goes into all six files; tests run in
  English.

## Logging and failures

`java.util.logging` (`Logger.getLogger(X.class.getName())`); `DebugLog` keeps the records and any uncaught
exception in `arana-session.log`. A failure the user should know about also reaches the status bar.
Nothing fails silently; nothing shows a stack trace dialog.

## Pauta

Cite a rule by its ID, and by its edition where it is not obvious: "KBD-07 (Pauta 6.2.0)". A rule met
removes its entry in `src/main/resources/com/arana/pauta.json` in the same change, and
`./mvnw test -Dpauta.write=true` regenerates `docs/pauta.md`.

## Docs in the same PR

A change that affects behavior updates, in the same pull request, never as a follow-up:

- `CHANGELOG.md`, under `## [Unreleased]` (Added, Changed, Fixed or Removed), an entry opening with a bold
  one-line summary for users;
- the contributor guides in `docs/` it touches;
- the README's highlights, and the user docs on the website ([adriandeleon/arana-website](https://github.com/adriandeleon/arana-website)), changed
  alongside and regenerated from this repository (`npm run gen` there);
- `NOTICE`, for a new bundled dependency, font or icon set.

A reviewer treats a behavior change with no docs change as incomplete. When docs and code disagree, the
code wins and the docs are fixed in the same change.
