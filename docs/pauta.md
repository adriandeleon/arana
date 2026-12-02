# Pauta conformance

<!-- Generated from src/main/resources/com/arana/pauta.json by PautaConformanceTest (mvn test -Dpauta.write=true). Do not edit by hand. -->

Arana is built to [Pauta 6.2.0](https://pauta-project.dev/6.2.0/), the adl desktop apps guidelines. Its conformance is **Core**: Arana meets every MUST of this edition; 13 SHOULDs are pending.

13 pending · 1 deviation.

Every rule Arana does not meet yet is listed below, as the app's Pauta window lists it (Help → Pauta Conformance). The pending ones are tracked in their linked issue.

## Pending

| Rule | Level | What is different | Link |
|---|---|---|---|
| [ACC-07](https://pauta-project.dev/6.2.0/accessibility/#acc-07) | SHOULD | Releases aren't yet checked with Narrator or VoiceOver before they ship. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [ACC-09](https://pauta-project.dev/6.2.0/accessibility/#acc-09) | SHOULD | The app doesn't switch to a high-contrast theme when Windows high-contrast mode is on. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [DIAG-07](https://pauta-project.dev/6.2.0/diagnostics/#diag-07) | SHOULD | There is no Doctor page to check that Node.js and the rest of the setup are working. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [DOCS-03](https://pauta-project.dev/6.2.0/documentation/#docs-03) | SHOULD | Help's links open the website's unversioned docs: the site doesn't serve a page per version yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [ICON-04](https://pauta-project.dev/6.2.0/icons-and-color/#icon-04) | SHOULD | The app's colors don't yet come from a theme file built on shared color tokens. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [ICON-05](https://pauta-project.dev/6.2.0/icons-and-color/#icon-05) | SHOULD | The default themes are Primer Light and Dark, not the Caret & Ink pair. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [ICON-13](https://pauta-project.dev/6.2.0/icons-and-color/#icon-13) | SHOULD | The purple for PATCH and JSON booleans is a fixed pair of shades, not derived from the background. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [ICON-18](https://pauta-project.dev/6.2.0/icons-and-color/#icon-18) | SHOULD | Green, amber and red also decorate method badges, JSON values and the active environment. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [ICON-23](https://pauta-project.dev/6.2.0/icons-and-color/#icon-23) | SHOULD | Every file in the sidebar shows the same fixed icon, whatever its type. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [INTL-04](https://pauta-project.dev/6.2.0/i18n/#intl-04) | SHOULD | At 1024 px wide some rows are cut rather than wrapped: long request titles in the sidebar, the response's status line and Run All's title and addresses. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [KBD-18](https://pauta-project.dev/6.2.0/keyboard/#kbd-18) | SHOULD | On/off settings use check boxes, not switches that screen readers announce as toggles. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [MENU-18](https://pauta-project.dev/6.2.0/menus/#menu-18) | SHOULD | Menu rows and popups don't use the family's spacing, rounded corners and shadow yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [PAL-08](https://pauta-project.dev/6.2.0/templates/command-palette/#pal-08) | SHOULD | The palette's help key opens the command on the website's keybindings page, which doesn't serve a page per version yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |

## Deviation

| Rule | Level | What is different | Link |
|---|---|---|---|
| [DIAG-08](https://pauta-project.dev/6.2.0/diagnostics/#diag-08) | SHOULD | Arana saves every edit to its file within about a second, so there is no unsaved work to snapshot and offer back after a crash. | [Decision 0001](https://github.com/adriandeleon/arana/blob/master/docs/decisions/0001-save-as-you-type-instead-of-crash-snapshots.md) |
