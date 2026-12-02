# Contributing to Arana

Thank you for helping. Report a bug or propose a change in the
[issue tracker](https://github.com/adriandeleon/arana/issues). For a bug, Help → About Arana → Copy details
gives the version, commit and system to paste in, and `arana-session.log` in the config folder has the
run's log.

## Build and run

You need **JDK 25** (Temurin is what CI uses). The Maven Wrapper fetches Maven.

```bash
./mvnw verify                  # what CI runs: compile with NullAway, every test, coverage floors
./arana samples/demo           # run from source (start python3 samples/demo/server.py first)
./arana http -e dev samples/demo/users.http   # the command-line runner
```

The app keeps its settings in `~/.arana`. For experiments, run with `--dev` (`~/.arana-dev`) or
`ARANA_CONFIG_DIR=/tmp/scratch ./arana samples/demo`.
[docs/building-and-packaging.md](docs/building-and-packaging.md) has the rest.

## Tests

- Pure tests: JUnit Jupiter, no toolkit. Put a decision in a pure class and test it there.
- FX tests: tagged `fx`, run on JavaFX's Headless glass platform: no display needed.
- `./mvnw test -DexcludedGroups=fx` runs the pure suite alone.
- `./mvnw verify` fails below the coverage floors in `pom.xml`.

[docs/testing.md](docs/testing.md) has more.

## Style

- `./mvnw spotless:apply` formats Java with Palantir Java Format; CI's Format job runs `spotless:check`
  and rejects unformatted code.
- Every package is `@NullMarked`; NullAway fails the build on a possible null dereference.
- Every action is a command in the one registry, with a key where it makes sense.
- [docs/conventions.md](docs/conventions.md) has the rest, and [docs/gotchas.md](docs/gotchas.md) what
  tends to bite.

## The icon

`branding/arana.svg` is the one source. After changing it, run `scripts/make-icons.sh` and commit what it
writes: `packaging/icons/arana.{png,ico,icns}` for installers and the window icons in
`src/main/resources/app/arana/icons/`. The build doesn't regenerate them. The script needs `rsvg-convert`
(librsvg), ImageMagick 7 (`magick`) and a JDK.

## Pull requests

1. Branch from `master` (`feat/…`, `fix/…`, `docs/…`).
2. Keep one change in one pull request, with its tests. **Docs change in the same pull request**: an entry
   in `CHANGELOG.md` under `## [Unreleased]`, opening with a bold one-line summary for users, and the
   guides in `docs/` it touches. A behavior change with no docs change is not done.
3. Before UI structure changes (new windows, menus, toolbars, panes), open an issue to agree on it first.
4. `./mvnw spotless:apply` and `./mvnw verify` pass locally.
5. CI runs **Format** and **Build & Test**; both are required checks on `master`, so both must pass.

By contributing you agree that your contributions are licensed under the [MIT License](LICENSE).
