<img src="branding/arana.svg" alt="" width="96" align="right">

# Arana

[![Pauta](https://img.shields.io/badge/Pauta-6.2.0%20%C2%B7%20Partial-d29922)](https://github.com/adriandeleon/arana/blob/master/docs/pauta.md)

A keyboard-first desktop HTTP client for `.http` files, built with Java 25, JavaFX 27 and AtlantaFX.

Working toward [Pauta (the adl desktop apps guidelines)](https://pauta-project.dev/), edition [6.2.0](https://pauta-project.dev/6.2.0/), [Pauta conformance: Partial](https://github.com/adriandeleon/arana/blob/master/docs/pauta.md).

Arana gives you a form UI (method, URL, params, headers, body, auth) over plain `.http` files.
It is 100% compatible with [Editora](https://editora-project.dev): both apps use the same engine,
[`editora-http`](../editora-http). That engine handles parsing, environments, variables,
`@assert`/`@capture`, JavaScript handlers, response files, cURL, and the CLI runner.
Editora is text-first and Arana is form-first. The files are shared, and anything the form doesn't
show (comments, scripts, spacing) is written back exactly as it was.

## Install

Arana has no release yet. From the first one, each
[release](https://github.com/adriandeleon/arana/releases) carries installers with their own Java runtime:
a `.dmg` for Apple Silicon and Intel Macs, an `.msi` for Windows, and a `.deb`, `.rpm`, `.AppImage` and
`.tar.gz` for Linux on x64 and arm64, with `checksums_sha256.txt`, OpenPGP signatures for the Linux files
and build provenance (`gh attestation verify <file> --repo adriandeleon/arana`). On Windows, `arana-cli`
beside `Arana.exe` runs the command line in the console. Until then, run it from source:

## Run it

```bash
./arana ~/my-api            # the app, on a folder of .http/.rest files (default: the last one)
./arana http -e dev api.http   # the command-line runner: same options, output and exit codes as `editora http`
./arana http --help
./arana --version
./arana --report               # a redacted problem report in this folder, and a prefilled GitHub issue
./arana --new-instance ~/other # a second Arana, instead of handing the folder to the one running
```

With Arana already open, `./arana ~/my-api` hands the folder to the open window and exits.

`samples/demo` has a small workspace (two `.http` files and an env file) for trying it out.
Start its echo server with `python3 samples/demo/server.py`, then open the folder:
`./arana samples/demo`.

`./mvnw javafx:run` starts the app too. `./mvnw verify` runs the tests (the Maven Wrapper fetches Maven; see
[CONTRIBUTING.md](CONTRIBUTING.md)).
The engine is a pinned release (`editora-http.version` in `pom.xml`), vendored in `m2-repo` with
RichTextFX and Flowless, so a checkout builds on its own. To try unreleased engine changes,
`mvn install` a snapshot in `../editora-http` and pass `-Deditora-http.version=<its version>`.

## Keyboard

Everything is a command, every command is in the palette (**Ctrl+K**), and most have a key. The table below is the CUA keymap; Settings → Keyboard switches to Emacs or changes any shortcut. The menu bar
(File, Edit, Request, Response, Environment, View, Help; **F10** or **Alt** opens it) shows each command's
shortcut. Help → About Arana and Help → Pauta Conformance show the version and the guidelines Arana follows.

The status bar's left side says what just happened, errors in red and warnings in amber; click it (or Help →
Message Log) for every message of this session. Help → Debug Log shows the session log, and Help → Report a
Problem turns it into a redacted GitHub issue that you read and edit before you submit it.

| Key | Command |
|---|---|
| Ctrl+K / Ctrl+Shift+P | Command palette / commands only |
| Ctrl+P | Go to request (fuzzy) |
| Ctrl+E / Ctrl+Shift+E | Choose environment / edit `http-client.env.json` |
| Ctrl+Enter / Esc | Send / cancel |
| Ctrl+Shift+Enter | Run all requests in the file |
| Alt+Up / Alt+Down | Previous / next request |
| Alt+Shift+Up / Down | Move request up / down in the file |
| Ctrl+N / Ctrl+D / F2 | New / duplicate / rename request |
| Ctrl+Shift+Delete | Delete request |
| Ctrl+L / Ctrl+M | Focus URL / next method |
| Ctrl+Shift+F | Format the JSON body |
| Ctrl+Delete / Ctrl+Space | Remove / switch off the focused header or param row |
| Ctrl+Alt+Z | Undo a removal |
| Ctrl+F / F3 / Shift+F3 | Find in the text you're in / next / previous match (Enter and Shift+Enter in the find bar, Esc closes it) |
| Ctrl+1 … Ctrl+7 | Params, Headers, Body, Auth, Options, Scripts, Source |
| Alt+1 … Alt+5 | Response Body, Headers, Tests, Request, Notes |
| Ctrl+Shift+C / Ctrl+Shift+I | Copy as cURL / import cURL from clipboard |
| Ctrl+Shift+S | Save response body |
| Ctrl+Shift+N / Ctrl+O | New `.http` file / open folder |
| Ctrl+S / Ctrl+R | Save (autosaves anyway) / reload from disk |
| Ctrl+H | Response history of this file |
| Ctrl+, | Settings |
| Ctrl+B / Ctrl+0 | Toggle / focus sidebar |
| Ctrl+Alt+T | Light / dark theme |
| Ctrl+Alt+= / Ctrl+Alt+- / Ctrl+Alt+0 | Zoom the interface in / out / back to 100% |
| F1 | All shortcuts |

In the sidebar, Enter opens a request, Space sends it, F2 renames it and Delete deletes it.
In header and param rows, Enter moves to the next field.

Edits are written into the `.http` file when typing pauses, and saved in the background. Files changed by
another program (Editora, git) are picked up as they change. Reload (Ctrl+R) asks before it throws away
unsaved edits, and quitting asks about any edits it can't save safely.

## How the form maps to the file

| Form | In the `.http` file |
|---|---|
| Title | `### Title`, or `# @name x` when the request has one |
| Method / URL / Params | the request line; params are its query string |
| Header switched off | `# Name: value` (a comment, which Editora skips) |
| Auth | the `Authorization` header (`Bearer …`, `Basic user pass`, `Digest user pass`) |
| Options | `# @no-redirect`, `# @no-cookie-jar`, `# @no-log`, `# @no-auto-encoding`, `# @timeout`, `# @connection-timeout`, `# @name` |
| Scripts | the lines above the request line, and the handlers / `>>` lines after the body |
| Source | the request's lines, verbatim |

Only the lines a form edit touches are rewritten. A file that changes on disk (Editora, git) is
reloaded unless you have unsaved edits; Arana never overwrites such a change silently.

## History, shared with Editora

Arana uses Editora's history files by default: `~/.editora/http-history/<hash>.json`, or
`$EDITORA_CONFIG_DIR`. The reading and writing code is `com.editora.http.history` in the engine.
- **What's shared:** the last 10 responses of each `.http` file and the environment chosen for it.
  What you run in Arana shows up in Editora's History, and the other way round.
- **Opening a request** shows its last saved response. **Ctrl+H** lists them all.
- **What's never saved:** credential headers and `$env`/`$dotenv` values are masked first, and
  `# @no-log` requests are never saved.
- **Safe across apps:** saves take a file lock and merge with what is on disk, so neither app drops
  the other's entries. A history file written by a newer Editora is read but never overwritten.
- **Turning it off:** Settings → History, which moves history to Arana's own folder.

## Response bodies

JSON (and XML/HTML) responses are syntax-highlighted, with line numbers. The viewer is the
RichTextFX fork Editora uses, vendored in `m2-repo/` the way Editora vendors it. Wrapping and line
numbers are set in Settings.

## Settings (Ctrl+,)

| Page | What it sets |
|---|---|
| Appearance | Theme (System, Light, Dark), language (from the next start), zoom, code font size, response wrap, line numbers, status bar, menus in the title bar |
| Requests & scripts | Node.js path (Browse / Detect), script timeout |
| History | Share with Editora, where history is kept, clear this file's history |
| Trusted folders | Folders whose secrets and scripts run without asking (remove with Delete) |
| Keyboard | The keymap (CUA or Emacs), and every command's shortcut: change one, or give it the keymap's back |
| Updates | The once-a-day update check (on by default), and Check now |
| Backup | Export your settings to a `.zip`, or import them from one |

The search field at the top finds a setting by its name, its description or a related word, opens its page
and hides everything else; Esc empties it. Settings apply immediately and are saved as you change them. Every
setting also has a command in the palette (`Ctrl+K`), such as *Toggle line numbers in the response body* or
*Code font size…*.

**Export settings…** writes `arana-config-<date>-<time>.zip` with your settings (not the logs, the cache or
the response history). **Import settings…** reads one back and asks which parts to take: preferences, recent
folders and environment choices, and trusted folders (unticked unless you tick it). The window's size and the
request you had open stay as they are on this computer.

## State

Arana keeps its own state in `~/.arana/state.json` (`ARANA_CONFIG_DIR`, `--config-dir <dir>` or `--dev`
choose another folder): the last folder, settings, the trusted folders, the window layout, and an environment
choice for files that have no history yet. The first run copies the old `~/.config/arana` there. The folder also
holds `arana-session.log`, this run's log, for bug reports.

The update check is Arana's only request of its own: once a day it asks GitHub's API for the latest release
of `adriandeleon/arana`, and nothing else. Turn it off in Settings → Updates.
The `.http` files, `http-client*.env.json` and the shared history hold everything else.

## Smoke tour

```bash
JAVA_OPTS=-Darana.tour=/tmp/arana-shots ./arana ~/my-api
```

The tour walks the app (send, headers, palette, go to request, Run All, light theme), saves a PNG at
each step, and quits. It is a quick check that the real window works.

## License

MIT. See [LICENSE](LICENSE).
