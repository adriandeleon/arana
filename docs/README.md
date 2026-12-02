# Arana documentation

This folder is for **contributors**: how Arana is built, the conventions it keeps, and how it is tested
and released. The user documentation (getting started, the keyboard reference, Settings) lives on
[Arana's website](https://adriandeleon.github.io/arana-website/docs/), in its own repository,
[adriandeleon/arana-website](https://github.com/adriandeleon/arana-website) (DOCS-02). This folder never carries
a second copy of it.

**When these documents and the code disagree, the code wins**, and the document is fixed in the same
change.

| Document | What it covers |
|---|---|
| [architecture.md](architecture.md) | Packages, start-up, the engine boundary, how an edit, a send and a disk change flow |
| [conventions.md](conventions.md) | Commands, threading, caps, confirmations, nullness, formatting, CSS, docs in the same PR |
| [testing.md](testing.md) | The pure and headless FX suites, the round-trip and Pauta guard tests, coverage, CI |
| [gotchas.md](gotchas.md) | Things that cost real time and do not announce themselves |
| [building-and-packaging.md](building-and-packaging.md) | Building and running from source, `m2-repo/`, the tour screenshots, packaging |
| [release.md](release.md) | Versioning, the release workflow, signing and its secrets |
| [decisions/](decisions/README.md) | Architecture decision records |

Generated and supporting files:

| File | What it is |
|---|---|
| [pauta.md](pauta.md) | Arana's Pauta conformance, generated from `pauta.json` (`./mvnw test -Dpauta.write=true`); never edit it by hand. The website's page is generated from the same file |
| [pauta-audit.md](pauta-audit.md), `pauta-audit.json` | The last audit against Pauta 6.2.0, written by the `pauta-audit` skill |
| [screenshots/](screenshots/) | Screenshots of the real window, used by the README and the Pauta pages |
