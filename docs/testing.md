# Testing

```bash
./mvnw test                          # everything: the pure suite and the headless FX tests
./mvnw test -DexcludedGroups=fx      # the pure suite only, fast
./mvnw test -Dtest=RoundTripTest     # one class
./mvnw verify                        # plus the coverage floors
./mvnw test -Dpauta.write=true       # regenerate docs/pauta.md from pauta.json
```

## Two kinds of test

- **Pure** (most of them): JUnit Jupiter, no toolkit. Decisions are pulled into classes that need no
  JavaFX (`CommandLine`, `ConfigDir`, `Os`, `RequestForm`, `Sections`, `HttpDocument`, `Highlight`,
  `AppState`, `PautaConformance`, `CommandRules`, `Questions`) so they are tested directly. When a command can run
  is decided in `CommandRules` from a `Context` the window answers (QUAL-05), and the words of every confirmation
  are built in `Questions`; `Dialogs.answer` answers a confirmation in a test without showing it (CONF-12).
- **Headless FX**, tagged `@Tag("fx")`: they boot JavaFX on its built-in Headless glass platform (set in the
  pom's surefire configuration), so they need no display, no xvfb and no Monocle. Write one when toolkit
  behavior is the point; otherwise pull the decision out and test it pure.

The surefire configuration runs the tests on the class path (`useModulePath=false`), not as the
`app.arana` module: see [gotchas.md](gotchas.md).

## Rules

- **No sleeps.** Wait for background results with a bounded wait on a condition.
- **A test writes only inside its temp folders** (`@TempDir`). The suite sets `arana.configDir` into
  `target/`, so nothing reaches the real `~/.arana`.
- **No network beyond loopback.** A test that sends runs its own local server. The suite sets
  `arana.updateCheck=off` and points `arana.updateUrl` at a closed local port, so no test reaches GitHub.
- **Run as another OS** with `Os.override(kind)` (reset it with `null`) or `-Darana.os=windows|mac|linux`.

## Sweeps

- `CommandSweepFxTest` runs every registered command in a real headless window, a folder open and a request
  shown, cancelling any question it asks, and fails on one that throws (QUAL-11).
- `SettingsWindowFxTest.everySettingSurvivesARestart` moves every switch, choice and number in Settings, saves,
  reads the settings back from disk into a second window, and compares every control (QUAL-13).
- `SameOnEveryOsFxTest` builds the window as Windows, macOS and Linux in turn and compares the command ids, the
  menu bar's rows and the Settings rows (OS-03).

## Guard tests

| Test | Guards |
|---|---|
| `RoundTripTest` | Rewriting every request of Editora's sample files (`src/test/resources/samples/`) through the form keeps what the engine sends; an untouched request leaves the file byte for byte; switched-off headers are comments Editora skips; directives and names are written as Editora reads them; add, duplicate, move and delete |
| `UndoTest` | A removal can be taken back while nothing changed since; the undo stack keeps its newest steps |
| `AppStateTest` | The caps on environment choices and trusted folders keep the newest |
| `CommandLineTest`, `MainTest` | `--help`, `--version`, folders, `-` and `--`, launcher JVM options skipped; an unknown option exits 2 |
| `NamedControlsFxTest` | ACC-01: every control in every window, dialog, request and response tab, the find bar, the palette, the Message Log, Settings and every menu row has a name a screen reader can say |
| `RelayoutTest` | PERF-01/08: laying out only the touched sections equals the whole-file layout on thousands of random edits of the sample files; every form edit is laid out locally |
| `StartupDeferralFxTest` | PERF-14: the first window builds no palette, Message Log, unselected request tab, response result view, Settings or other window |
| `CommandCatalogFxTest` | KBD-03, PAL-02: every registered command has its title and description in the catalog and the catalog holds no stale one; the palette lists a command that can't run, greyed, with why, and describes the selected one |
| `KeymapTest` | KBD-09, KBD-11, KBD-21: the keymaps parse; CUA and its macOS variant bind the same commands; the user's bindings win and the displaced one is reported; Esc keeps both its commands; Emacs two-key chords |
| `WorkflowFxTest` | The app end to end through its commands: sending, Run All, cancelling, environments, editing requests, files, settings, help, the secrets prompt, and quitting with a file changed on disk |
| `TourFxTest` | The smoke tour runs to its end and leaves its screenshots |
| `NarrowWindowFxTest` | INTL-04: at 1024 px wide in German, no label in the sidebar, the request, the response, Run All, every Settings page, the Debug Log or the Doctor is drawn with an ellipsis or past its area's edge |
| `DoctorTest` | DIAG-07: a missing or broken Node.js, an old Java and an unreadable folder each fail or warn with what to do and where to get it |
| `HighlightTest` | JSON and XML highlighting covers the whole text, unterminated input included |
| `PautaConformanceTest` | `pauta.json` against the edition's `rules.json` (`src/test/resources/pauta-rules.json`); the conformance computed from it; the README's badge and "Working toward" line; `docs/pauta.md` generated from it; `AGENTS.md`'s Pauta section names the edition and links its `llms.txt` files |

## Coverage

JaCoCo measures coverage at `verify` and fails the build below the floors set in `pom.xml`: 0.90 lines and
0.90 methods build-wide (PLAT-12), and a branch floor and one per package a few points below the measured
level (QUAL-03), ratcheted up as coverage rises, never down. The HTML report is
`target/site/jacoco/index.html`.

The UI is covered end to end by driving the real window through its commands (`WorkflowFxTest`, against
`EchoServer` on loopback), the smoke tour (`TourFxTest`), every Settings control
(`SettingsWindowFxTest`) and the app's own start-up and hand-off (`AranaAppFxTest`). Two hooks make that
possible headless: `Choosers.answer` answers a file chooser by its title, and `FxTestSupport.later` /
`answer` / `accept` / `cancel` open a command's modal dialog and press its button.

## CI

`.github/workflows/ci.yml` runs on every push to `master` and every pull request:

- **Format**: `./mvnw spotless:check`.
- **Build & Test**: `./mvnw verify` (NullAway, every test, the coverage floors), then the demo requests
  through `arana http` against `samples/demo/server.py`; the pure suite also runs on macOS and Windows.
  The surefire and JaCoCo reports are uploaded as artifacts.

**Format** and **Build & Test** are required status checks on `master` (REL-19), bound to GitHub Actions
so no other app can report them: a pull request merges only when both pass. `release.yml` also runs the
whole workflow on a tag before it builds anything.

Dependabot proposes Maven and GitHub Actions updates weekly.
