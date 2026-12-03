# Pauta conformance

<!-- Generated from src/main/resources/com/arana/pauta.json by PautaConformanceTest (mvn test -Dpauta.write=true). Do not edit by hand. -->

Arana is built to [Pauta 6.2.0](https://pauta-project.dev/6.2.0/), the adl desktop apps guidelines. Its conformance is **Core**: Arana meets every MUST of this edition; 1 SHOULD is pending.

1 pending · 1 deviation.

Every rule Arana does not meet yet is listed below, as the app's Pauta window lists it (Help → Pauta Conformance). The pending ones are tracked in their linked issue.

## Pending

| Rule | Level | What is different | Link |
|---|---|---|---|
| [ACC-07](https://pauta-project.dev/6.2.0/accessibility/#acc-07) | SHOULD | Releases aren't yet checked with Narrator or VoiceOver before they ship. | [#1](https://github.com/adriandeleon/arana/issues/1) |

## Deviation

| Rule | Level | What is different | Link |
|---|---|---|---|
| [DIAG-08](https://pauta-project.dev/6.2.0/diagnostics/#diag-08) | SHOULD | Arana saves every edit to its file within about a second, so there is no unsaved work to snapshot and offer back after a crash. | [Decision 0001](https://github.com/adriandeleon/arana/blob/master/docs/decisions/0001-save-as-you-type-instead-of-crash-snapshots.md) |
