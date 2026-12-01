# Building and packaging

Arana is built with the Maven Wrapper on **JDK 25**; the wrapper fetches Maven. A checkout builds on its
own: nothing comes from a sibling repository or a private registry.

## Local commands

| Command | What it does |
|---|---|
| `./mvnw verify` | Compiles (with NullAway), runs every test, checks the coverage floors |
| `./mvnw spotless:apply` | Formats the Java sources (Palantir Java Format) |
| `./mvnw test -DexcludedGroups=fx` | The pure suite only |
| `./mvnw javafx:run` | Starts the app from Maven |
| `./arana [FOLDER]` | Starts the app on a folder of `.http` files (default: the last one) |
| `./arana http [options] FILE...` | The command-line runner, same as `editora http` (`./arana http --help`) |

`./arana` is a small script: when a file under `src/` is newer than `target/classpath.txt`, it compiles and
writes the class path there, then runs `app.arana/app.arana.Main` on the module path. `JAVA_OPTS` passes JVM
options, `ARANA_MVN_FLAGS` extra flags to that compile.

## Trying it

`samples/demo` is a small workspace: `users.http`, `health.http` and an `http-client.env.json` with `dev`
and `staging` environments. Its requests go to a local echo server (`server.py [port]`, default 8765):

```bash
python3 samples/demo/server.py            # in one terminal
./arana samples/demo                      # the app
./arana http -e dev samples/demo/users.http samples/demo/health.http
```

Use `--dev` (config folder `~/.arana-dev`), `--config-dir <dir>` or `ARANA_CONFIG_DIR=<dir>` to keep
experiments out of your real `~/.arana`.

## Screenshots of the real window

```bash
JAVA_OPTS=-Darana.tour=/tmp/shots ./arana samples/demo
```

The tour (`MainWindow.runTour`) walks the app through its commands (send, headers, palette, Run All,
history, Settings, About, the Pauta window, the light theme), saves a PNG at each step into the folder, and
quits. It is a quick check that the real window works, and the source of `docs/screenshots/`. Start the
echo server first: the tour sends the demo's requests.

## The vendored repository, `m2-repo/`

`m2-repo/` is a Maven repository inside the checkout, declared in the pom with the id `in-project-fork`
(the id Editora uses). It holds:

| Artifact | Version | Why vendored |
|---|---|---|
| `io.github.adriandeleon:editora-http` | 0.1.1 (`editora-http.version`) | The `.http` engine shared with Editora, pinned to a release |
| `io.github.adriandeleon:richtextfx` | 0.11.7-inlay.4 | Editora's RichTextFX fork, for the highlighted response bodies |
| `io.github.adriandeleon:flowless` | 0.7.4-editora.1 | The Flowless fork that RichTextFX fork needs |

Each jar comes with its pom and `.sha256` files (and a sources jar where there is one). The RichTextFX
fork's pom pins JavaFX 21 and upstream Flowless; the pom excludes both so only JavaFX 27 and the Flowless
fork are used.

To try an unreleased engine, `mvn install` a snapshot in `../editora-http` and build with
`-Deditora-http.version=<its version>`. To move to a new engine release, add its files to `m2-repo/` and
bump `editora-http.version`.

## Packaging

**Not built yet.** There are no jpackage installers, no bundled Java runtime and no signed downloads;
those are pending Pauta rules tracked in [issue #1](https://github.com/adriandeleon/arana/issues/1). The
pom's `javafx-maven-plugin` carries a `jlink` configuration (launcher `arana`), but no release uses it.
When packaging lands, the installers must carry `LICENSE` and `NOTICE` (Pauta REPO-04), and this page
describes the commands. See [release.md](release.md) for the intended release flow.
