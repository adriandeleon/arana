# Architecture decision records

One file per decision, `NNNN-slug.md`, numbered and never rewritten: a later decision supersedes an
earlier one and says which. Each has a status and a date, then three parts: **Context** (what forced the
choice), **Decision** (what was chosen, and what was rejected) and **Consequences** (what it costs).

Write one for any choice a newcomer would question: a fork, a rejected dependency, a storage format, an
escape hatch (Pauta DOCS-13). A Pauta `deviation` in `pauta.json` links its record here.

## Records

| # | Title | Status |
|---|---|---|
| [0001](0001-save-as-you-type-instead-of-crash-snapshots.md) | Save as you type instead of crash snapshots (a deviation from DIAG-08) | accepted |
| [0002](0002-editoras-richtextfx-and-flowless-forks.md) | Editora's RichTextFX and Flowless forks, vendored | accepted |
| [0003](0003-the-engine-is-a-pinned-vendored-release.md) | The engine is a pinned, vendored editora-http release | accepted |
| [0004](0004-share-editoras-history-files-by-default.md) | Share Editora's history files by default | accepted |
