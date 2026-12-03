# Gotchas

Things that cost real time and do not announce themselves.

## Threads

- **The FX thread does no I/O.** No file, network, parsing or JSON work there: `Io.run` or `Io.then`
  instead. A slip does not fail a test; it shows up as a window that stutters on a large file.
- **`Io.then` runs its callback later, maybe after the world moved on.** Check a generation counter inside
  the callback (`openGeneration`, `reloadGeneration`, `renderGeneration`, `zoomGeneration`, `Runner`'s `envGeneration`) and
  drop a stale answer; a slow scan of an earlier folder must never be shown over a later one. A Reload's
  answer is also dropped when the user typed after asking.
- **`Io` is a single thread.** Work queued there runs in order, which the saves rely on; a long task there
  delays every save behind it. History has its own thread (`arana-history`), the watcher its own
  (`arana-watch`).
- **One `runLater` per event floods the FX thread.** Watcher events and Run All's progress go through
  `FxBatcher`, which drains at most every 16 ms.
- **`Runner.Prompts` blocks the worker** until the user answers on the FX thread. A run cancelled while the
  question is pending is never asked.
- **Form edits are not in the file yet while typing.** `RequestPane` commits them when typing pauses;
  anything that reads the document (send, save, a disk change, Reload) calls `flushEdits()` first.

## The `.http` file

- **The file must stay byte for byte what Editora expects.** `HttpDocument` holds the text with `\n` and
  writes it back with the file's own line separator and trailing newline. Edit through
  `replaceLines` for the one request's span from `HttpLayout`; a whole-file rewrite reorders or drops what
  the form does not model. `RoundTripTest` catches most slips, but only for the cases it has.
- **A switched-off header is a comment** (`# Name: value`), and a non-header comment among the headers is
  kept as it is (`RequestForm.otherHeaderLines`).
- **A file changed on disk while it has unsaved edits** is not reloaded under the user; Save asks before
  replacing it, and quit asks about each such file.

## The engine and Editora

- **Never fork the engine's behavior.** Parsing, variables, environments, scripts, history and the CLI
  runner are `editora-http`'s. A difference between Arana and Editora is a bug in one of them.
- **History files are shared with Editora** (`~/.editora/http-history/`, or `$EDITORA_CONFIG_DIR`). Save
  only through the engine's `HttpHistory`: it takes a file lock and merges with what is on disk, so neither
  app drops the other's entries. A history file from a newer Editora is read but never overwritten.
- **`HttpClientService.allowHostHeader()` must run before any `java.net.http` use**, or a request's own
  `Host` header is refused. `Main.main` calls it before anything else touches HTTP.
- **`arana http` and `arana run` bypass `CommandLine`.** `Main` hands them to the engine's `HttpCli`
  before parsing; their options are the engine's.

## Build

- **The tests run on the class path, not the module path** (`useModulePath=false` in surefire). Jackson
  reads `AppState` by reflection, which works in the tests without the `opens app.arana.run to
  com.fasterxml.jackson.databind` in `module-info.java`; in the app, a missing `opens` fails at run time.
  Moving a Jackson-mapped class to another package needs its `opens`.
- **`m2-repo/` is a Maven repository with the id `in-project-fork`,** the id Editora uses for the same
  forks. A mirror in `~/.m2/settings.xml` with `<mirrorOf>*</mirrorOf>` swallows it and the build cannot
  find RichTextFX, Flowless or `editora-http`; use `*,!in-project-fork` (or `external:*`). The repository
  serves releases only.
- **The RichTextFX fork's pom pins JavaFX 21 and upstream Flowless.** The pom excludes both; keep the
  exclusions, or two JavaFX versions and two Flowless jars end up on the module path.
- **The `arana` script recompiles only when a file under `src/` is newer than `target/classpath.txt`.**
  After changing `pom.xml` or a dependency, delete `target/classpath.txt` (or run `./mvnw compile`).
  `ARANA_MVN_FLAGS` passes extra flags to that compile.
- **`build-info.properties` is filtered by Maven.** Run from an IDE without the Maven resources step and
  every value reads `dev`.
- **`pauta.json` is at `src/main/resources/com/arana/pauta.json`,** not under `app/arana/`.
- **`docs/pauta.md` is generated.** Edit `pauta.json`, then `./mvnw test -Dpauta.write=true`;
  `PautaConformanceTest` fails on a stale page.

## Keys and dialogs

- **Several commands can share a key.** The key filter runs the first enabled one in registration order
  (Esc cancels a run, else goes back to Run All). Register a new command with a shared key in the right
  place, and give it an enabled supplier that is false when it should step aside.
- **The key filter steps aside while the palette is open** (`Commands.setSuspended`), so the palette's
  field gets its keys.
- **A confirmation's default is Cancel.** `Dialogs#confirm` makes the red action never the default
  button; Enter keeps what is there.

## Lists and trees

- **A cell that builds its graphic in `updateItem` shows it through `Cells.show`** (or calls
  `Cells.styleNow` at the end). Selecting a cell makes JavaFX call `updateItem` again from the layout pass,
  after that pulse's CSS (JDK-8145588); labels made there have no skin, so the selected row is drawn
  empty until another pulse comes, and a snapshot taken first shows it empty. `SelectedRowFxTest` checks it.
- **A wrapping label in a cell is cut unless the cell measures it.** The list sizes a cell at the widest
  cell's preferred width, so the cell sets `setPrefWidth(0)` to be as wide as the list. Then its height:
  a dense list's fixed cell size, a tree cell's indent and arrow, and a table row that asks its cells for a
  height without a width each give a wrapped label one line too few. The cell overrides
  `computePrefHeight` with the width its graphic really gets (`Sidebar.Cell`, Run All's `ExchangeCell`,
  `Wrapping.wrapCells`). `NarrowWindowFxTest` catches a label drawn with an ellipsis.

## The tour

- **`-Darana.tour=<dir>` quits when it is done.** It drives the app through its commands on the real
  folder you open, sending its requests: run it on `samples/demo` with the echo server up, not on a
  folder whose requests reach real services.
