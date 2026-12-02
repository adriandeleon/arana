# 0003. The engine is a pinned, vendored editora-http release

- **Status:** accepted
- **Date:** 2026-12-02

## Context

Arana parses, resolves and runs `.http` files with `editora-http`, the engine Editora uses: the parser,
environments, variables, `@assert` and `@capture`, JavaScript handlers, response files, cURL, the history files and
the command-line runner. Being compatible with Editora means running the same engine, not a copy of its rules. The
engine is its own repository, and is not published to Maven Central.

## Decision

Depend on a released engine, pinned by `editora-http.version` in the pom, with its jar, sources jar and pom (and
their `.sha256` files) vendored in `m2-repo/`. A change Arana needs in the engine is made there and released first;
Arana then moves its pin, and the changelog says so.

Rejected: a sibling checkout built together (`../editora-http`), which a clone of Arana alone can't build; a
snapshot dependency, which changes under a build that didn't change; copying the engine's code into Arana, which
would drift from Editora's.

## Consequences

- A checkout builds offline and reproducibly, and `arana http` behaves as `editora http` of the same engine.
- An engine fix reaches Arana only through a release and a pin bump: one more step, on purpose.
- To try unreleased engine changes, `mvn install` a snapshot in `../editora-http` and build with
  `-Deditora-http.version=<its version>`; never commit that pin.
