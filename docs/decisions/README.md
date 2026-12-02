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

Choices still waiting for one: the vendored RichTextFX and Flowless forks in `m2-repo/`, the pinned and vendored
`editora-http` release, and sharing Editora's history files by default.
