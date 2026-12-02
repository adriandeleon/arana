# AGENTS.md

Arana is a keyboard-first JavaFX desktop HTTP client for `.http` files. It works toward Pauta 6.2.0, the adl desktop apps guidelines.

This file is operational rules for coding agents, not a changelog: how the app is built lives in
[`docs/`](docs/README.md), what changed in [`CHANGELOG.md`](CHANGELOG.md). When documentation and code
disagree, **the code wins**, and the documentation is fixed in the same change.

## The app in one paragraph

The `.http` file is the source of truth: the form (`ui/RequestPane`) reads a request through `doc/RequestForm`
and writes back only that request's lines (`doc/HttpDocument`, laid out by `com.editora.http.HttpLayout`), so a
file stays byte-for-byte what Editora expects. The engine (parsing, variables, environments, scripts, running,
history, the `arana http` runner) is the `editora-http` library, pinned to a release vendored in `m2-repo/`;
never fork its behaviour here. Every action is a command in one registry (`ui/Commands`, registered in
`ui/MainWindow#registerCommands`): the palette, the menu bar (`ui/AppMenus`), buttons and keys all run commands.

## Build and test

Run Maven from the repository root on JDK 25, through the wrapper.

```bash
./mvnw verify                  # build and every test: NullAway, the fx and pure suites, coverage floors
./mvnw test -DexcludedGroups=fx   # the pure suite only, fast
./mvnw spotless:apply          # format (Palantir Java Format); CI's Format job runs spotless:check
./arana samples/demo           # the app (start samples/demo/server.py first)
./arana http -e dev samples/demo/users.http
JAVA_OPTS=-Darana.tour=/tmp/shots ./arana samples/demo   # screenshots of the real window
./mvnw test -Dpauta.write=true # regenerate docs/pauta.md after changing pauta.json
```

Try the app with `--dev` (`~/.arana-dev`) or `ARANA_CONFIG_DIR=<dir>`, never against the real `~/.arana`.

## Rules of thumb

- No file, network, parsing or JSON work on the FX thread: use `run/Io` and hand results back (`Io.then`), and
  check a request mark before applying a late answer.
- Cross-thread streams reach the FX thread through `ui/FxBatcher`; refreshes go through a pending flag.
- Every store that grows has a named cap. A closed window releases its timers, watchers and listeners.
- Ask before discarding anything the user made, with a red action button and Cancel as the default
  (`ui/Dialogs#confirm`), or record an undo.
- Before changing the UI's structure (new windows, menus, toolbars, panes), confirm with the user.

## Worktree per task

- **One task, one branch, one worktree.** `git worktree add ../arana-<topic> -b <type>/<topic>`, then work
  there. Never switch branches under another session's feet, never stash or reset someone else's work.
- **A whole change is one pull request**, with its tests and its docs (the checklist below), never a
  follow-up.
- **Before you push:** `./mvnw spotless:apply` and `./mvnw verify` pass locally.
- Commit subjects say what changed, in the imperative: "Add …", "Fix …", "Pin …".
- Remove the worktree when the branch is merged: `git worktree remove ../arana-<topic>`.

## Change checklist

- [ ] Every user-facing action is a **command** registered in `ui/MainWindow#registerCommands` with an id
      (`area.verb`), a category and a title; a menu row for it goes in `ui/AppMenus`. A button runs the
      command, never its own copy of the action.
- [ ] File, network, parsing and JSON work runs off the FX thread (`Io.run`, `Io.then`), and a late answer
      checks its generation before it is applied (`docs/gotchas.md`).
- [ ] A `.http` edit replaces only the lines of the request it touches; `RoundTripTest` still passes, and a
      new form field gets a round-trip case.
- [ ] Engine behavior (parsing, variables, environments, scripts, history, the CLI runner) is changed in
      `editora-http`, released, and pinned here; never patched around in Arana.
- [ ] A new store that grows has a named `MAX_*` cap; a new timer, watcher or listener is released when the
      window closes.
- [ ] Anything that removes or overwrites what the user made asks through `Dialogs#confirm` (red action,
      Cancel the default) or records an undo.
- [ ] A new package has a `package-info.java` with `@NullMarked`. Fix NullAway reports; never suppress.
- [ ] The OS is asked through `Os`, never `os.name`.
- [ ] Tests: a pure class plus a unit test first; an FX test (tagged `fx`) when toolkit behavior is the
      point. No sleeps, no writes outside temp folders, no network beyond loopback.
- [ ] Coverage stays at or above the floors in `pom.xml`; ratchet them up, never down.
- [ ] **Docs in the same PR.** A change that affects behavior updates `CHANGELOG.md` under
      `## [Unreleased]` (an entry opening with a bold one-line summary for users) and the guides in `docs/`
      it touches, in the same pull request. A new dependency, font or icon set gets its `NOTICE` entry.
- [ ] A Pauta rule met removes its `pauta.json` entry and regenerates `docs/pauta.md` (see below).

## Things that will bite you

See [`docs/gotchas.md`](docs/gotchas.md). The short list: the FX thread does no I/O; a late answer checks
its generation; history files are shared with Editora and locked; the vendored `m2-repo/` needs its
`in-project-fork` repository id; the tests run on the class path (`useModulePath=false`), so a missing
`opens` in `module-info.java` shows up only in the app.

## Pauta

This app works toward Pauta 6.2.0. Its rules: https://pauta-project.dev/6.2.0/llms.txt
(every rule in one file: https://pauta-project.dev/6.2.0/llms-full.txt).

- Before building a feature, read the rules on its page and copy from the code each rule's Reference names.
- Cite a rule by its ID and edition: "KBD-07 (Pauta 6.2.0)".
- Read the numbered edition, never latest/. Moving to a newer edition is its own change: pauta.version in
  pom.xml, this file and the README change together.

The edition's one source is `pauta.version` in `pom.xml`; About, the Pauta window and the environment block
read it through `AppInfo`. Every rule the app does not meet is an exception in
`src/main/resources/com/arana/pauta.json`: `not-applicable` with a reason, `deviation` (SHOULDs only) with a
decision record in `docs/decisions/`, or `pending` linked to the tracking issue that names the rule
("KBD-07 (Pauta 6.2.0)"). `PautaConformance` computes Complete, Core or Partial from them; About and the Pauta
window show it. `PautaConformanceTest` holds the file to `src/test/resources/pauta-rules.json` (the edition's
`rules.json`), the README's badge and its "Built to" line ("Working toward" at Partial) to the computed conformance, `docs/pauta.md` to the
file, and this section to the edition. Meeting a rule removes its entry in the same change, and ticks it off in
the issue. Moving to a newer edition is one change (PAUTA-11): replace `pauta-rules.json` and the skill below
with the new edition's, audit again, update `pauta.json`, then `pauta.version`, the README and this file.

To check the app against its edition, run the `pauta-audit` skill
([`.claude/skills/pauta-audit/`](.claude/skills/pauta-audit/SKILL.md)); it writes `docs/pauta-audit.json` and
`docs/pauta-audit.md`.
