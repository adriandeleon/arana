# AGENTS.md

Arana is a keyboard-first JavaFX desktop HTTP client for `.http` files. It works toward Pauta 6.2.0, the adl desktop apps guidelines.

## The app in one paragraph

The `.http` file is the source of truth: the form (`ui/RequestPane`) reads a request through `doc/RequestForm`
and writes back only that request's lines (`doc/HttpDocument`, laid out by `com.editora.http.HttpLayout`), so a
file stays byte-for-byte what Editora expects. The engine (parsing, variables, environments, scripts, running,
history, the `arana http` runner) is the `editora-http` library, pinned to a release vendored in `m2-repo/`;
never fork its behaviour here. Every action is a command in one registry (`ui/Commands`, registered in
`ui/MainWindow#registerCommands`): the palette, the menu bar (`ui/AppMenus`), buttons and keys all run commands.

## Build and test

```bash
mvn verify                     # build and every test
./arana samples/demo           # the app (start samples/demo/server.py first)
./arana http -e dev samples/demo/users.http
JAVA_OPTS=-Darana.tour=/tmp/shots ./arana samples/demo   # screenshots of the real window
mvn test -Dpauta.write=true    # regenerate docs/pauta.md after changing pauta.json
```

## Rules of thumb

- No file, network, parsing or JSON work on the FX thread: use `run/Io` and hand results back (`Io.then`), and
  check a request mark before applying a late answer.
- Cross-thread streams reach the FX thread through `ui/FxBatcher`; refreshes go through a pending flag.
- Every store that grows has a named cap. A closed window releases its timers, watchers and listeners.
- Ask before discarding anything the user made, with a red action button and Cancel as the default
  (`ui/Dialogs#confirm`), or record an undo.
- Before changing the UI's structure (new windows, menus, toolbars, panes), confirm with the user.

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
`rules.json`), the README's badge and "Working toward" line to the computed conformance, `docs/pauta.md` to the
file, and this section to the edition. Meeting a rule removes its entry in the same change, and ticks it off in
the issue. Moving to a newer edition is one change (PAUTA-11): replace `pauta-rules.json` and the skill below
with the new edition's, audit again, update `pauta.json`, then `pauta.version`, the README and this file.

To check the app against its edition, run the `pauta-audit` skill
([`.claude/skills/pauta-audit/`](.claude/skills/pauta-audit/SKILL.md)); it writes `docs/pauta-audit.json` and
`docs/pauta-audit.md`.
