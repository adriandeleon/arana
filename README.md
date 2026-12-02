<img src="branding/arana.svg" alt="Arana's icon: a spider on its thread" width="96" align="right">

# Arana

[![CI](https://github.com/adriandeleon/arana/actions/workflows/ci.yml/badge.svg)](https://github.com/adriandeleon/arana/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![Pauta](https://img.shields.io/badge/Pauta-6.2.0%20%C2%B7%20Core-5b8def)](https://adriandeleon.github.io/arana-website/docs/pauta/)

A keyboard-first desktop HTTP client for `.http` files. Arana opens every request in your `.http` files as a
form (method, URL, params, headers, body, auth, options, scripts), sends it, and writes back only the lines
you changed, so comments, scripts and spacing stay exactly as they were. It shares its engine and its response
history with [Editora](https://editora-project.dev): the same parser, environments, `@assert` checks,
JavaScript handlers and command-line runner, over the same files.

Built to [Pauta (the adl desktop apps guidelines)](https://pauta-project.dev/), edition [6.2.0](https://pauta-project.dev/6.2.0/), [Pauta conformance: Core](https://adriandeleon.github.io/arana-website/docs/pauta/).

**[Website and documentation](https://adriandeleon.github.io/arana-website/)** ·
[Getting started](https://adriandeleon.github.io/arana-website/docs/getting-started/) ·
[Keybindings](https://adriandeleon.github.io/arana-website/keybindings/) ·
[What's new](https://adriandeleon.github.io/arana-website/docs/whats-new/)

![Arana's window: the sidebar of requests, the request form and a highlighted JSON response](docs/screenshots/hero-light.png#gh-light-mode-only)
![Arana's window: the sidebar of requests, the request form and a highlighted JSON response](docs/screenshots/hero-dark.png#gh-dark-mode-only)

## Highlights

- **A form over the file.** Each request's params, headers, body, auth, options and scripts in a tab
  (`Ctrl+1` … `Ctrl+7`); only the lines an edit touches are rewritten.
- **GraphQL queries and mutations.** A `GRAPHQL` request's Query tab shows the query above its variables;
  it is sent as a JSON `POST`.
- **Send, cancel, Run All.** `Ctrl+Enter` sends, `Esc` cancels, `Ctrl+Shift+Enter` runs every request in the
  file with its checks and handlers, the results in one list.
- **Environments** from `http-client.env.json` and `http-client.private.env.json`, chosen per file
  (`Ctrl+E`) and edited in the app (`Ctrl+Shift+E`).
- **History shared with Editora:** the last 10 responses of each file, in Editora's history files, secrets
  masked first (`Ctrl+H`).
- **Every action is a command** in one palette (`Ctrl+K`) with commands, requests and environments; most have
  a key, in the CUA, Emacs, IntelliJ, VS Code or Sublime keymap, and you can change any.
- **Asks first:** a file that would read your secrets or run JavaScript asks before it does, once or for the
  whole folder.
- **`arana http`** runs the files from a terminal or CI, with a JUnit report and an exit status.
- **Six languages** (English, Spanish, Portuguese, French, Italian, German), light, dark and high-contrast themes, zoom.

## Install

Each [release](https://github.com/adriandeleon/arana/releases) has installers with their own Java runtime:
a `.dmg` for Apple Silicon and Intel Macs, an `.msi` for Windows, and a `.deb`, `.rpm`, `.AppImage` and
`.tar.gz` for Linux on x64 and arm64, with `checksums_sha256.txt`, OpenPGP signatures for the Linux files and
build provenance (`gh attestation verify <file> --repo adriandeleon/arana`). On Windows, `arana-cli` beside
`Arana.exe` runs the command line in the console.

Arana has no release yet: until the first one, build it from source.

## Build

Needs JDK 25; the Maven Wrapper fetches Maven, and everything else is in the checkout (the engine is a pinned
release vendored in `m2-repo/`).

```bash
./arana ~/my-api          # build if needed, then run the app on a folder of .http files
./mvnw verify             # compile with NullAway, run every test, check the coverage floors
./mvnw clean -Pdist -Dskip.installers=false package   # this OS's installers, in target/installers/
```

`samples/demo` is a small workspace to try it on: start its echo server with `python3 samples/demo/server.py`,
then `./arana samples/demo`. [CONTRIBUTING.md](CONTRIBUTING.md) and [docs/](docs/README.md) are for working on
Arana: its architecture, conventions, tests, packaging and releases.

## Command line

```bash
arana ~/my-api                 # open a folder (with none, the last one); a running Arana takes it over
arana --new-instance ~/other   # a second Arana instead
arana --version
arana --report                 # a redacted problem report here, and a prefilled GitHub issue
arana http -e dev api.http     # run every request in the file, as Run All does
arana http --help
```

`arana http` is the same runner as `editora http`, with the same options, output and exit codes (0 when every
request got a response and every test passed, 1 when one didn't, 2 for a usage error). See
[Command line](https://adriandeleon.github.io/arana-website/docs/command-line/).

## Config folder

Arana keeps its settings, the trusted folders and this run's log (`arana-session.log`) in `~/.arana`, or in
the folder `--config-dir <dir>`, `ARANA_CONFIG_DIR` or `--dev` (`~/.arana-dev`) names. The response history is
in Editora's files (`~/.editora/http-history/`) unless you turn the sharing off. Its only request of its own is
a daily update check to GitHub, which Settings → Updates turns off. See
[Files and folders](https://adriandeleon.github.io/arana-website/docs/files-and-folders/).

## License

MIT. See [LICENSE](LICENSE); the third-party notices are in [NOTICE](NOTICE).
