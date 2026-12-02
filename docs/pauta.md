# Pauta conformance

<!-- Generated from src/main/resources/com/arana/pauta.json by PautaConformanceTest (mvn test -Dpauta.write=true). Do not edit by hand. -->

Arana is built to [Pauta 6.2.0](https://pauta-project.dev/6.2.0/), the adl desktop apps guidelines. Its conformance is **Core**: Arana meets every MUST of this edition; 6 SHOULDs are pending.

6 pending · 1 deviation.

Every rule Arana does not meet yet is listed below, as the app's Pauta window lists it (Help → Pauta Conformance). The pending ones are tracked in their linked issue.

## Pending

| Rule | Level | What is different | Link |
|---|---|---|---|
| [ACC-07](https://pauta-project.dev/6.2.0/accessibility/#acc-07) | SHOULD | Releases aren't yet checked with Narrator or VoiceOver before they ship. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [DIAG-07](https://pauta-project.dev/6.2.0/diagnostics/#diag-07) | SHOULD | There is no Doctor page to check that Node.js and the rest of the setup are working. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [ICON-04](https://pauta-project.dev/6.2.0/icons-and-color/#icon-04) | SHOULD | The app's colors don't yet come from a theme file built on shared color tokens. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [ICON-05](https://pauta-project.dev/6.2.0/icons-and-color/#icon-05) | SHOULD | The default themes are Primer Light and Dark, not the Caret & Ink pair. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [ICON-18](https://pauta-project.dev/6.2.0/icons-and-color/#icon-18) | SHOULD | Green, amber and red also decorate method badges, JSON values and the active environment. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [INTL-04](https://pauta-project.dev/6.2.0/i18n/#intl-04) | SHOULD | At 1024 px wide some rows are cut rather than wrapped: long request titles in the sidebar, the response's status line and Run All's title and addresses. | [#1](https://github.com/adriandeleon/arana/issues/1) |

## Deviation

| Rule | Level | What is different | Link |
|---|---|---|---|
| [DIAG-08](https://pauta-project.dev/6.2.0/diagnostics/#diag-08) | SHOULD | Arana saves every edit to its file within about a second, so there is no unsaved work to snapshot and offer back after a crash. | [Decision 0001](https://github.com/adriandeleon/arana/blob/master/docs/decisions/0001-save-as-you-type-instead-of-crash-snapshots.md) |
