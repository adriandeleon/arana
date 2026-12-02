# 0002. Editora's RichTextFX and Flowless forks, vendored

- **Status:** accepted
- **Date:** 2026-12-02

## Context

Response bodies are highlighted, with line numbers and wrapping, in a `CodeArea`. RichTextFX is the library that
gives one; its upstream release pins JavaFX 21 and an upstream Flowless that predate JavaFX 27, which Arana runs on.
Editora, which shares Arana's engine and files, already maintains forks of both for JavaFX 27
(`io.github.adriandeleon:richtextfx` `0.11.7-inlay.4` and `flowless` `0.7.4-editora.1`), and publishes them to no
public registry.

## Decision

Use Editora's forks, the same versions, vendored in `m2-repo/` the way Editora vendors them (the repository id
`in-project-fork`), with their poms, sources and `.sha256` files. The pom excludes the fork's own JavaFX 21 and
upstream Flowless, so only JavaFX 27 and the Flowless fork are on the path. The release build gives the forks and
their dependencies (ReactFX, UndoFX, WellBehavedFX) module descriptors with moditect, Editora's, since jlink takes no
automatic module.

Rejected: upstream RichTextFX (JavaFX 21 and its Flowless break on JavaFX 27); a plain `TextArea` with no
highlighting; a WebView with a JavaScript highlighter (a browser engine in the image for one pane, and HTML for
every response).

## Consequences

- A checkout builds on its own: no sibling repository, no private registry.
- Moving to a new fork version means copying its jar, pom and sums into `m2-repo/` and bumping the pom's
  `richtextfx.version` or `flowless.version`, as Editora does.
- The moditect descriptors in the pom have to follow the forks' packages when those change.
