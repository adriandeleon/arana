# Releasing

**Arana has no releases and no installers yet.** It is built and run from source
([building-and-packaging.md](building-and-packaging.md)). The release pipeline (jpackage installers with a
bundled runtime, signing, notarization, JReleaser) is pending Pauta rules, tracked in
[issue #1](https://github.com/adriandeleon/arana/issues/1). This page says what is in place and the flow
Arana intends to follow; the steps marked *not built yet* do not exist in the repository.

## What is in place

- **The version.** The pom's `<version>` is the one source: `0.1.0-SNAPSHOT` on `master` today. `AppInfo`
  reads it from `build-info.properties`, filtered at build time, with the commit and build time; About and
  `--version` show it.
- **The changelog.** `CHANGELOG.md` collects every change under `## [Unreleased]` as it lands.
- **The engine pin.** `editora-http.version` in the pom names the engine release, vendored in `m2-repo/`.
  An engine release comes first: release `editora-http`, add its jar, sources jar and pom (with their
  `.sha256` files) to `m2-repo/`, bump the property, and note it in the changelog.

## The intended flow

1. **Set the version** in a pull request: `./mvnw versions:set -DnewVersion=X.Y.Z
   -DgenerateBackupPoms=false`.
2. **Write the changelog**: rename `## [Unreleased]` in `CHANGELOG.md` to `## [X.Y.Z] - YYYY-MM-DD`, start a
   new empty Unreleased section, and update the link references at the bottom. That section becomes the
   release notes.
3. **Check by hand what CI cannot**: run the build on Windows and macOS with a screen reader (Narrator,
   VoiceOver) over the palette, a send and Settings (Pauta ACC-07).
4. Merge, then **tag the merge commit** `vX.Y.Z` and push the tag.
5. *Not built yet:* a release workflow builds installers on each OS, signs and notarizes them, and
   publishes a GitHub release with the changelog section as its notes.
6. Set the pom to the next `-SNAPSHOT` in a follow-up pull request.

Versions follow [Semantic Versioning](https://semver.org/spec/v2.0.0.html). Until 1.0.0, a minor version
may change behavior; the changelog says how.
