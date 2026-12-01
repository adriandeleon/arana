# Arana documentation

This folder is for **contributors**: how Arana is built, the conventions it keeps, and how it is tested
and released. The user documentation (getting started, the keyboard reference, Settings) will live on
Arana's website, which does not exist yet; until then the [README](../README.md) is the user's guide.
This folder never carries a second copy of the user docs.

**When these documents and the code disagree, the code wins**, and the document is fixed in the same
change.

| Document | What it covers |
|---|---|
| [architecture.md](architecture.md) | Packages, start-up, the engine boundary, how an edit, a send and a disk change flow |
| [conventions.md](conventions.md) | Commands, threading, caps, confirmations, nullness, formatting, CSS, docs in the same PR |
| [testing.md](testing.md) | The pure and headless FX suites, the round-trip and Pauta guard tests, coverage, CI |
| [gotchas.md](gotchas.md) | Things that cost real time and do not announce themselves |
| [building-and-packaging.md](building-and-packaging.md) | Building and running from source, `m2-repo/`, the tour screenshots, packaging (not built yet) |
| [release.md](release.md) | Versioning and the release flow Arana intends to follow (no releases yet) |
| [decisions/](decisions/README.md) | Architecture decision records |

Generated and supporting files:

| File | What it is |
|---|---|
| [pauta.md](pauta.md) | Arana's Pauta conformance page, generated from `pauta.json` (`./mvnw test -Dpauta.write=true`); never edit it by hand |
| [pauta-audit.md](pauta-audit.md), `pauta-audit.json` | The last audit against Pauta 6.2.0, written by the `pauta-audit` skill |
| [screenshots/](screenshots/) | Screenshots of the real window, used by the README and the Pauta pages |
