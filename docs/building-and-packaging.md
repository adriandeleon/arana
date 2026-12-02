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

For the read-me and the website (DOCS-18), take them at twice the pixels, in each theme, from a fresh config
folder whose `settings.json` names the theme and whose `session.json` chooses the `dev` environment for the demo's
files:

```bash
JAVA_OPTS="-Darana.tour=/tmp/shots-dark -Darana.tourScale=2" ./arana --config-dir /tmp/cfg-dark samples/demo
```

`2-response.png` is the read-me's hero (`docs/screenshots/hero-light.png` and `hero-dark.png`); the website's
`public/screenshots/` takes the rest, as its README lists.

## The vendored repository, `m2-repo/`

`m2-repo/` is a Maven repository inside the checkout, declared in the pom with the id `in-project-fork`
(the id Editora uses). It holds:

| Artifact | Version | Why vendored |
|---|---|---|
| `io.github.adriandeleon:editora-http` | 0.2.0 (`editora-http.version`) | The `.http` engine shared with Editora, pinned to a release |
| `io.github.adriandeleon:richtextfx` | 0.11.7-inlay.4 | Editora's RichTextFX fork, for the highlighted response bodies |
| `io.github.adriandeleon:flowless` | 0.7.4-editora.1 | The Flowless fork that RichTextFX fork needs |

Each jar comes with its pom and `.sha256` files (and a sources jar where there is one). The RichTextFX
fork's pom pins JavaFX 21 and upstream Flowless; the pom excludes both so only JavaFX 27 and the Flowless
fork are used.

To try an unreleased engine, `mvn install` a snapshot in `../editora-http` and build with
`-Deditora-http.version=<its version>`. To move to a new engine release, add its files to `m2-repo/` and
bump `editora-http.version`.

## Packaging

```bash
./mvnw clean -Pdist package                            # the app image: target/dist/Arana (Arana.app on macOS)
./mvnw clean -Pdist -Dskip.installers=false package    # and this OS's installers: target/installers/
bash scripts/smoke-test.sh target/dist/Arana/bin/Arana /tmp/smoke   # launch it once (Linux path)
```

`clean` is not optional: an incremental compile can leave synthetic classes out of `target/classes`, and
jlink then ships an app that fails at its first keypress. jpackage builds only for the OS it runs on, so
each platform builds its own; `release.yml` runs all five targets.

The `dist` profile, in order, all at `package`:

1. **The module path.** The runtime dependencies are copied to `target/mods`. The RichTextFX fork,
   Flowless, ReactFX, UndoFX and WellBehavedFX are automatic modules, which jlink refuses: moditect writes
   each a module descriptor (Editora's), and the patched jars replace the plain ones. JavaFX's stub jars
   are dropped, its platform jars kept.
2. **The app image** (jpackage `app-image`): a jlinked Java runtime with only the modules Arana needs, and
   the launcher `Arana`, which starts `app.arana/app.arana.Main` with the options in the pom (the Prism
   pipeline per OS, a heap ceiling, the AOT cache, and the exports of `com.sun.glass.ui` that
   `MacOpenFiles` reads and, on macOS only, of `com.sun.glass.ui.mac`, through which `MacAppMenu` puts About and
   Settings in the application menu). On Windows a second launcher, `arana-cli`, runs the same main class with a
   console, so `arana-cli --help`, `--version` and `arana-cli http …` print where they were typed (CLI-11).
3. **`scripts/add-notices.sh`** copies `LICENSE` and `NOTICE` beside the app's jars (REPO-04).
4. **The stylesheets precompiled:** `StyleCompiler` writes a `.bss` beside `arana.css` and `ui-font.css`
   (at `process-classes`, before the jar), which loads without being parsed; the app takes it at 100% zoom and
   scales the `.css` at any other (PERF-17).
5. **`scripts/aot-train.sh`** starts the packaged app once (`-Darana.aotTrain=1`), lets the window settle
   and records a JDK 25 AOT cache, `arana.aot`, into the image (REL-10). It trains with the launcher's own
   module options, which the JVM checks; a missing or stale cache is a warning and a normal, slower start.
   It needs a display (Linux: `xvfb-run`).
6. **macOS:** `scripts/fix-mac-bundle-version.sh` writes the real version into `Info.plist` (jpackage
   refuses a 0.x version there, so it builds 0.1.0 as 1.1.0), declares `.http` as a document type so
   Finder can open one with Arana (CLI-07), and re-seals the bundle; `scripts/sign-mac-app.sh` signs it with
   a Developer ID when `ARANA_MAC_SIGN_IDENTITY` is set.
7. **`scripts/build-installers.sh`** (with `-Dskip.installers=false`) wraps the image: a `.dmg` on macOS,
   an `.msi` on Windows (per-user, with a Start-menu entry), and on Linux a `.deb` and an `.rpm` (with the
   desktop entry, whose `StartupWMClass` groups the window under its launcher, REL-08; the deb also owns
   the AppStream metainfo and the theme icon, REL-09), a `.tar.gz` of the image, and an `.AppImage`.
   Linux needs `fakeroot`, `rpm` and `appstream`; Windows needs WiX 3.14.

The installers carry the icon from `packaging/icons/` (REPO-10) and the files in `packaging/`: the Linux
desktop entry, metainfo, `AppRun` and the family's public signing key, the macOS entitlements, and the
Windows console launcher's properties.

**Start-up time** (PERF-19): `scripts/measure-startup.sh target/dist/Arana/bin/Arana 7` launches the packaged app
seven times, each cold in a fresh config folder, and prints the median of each phase mark (`main`, `prepared`,
`window`, `first-paint`, in milliseconds from the process's start; `StartupMarks`). Every start logs its marks in
the Debug Log too. **A stall** (PERF-20): `-Darana.sampleFx` (or `ARANA_SAMPLE_FX`), empty for 500 ms or set to a
threshold in milliseconds, logs the FX thread's stack whenever it stops answering for that long.

The packaged app's hooks, all system properties: `-Darana.startupMarks=<file>` writes the phase marks there after
the first paint, then exits; `-Darana.smokeTest=<file>` writes `window-shown` to
the file once the window is up, then exits (`scripts/smoke-test.sh`, REL-29); `-Darana.aotTrain=1` exits
once the window has settled. See [release.md](release.md) for the release workflow, signing and secrets.
