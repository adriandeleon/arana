# Pauta conformance

<!-- Generated from src/main/resources/com/arana/pauta.json by PautaConformanceTest (mvn test -Dpauta.write=true). Do not edit by hand. -->

Arana works toward [Pauta 6.2.0](https://pauta-project.dev/6.2.0/), the adl desktop apps guidelines. Its conformance is **Partial**: Arana does not meet every MUST yet: 106 are pending.

207 pending.

Every rule Arana does not meet yet is listed below, as the app's Pauta window lists it (Help → Pauta Conformance). The pending ones are tracked in their linked issue.

## Pending

| Rule | Level | What is different | Link |
|---|---|---|---|
| [ABOUT-01](https://pauta-project.dev/6.2.0/templates/about/#about-01) | MUST | On macOS, About isn't in the application menu yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [ABOUT-02](https://pauta-project.dev/6.2.0/templates/about/#about-02) | MUST | About can't show an update check result; the app doesn't check for updates yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [ABOUT-05](https://pauta-project.dev/6.2.0/templates/about/#about-05) | MUST | About's guidelines edition link is English only; there are no translations yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [ACC-01](https://pauta-project.dev/6.2.0/accessibility/#acc-01) | MUST | There is no automated check yet that every control has a name a screen reader can read. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [CLI-02](https://pauta-project.dev/6.2.0/command-line/#cli-02) | MUST | There are no --config-dir or --dev flags to run with a separate config folder. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [CLI-05](https://pauta-project.dev/6.2.0/command-line/#cli-05) | MUST | There is no --report flag to write a problem report when the app won't start. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [CLI-07](https://pauta-project.dev/6.2.0/command-line/#cli-07) | MUST | Launching again starts a second copy instead of handing off to the one already running. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [CLI-11](https://pauta-project.dev/6.2.0/command-line/#cli-11) | MUST | On Windows there is no console launcher, so --help output may not appear in the terminal. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [CONF-14](https://pauta-project.dev/6.2.0/templates/confirm-dialog/#conf-14) | MUST | Dialog buttons include stock OK and Cancel labels and fixed English words that can't be translated. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [DIAG-01](https://pauta-project.dev/6.2.0/diagnostics/#diag-01) | MUST | Status messages fade away and can't be reviewed later; there is no message log yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [DIAG-02](https://pauta-project.dev/6.2.0/diagnostics/#diag-02) | MUST | Errors aren't kept in a log file, so a crash leaves nothing to look at on the next launch. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [DIAG-03](https://pauta-project.dev/6.2.0/diagnostics/#diag-03) | MUST | There is no Debug Log window to view, copy or export errors. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [DIAG-04](https://pauta-project.dev/6.2.0/diagnostics/#diag-04) | MUST | Unexpected errors aren't caught and reported in the app; they only reach the console. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [DIAG-05](https://pauta-project.dev/6.2.0/diagnostics/#diag-05) | MUST | The app doesn't check for new versions yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [DIAG-06](https://pauta-project.dev/6.2.0/diagnostics/#diag-06) | MUST | There is no Report a Problem command to gather version and log details for a bug report. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [DIAG-09](https://pauta-project.dev/6.2.0/diagnostics/#diag-09) | MUST | The app doesn't tell you when a newer version is available. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [DIAG-10](https://pauta-project.dev/6.2.0/diagnostics/#diag-10) | MUST | There is no Check for Updates command, nor a setting for automatic checks. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [DIAG-11](https://pauta-project.dev/6.2.0/diagnostics/#diag-11) | MUST | There is no problem report yet, so nothing redacts paths, names or tokens from one. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [DIAG-12](https://pauta-project.dev/6.2.0/diagnostics/#diag-12) | MUST | There is no Report a Problem window to review a report and open a prefilled GitHub issue. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [DIAG-13](https://pauta-project.dev/6.2.0/diagnostics/#diag-13) | MUST | Problem reports can't be sent to a prefilled GitHub issue yet, long or short. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [DOCS-01](https://pauta-project.dev/6.2.0/documentation/#docs-01) | MUST | There is no user documentation yet; the app has no website. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [DOCS-02](https://pauta-project.dev/6.2.0/documentation/#docs-02) | MUST | There is no website to hold the user documentation yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [DOCS-05](https://pauta-project.dev/6.2.0/documentation/#docs-05) | MUST | There are no releases yet, so there are no release notes for users. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [DOCS-06](https://pauta-project.dev/6.2.0/documentation/#docs-06) | MUST | There is no Documentation command or Help menu row yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [DOCS-12](https://pauta-project.dev/6.2.0/documentation/#docs-12) | MUST | The contributor docs folder has no index yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [DOCS-14](https://pauta-project.dev/6.2.0/documentation/#docs-14) | MUST | There is no contributing guide pointing into the contributor docs yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [DOCS-16](https://pauta-project.dev/6.2.0/documentation/#docs-16) | MUST | Changes aren't recorded in a changelog as they land yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [DOCS-17](https://pauta-project.dev/6.2.0/documentation/#docs-17) | MUST | The contributor guides don't yet say that the code wins when docs and code disagree. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [FIND-01](https://pauta-project.dev/6.2.0/templates/find-bar/#find-01) | MUST | There is no find bar in the response body or the request source yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [FIND-02](https://pauta-project.dev/6.2.0/templates/find-bar/#find-02) | MUST | There is no find bar yet, so no search as you type and no match count. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [FIND-03](https://pauta-project.dev/6.2.0/templates/find-bar/#find-03) | MUST | There is no message log yet, so there is no filter to narrow one. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [FIND-06](https://pauta-project.dev/6.2.0/templates/find-bar/#find-06) | MUST | There is no find bar yet, so Enter and Shift+Enter can't step through matches. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [FIND-07](https://pauta-project.dev/6.2.0/templates/find-bar/#find-07) | MUST | There is no find bar yet to close with Escape. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [ICON-01](https://pauta-project.dev/6.2.0/icons-and-color/#icon-01) | MUST | The Inter typeface isn't applied to windows, dialogs and tooltips yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [ICON-02](https://pauta-project.dev/6.2.0/icons-and-color/#icon-02) | MUST | Inter isn't bundled yet, so the interface uses whatever font the system provides. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [ICON-07](https://pauta-project.dev/6.2.0/icons-and-color/#icon-07) | MUST | Status colors aren't defined in one place yet, so a theme can't adjust them consistently. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [ICON-08](https://pauta-project.dev/6.2.0/icons-and-color/#icon-08) | MUST | The palette's backdrop and shadow use fixed colors that don't follow the theme. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [ICON-09](https://pauta-project.dev/6.2.0/icons-and-color/#icon-09) | MUST | Some readable text, like comments and palette labels, uses a faint color with too little contrast. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [ICON-10](https://pauta-project.dev/6.2.0/icons-and-color/#icon-10) | MUST | Colored status text isn't yet checked for readable contrast in either theme. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [ICON-11](https://pauta-project.dev/6.2.0/icons-and-color/#icon-11) | MUST | Text on strong colored fills isn't yet checked for readable contrast. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [ICON-12](https://pauta-project.dev/6.2.0/icons-and-color/#icon-12) | MUST | There is no single focus ring color yet, nor a check that it stands out on every background. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [ICON-16](https://pauta-project.dev/6.2.0/icons-and-color/#icon-16) | MUST | The theme can't follow the system's light or dark mode yet; you pick Light or Dark. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [ICON-24](https://pauta-project.dev/6.2.0/icons-and-color/#icon-24) | MUST | The icon set the app ships isn't credited with its license yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [INTL-01](https://pauta-project.dev/6.2.0/i18n/#intl-01) | MUST | The app is English only; there are no translations yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [INTL-08](https://pauta-project.dev/6.2.0/i18n/#intl-08) | MUST | There are no translation catalogs yet to keep complete. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [INTL-14](https://pauta-project.dev/6.2.0/i18n/#intl-14) | MUST | Messages from the bundled HTTP engine stay in English even when your system uses Spanish, French or German. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [KBD-03](https://pauta-project.dev/6.2.0/keyboard/#kbd-03) | MUST | Command names are fixed English text, and commands have no one-line description yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [KBD-09](https://pauta-project.dev/6.2.0/keyboard/#kbd-09) | MUST | There are no Emacs or CUA keymaps to choose from yet; every shortcut is fixed in the app. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [KBD-11](https://pauta-project.dev/6.2.0/keyboard/#kbd-11) | MUST | Shortcuts can't be changed yet; every chord is fixed. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [KBD-16](https://pauta-project.dev/6.2.0/keyboard/#kbd-16) | MUST | Not every button and field shows a clear focus ring when you reach it with the keyboard yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [KBD-21](https://pauta-project.dev/6.2.0/keyboard/#kbd-21) | MUST | There is no separate macOS keymap yet; macOS gets the same shortcuts with Cmd in place of Ctrl. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [MENU-15](https://pauta-project.dev/6.2.0/menus/#menu-15) | MUST | Menu shortcuts aren't drawn in a keyboard color, and the environment menu's shortcut is fixed text. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [MENU-16](https://pauta-project.dev/6.2.0/menus/#menu-16) | MUST | Menus use the theme's font at fixed sizes rather than the family font, and don't scale with a zoom. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [OS-02](https://pauta-project.dev/6.2.0/same-on-every-os/#os-02) | MUST | The app doesn't yet decide in one place which OS it runs on, so per-OS behavior can drift. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [PAL-01](https://pauta-project.dev/6.2.0/templates/command-palette/#pal-01) | MUST | The command that opens the palette isn't under its standard name yet, so shared keymaps won't find it. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [PAL-02](https://pauta-project.dev/6.2.0/templates/command-palette/#pal-02) | MUST | The palette hides commands that can't run right now and shows no descriptions. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [PAUTA-13](https://pauta-project.dev/6.2.0/conformance/#pauta-13) | MUST | There is no website yet, so there is no conformance page in the user docs. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [PAUTA-15](https://pauta-project.dev/6.2.0/conformance/#pauta-15) | MUST | The read-me's conformance badge and line link a page in the repository, not one on the website. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [PERF-01](https://pauta-project.dev/6.2.0/performance/#perf-01) | MUST | Sending a request or editing a large .http file can briefly freeze the window while it is parsed. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [PERF-08](https://pauta-project.dev/6.2.0/performance/#perf-08) | MUST | Editing a param or header redoes work for every row on each keystroke, which slows big requests. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [PERF-12](https://pauta-project.dev/6.2.0/performance/#perf-12) | MUST | Files are read in whole with no size limit, so a very large file can stall or crash the app. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [PERF-14](https://pauta-project.dev/6.2.0/performance/#perf-14) | MUST | Start-up builds hidden views, like the Command Palette and every request tab, before the window shows. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [PLAT-08](https://pauta-project.dev/6.2.0/platform/#plat-08) | MUST | Building from source needs Maven installed; there is no bundled Maven wrapper yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [PLAT-09](https://pauta-project.dev/6.2.0/platform/#plat-09) | MUST | Missing-value mistakes aren't caught when the app is compiled yet, so they can surface as crashes. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [PLAT-10](https://pauta-project.dev/6.2.0/platform/#plat-10) | MUST | Code formatting isn't enforced yet; CI doesn't check that changes are formatted. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [PLAT-11](https://pauta-project.dev/6.2.0/platform/#plat-11) | MUST | Tests can't run the interface without a display yet, so window behavior isn't tested. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [PLAT-12](https://pauta-project.dev/6.2.0/platform/#plat-12) | MUST | Test coverage isn't measured or enforced by the build yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [QUAL-06](https://pauta-project.dev/6.2.0/quality/#qual-06) | MUST | There are no interface tests yet, so none are tagged to run apart from the plain tests. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [REL-01](https://pauta-project.dev/6.2.0/release/#rel-01) | MUST | There are no installers for Linux, macOS or Windows yet; the app is built from source. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [REL-03](https://pauta-project.dev/6.2.0/release/#rel-03) | MUST | There are no GitHub releases with attached downloads and checksums yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [REL-05](https://pauta-project.dev/6.2.0/release/#rel-05) | MUST | Versions aren't tied to release tags yet, since there is no release process. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [REL-11](https://pauta-project.dev/6.2.0/release/#rel-11) | MUST | There are no .dmg, .msi, .deb, .rpm, AppImage or .tar.gz downloads yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [REL-15](https://pauta-project.dev/6.2.0/release/#rel-15) | MUST | There is no signed, notarized macOS download yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [REL-16](https://pauta-project.dev/6.2.0/release/#rel-16) | MUST | Linux downloads aren't signed yet, so their origin can't be verified. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [REL-18](https://pauta-project.dev/6.2.0/release/#rel-18) | MUST | Downloads have no build provenance attestation yet, so you can't verify where they were built. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [REL-19](https://pauta-project.dev/6.2.0/release/#rel-19) | MUST | CI doesn't check formatting or enforce test coverage yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [REL-20](https://pauta-project.dev/6.2.0/release/#rel-20) | MUST | Tests run only on Linux, so Windows- or macOS-only bugs can slip through. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [REL-21](https://pauta-project.dev/6.2.0/release/#rel-21) | MUST | There is no release workflow yet; nothing builds a release from a version tag. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [REL-23](https://pauta-project.dev/6.2.0/release/#rel-23) | MUST | Dependencies and CI actions aren't updated automatically yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [REL-27](https://pauta-project.dev/6.2.0/release/#rel-27) | MUST | CI keeps test reports only when tests fail and doesn't publish coverage yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [REL-28](https://pauta-project.dev/6.2.0/release/#rel-28) | MUST | There is no release signing yet, so builds without signing keys aren't handled specially. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [REL-29](https://pauta-project.dev/6.2.0/release/#rel-29) | MUST | Packaged builds aren't launched on each OS before a release yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [REL-30](https://pauta-project.dev/6.2.0/release/#rel-30) | MUST | There is no release process yet that waits for the tests to pass. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [REPO-01](https://pauta-project.dev/6.2.0/repository/#repo-01) | MUST | The read-me has no logo, screenshot, install steps or website link yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [REPO-02](https://pauta-project.dev/6.2.0/repository/#repo-02) | MUST | There is no changelog yet, so changes aren't listed for users. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [REPO-04](https://pauta-project.dev/6.2.0/repository/#repo-04) | MUST | There is no notice listing the bundled components and their licenses yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [REPO-05](https://pauta-project.dev/6.2.0/repository/#repo-05) | MUST | The guide for coding agents doesn't cover worktrees or the change checklist yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [REPO-06](https://pauta-project.dev/6.2.0/repository/#repo-06) | MUST | There is no contributing guide yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [REPO-07](https://pauta-project.dev/6.2.0/repository/#repo-07) | MUST | The contributor guides on architecture, conventions, testing and releasing aren't written yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [REPO-09](https://pauta-project.dev/6.2.0/repository/#repo-09) | MUST | There is no bug report form and no Report a Problem command yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [REPO-10](https://pauta-project.dev/6.2.0/repository/#repo-10) | MUST | The app has no icon yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [SET-02](https://pauta-project.dev/6.2.0/settings/#set-02) | MUST | The Settings window has no page icons and no search field. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [SET-03](https://pauta-project.dev/6.2.0/settings/#set-03) | MUST | Settings can't be searched yet; you browse the pages to find an option. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [SET-06](https://pauta-project.dev/6.2.0/settings/#set-06) | MUST | Most settings, like font size or line wrap, can't be changed from the Command Palette yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [SET-07](https://pauta-project.dev/6.2.0/settings/#set-07) | MUST | Config is kept in the XDG config folder rather than ~/.arana, and can't be pointed elsewhere. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [SET-09](https://pauta-project.dev/6.2.0/settings/#set-09) | MUST | The settings file has no version, so future upgrades can't migrate it safely. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [SET-10](https://pauta-project.dev/6.2.0/settings/#set-10) | MUST | A settings file from a newer version isn't backed up before this version overwrites it. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [SET-11](https://pauta-project.dev/6.2.0/settings/#set-11) | MUST | Out-of-range settings aren't corrected on load, and a damaged settings file is overwritten without a backup. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [SET-12](https://pauta-project.dev/6.2.0/settings/#set-12) | MUST | You can't export or import your configuration yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [TABS-13](https://pauta-project.dev/6.2.0/tabs-and-panels/#tabs-13) | MUST | The sidebar's show/hide command doesn't use the standard tool panel name yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [TBAR-03](https://pauta-project.dev/6.2.0/toolbars-and-tooltips/#tbar-03) | MUST | Button tooltips have their shortcuts written in, so they say Ctrl even on macOS. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [WIN-01](https://pauta-project.dev/6.2.0/window-shell/#win-01) | MUST | The status bar can't be hidden yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [WIN-03](https://pauta-project.dev/6.2.0/window-shell/#win-03) | MUST | On Windows and Linux the menu bar sits below the title bar, not in it. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [WIN-11](https://pauta-project.dev/6.2.0/window-shell/#win-11) | MUST | Dialog buttons follow each system's order rather than one order on every system. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [WIN-12](https://pauta-project.dev/6.2.0/window-shell/#win-12) | MUST | The interface can't be zoomed yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [WIN-16](https://pauta-project.dev/6.2.0/window-shell/#win-16) | MUST | Status messages aren't colored by severity and can't be clicked to open a message log yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [ABOUT-10](https://pauta-project.dev/6.2.0/templates/about/#about-10) | SHOULD | About has no highlighted update-available line yet, since the app doesn't check for updates. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [ACC-02](https://pauta-project.dev/6.2.0/accessibility/#acc-02) | SHOULD | The request title you rename by double-click isn't exposed to screen readers as a control. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [ACC-06](https://pauta-project.dev/6.2.0/accessibility/#acc-06) | SHOULD | There are no commands yet to move focus to the next or previous area of the window. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [ACC-07](https://pauta-project.dev/6.2.0/accessibility/#acc-07) | SHOULD | Releases aren't yet checked with Narrator or VoiceOver before they ship. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [ACC-08](https://pauta-project.dev/6.2.0/accessibility/#acc-08) | SHOULD | Screen readers aren't told which palette row is selected as you move through the list. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [ACC-09](https://pauta-project.dev/6.2.0/accessibility/#acc-09) | SHOULD | The app doesn't switch to a high-contrast theme when Windows high-contrast mode is on. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [CLI-03](https://pauta-project.dev/6.2.0/command-line/#cli-03) | SHOULD | There is no --new-instance flag; every launch already starts its own copy. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [CLI-04](https://pauta-project.dev/6.2.0/command-line/#cli-04) | SHOULD | There is no --no-session flag; the app always reopens your last folder and request. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [CLI-06](https://pauta-project.dev/6.2.0/command-line/#cli-06) | SHOULD | Only one folder opens from the command line; extra files you name are ignored. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [CLI-08](https://pauta-project.dev/6.2.0/command-line/#cli-08) | SHOULD | Two copies using the same config folder don't know about each other and can overwrite each other's settings. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [CLI-09](https://pauta-project.dev/6.2.0/command-line/#cli-09) | SHOULD | Java's desktop toolkit isn't kept headless at start-up, which can add start-up cost. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [CONF-10](https://pauta-project.dev/6.2.0/templates/confirm-dialog/#conf-10) | SHOULD | Deleting a request doesn't warn that it can't be undone. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [CONF-12](https://pauta-project.dev/6.2.0/templates/confirm-dialog/#conf-12) | SHOULD | Confirmation questions can't be tested without a screen yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [DIAG-07](https://pauta-project.dev/6.2.0/diagnostics/#diag-07) | SHOULD | There is no Doctor page to check that Node.js and the rest of the setup are working. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [DIAG-08](https://pauta-project.dev/6.2.0/diagnostics/#diag-08) | SHOULD | Unsaved edits aren't snapshotted, so nothing is offered back after a crash. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [DOCS-03](https://pauta-project.dev/6.2.0/documentation/#docs-03) | SHOULD | Links into the docs don't open the docs for the running version yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [DOCS-04](https://pauta-project.dev/6.2.0/documentation/#docs-04) | SHOULD | There is no website whose docs are generated from the app yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [DOCS-08](https://pauta-project.dev/6.2.0/documentation/#docs-08) | SHOULD | Help's keyboard reference lists only the commands available right now, not every key. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [DOCS-13](https://pauta-project.dev/6.2.0/documentation/#docs-13) | SHOULD | Design choices, such as the vendored text viewer, have no written decision records yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [DOCS-15](https://pauta-project.dev/6.2.0/documentation/#docs-15) | SHOULD | Two code comments are misplaced and document nothing. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [DOCS-18](https://pauta-project.dev/6.2.0/documentation/#docs-18) | SHOULD | The read-me has no screenshot, and screenshots are taken at normal rather than double resolution. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [FIND-04](https://pauta-project.dev/6.2.0/templates/find-bar/#find-04) | SHOULD | There is no Find command or shortcut yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [FIND-05](https://pauta-project.dev/6.2.0/templates/find-bar/#find-05) | SHOULD | Matches can't be highlighted yet, since there is no find bar. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [FIND-09](https://pauta-project.dev/6.2.0/templates/find-bar/#find-09) | SHOULD | There is no find bar yet, so there are no find fields for editing keys to act on. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [FIND-10](https://pauta-project.dev/6.2.0/templates/find-bar/#find-10) | SHOULD | There is no find bar yet, so nothing tells you when a search finds nothing. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [ICON-04](https://pauta-project.dev/6.2.0/icons-and-color/#icon-04) | SHOULD | The app's colors don't yet come from a theme file built on shared color tokens. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [ICON-05](https://pauta-project.dev/6.2.0/icons-and-color/#icon-05) | SHOULD | The default themes are Primer Light and Dark, not the Caret & Ink pair. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [ICON-06](https://pauta-project.dev/6.2.0/icons-and-color/#icon-06) | SHOULD | Shortcut chips are muted gray rather than the dedicated periwinkle keyboard color. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [ICON-13](https://pauta-project.dev/6.2.0/icons-and-color/#icon-13) | SHOULD | The purple for PATCH and JSON booleans is a fixed pair of shades, not derived from the background. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [ICON-14](https://pauta-project.dev/6.2.0/icons-and-color/#icon-14) | SHOULD | No automated test checks the themes' color contrast yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [ICON-18](https://pauta-project.dev/6.2.0/icons-and-color/#icon-18) | SHOULD | Green, amber and red also decorate method badges, JSON values and the active environment. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [ICON-23](https://pauta-project.dev/6.2.0/icons-and-color/#icon-23) | SHOULD | Every file in the sidebar shows the same fixed icon, whatever its type. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [INTL-02](https://pauta-project.dev/6.2.0/i18n/#intl-02) | SHOULD | There is no language picker in Settings yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [INTL-03](https://pauta-project.dev/6.2.0/i18n/#intl-03) | SHOULD | There are no translations yet, so none can be checked for leftover English. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [INTL-04](https://pauta-project.dev/6.2.0/i18n/#intl-04) | SHOULD | The layout hasn't been checked in other languages, since only English exists. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [INTL-07](https://pauta-project.dev/6.2.0/i18n/#intl-07) | SHOULD | Interface text is written in English directly in the code, so it can't be translated yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [INTL-09](https://pauta-project.dev/6.2.0/i18n/#intl-09) | SHOULD | There are no translation catalogs yet, so apostrophes in translated messages aren't handled. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [INTL-10](https://pauta-project.dev/6.2.0/i18n/#intl-10) | SHOULD | There are no message catalogs yet to show numbers like ports without digit grouping. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [INTL-11](https://pauta-project.dev/6.2.0/i18n/#intl-11) | SHOULD | There are no translations yet, so nothing keeps technical names untranslated. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [INTL-12](https://pauta-project.dev/6.2.0/i18n/#intl-12) | SHOULD | Messages with counts aren't worded per language for singular and plural yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [KBD-04](https://pauta-project.dev/6.2.0/keyboard/#kbd-04) | SHOULD | Commands that can't run right now are hidden from the palette instead of grayed with a reason. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [KBD-06](https://pauta-project.dev/6.2.0/keyboard/#kbd-06) | SHOULD | Palette rows don't show a description of what each command does yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [KBD-10](https://pauta-project.dev/6.2.0/keyboard/#kbd-10) | SHOULD | There are no IntelliJ, VS Code or Sublime keymaps yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [KBD-12](https://pauta-project.dev/6.2.0/keyboard/#kbd-12) | SHOULD | The Keyboard settings page only lists shortcuts; you can't rebind one or see conflicts yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [KBD-13](https://pauta-project.dev/6.2.0/keyboard/#kbd-13) | SHOULD | Shortcut hints are written into the text, so they say Ctrl even on macOS. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [KBD-14](https://pauta-project.dev/6.2.0/keyboard/#kbd-14) | SHOULD | There are no multi-key shortcuts yet, so there is no hint listing the possible next keys. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [KBD-18](https://pauta-project.dev/6.2.0/keyboard/#kbd-18) | SHOULD | On/off settings use check boxes, not switches that screen readers announce as toggles. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [KBD-22](https://pauta-project.dev/6.2.0/keyboard/#kbd-22) | SHOULD | Focus rings aren't drawn at a consistent width and position yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [MENU-03](https://pauta-project.dev/6.2.0/menus/#menu-03) | SHOULD | Menu shortcuts aren't rewritten on a keymap change, since there are no keymaps to switch yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [MENU-18](https://pauta-project.dev/6.2.0/menus/#menu-18) | SHOULD | Menu rows and popups don't use the family's spacing, rounded corners and shadow yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [MLOG-02](https://pauta-project.dev/6.2.0/templates/message-log/#mlog-02) | SHOULD | There is no command or status-bar click that opens a message log yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [MLOG-03](https://pauta-project.dev/6.2.0/templates/message-log/#mlog-03) | SHOULD | There is no message log yet to close with Escape or a click outside. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [MLOG-04](https://pauta-project.dev/6.2.0/templates/message-log/#mlog-04) | SHOULD | There is no message log yet, so past messages can't be copied. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [MLOG-05](https://pauta-project.dev/6.2.0/templates/message-log/#mlog-05) | SHOULD | Messages aren't marked as errors or warnings yet, since there is no message log. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [MLOG-06](https://pauta-project.dev/6.2.0/templates/message-log/#mlog-06) | SHOULD | There is no unread-error count yet to reset. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [MLOG-07](https://pauta-project.dev/6.2.0/templates/message-log/#mlog-07) | SHOULD | There is no unread-error count yet, so an old error can drop out of sight unnoticed. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [MLOG-08](https://pauta-project.dev/6.2.0/templates/message-log/#mlog-08) | SHOULD | There is no message log card above the status bar yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [OS-03](https://pauta-project.dev/6.2.0/same-on-every-os/#os-03) | SHOULD | Nothing yet checks that commands and settings are the same on Windows, macOS and Linux. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [PAL-06](https://pauta-project.dev/6.2.0/templates/command-palette/#pal-06) | SHOULD | In the palette, line moves use fixed Ctrl+N/J/P/K keys rather than your keymap's chords. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [PAL-08](https://pauta-project.dev/6.2.0/templates/command-palette/#pal-08) | SHOULD | There is no help key in the palette to open a command's documentation. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [PAL-09](https://pauta-project.dev/6.2.0/templates/command-palette/#pal-09) | SHOULD | There are no keymaps to switch yet, so the palette's shortcut chips never change. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [PAL-10](https://pauta-project.dev/6.2.0/templates/command-palette/#pal-10) | SHOULD | The palette is a little wider and taller than standard, and its prompt is fixed English text. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [PAUTA-14](https://pauta-project.dev/6.2.0/conformance/#pauta-14) | SHOULD | There is no website yet, so no conformance page is generated for it. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [PERF-09](https://pauta-project.dev/6.2.0/performance/#perf-09) | SHOULD | Typing in a query param rebuilds the whole URL on each keystroke, which does more work than needed. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [PERF-16](https://pauta-project.dev/6.2.0/performance/#perf-16) | SHOULD | Settings are read only after the window toolkit starts, so start-up waits for them. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [PERF-17](https://pauta-project.dev/6.2.0/performance/#perf-17) | SHOULD | Stylesheets aren't precompiled yet, so start-up spends time parsing them. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [PERF-19](https://pauta-project.dev/6.2.0/performance/#perf-19) | SHOULD | Start-up time isn't measured yet, so slowdowns can go unnoticed. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [PERF-20](https://pauta-project.dev/6.2.0/performance/#perf-20) | SHOULD | There is no way yet to sample what the interface is doing when the app stalls. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [PLAT-02](https://pauta-project.dev/6.2.0/platform/#plat-02) | SHOULD | There is no installer with a bundled Java runtime yet; the app is built from source. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [PWIN-07](https://pauta-project.dev/6.2.0/templates/pauta-window/#pwin-07) | SHOULD | The conformance docs link opens a page in the repository, not the versioned user docs. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [QOPEN-02](https://pauta-project.dev/6.2.0/templates/quick-open/#qopen-02) | SHOULD | Pickers like Go to Request show no title above the field naming what you're choosing. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [QOPEN-03](https://pauta-project.dev/6.2.0/templates/quick-open/#qopen-03) | SHOULD | A picker's list is re-read on every keystroke, so it can shift while you type. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [QOPEN-04](https://pauta-project.dev/6.2.0/templates/quick-open/#qopen-04) | SHOULD | Pickers always select the first row, even when there is a current choice like the active environment. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [QOPEN-06](https://pauta-project.dev/6.2.0/templates/quick-open/#qopen-06) | SHOULD | In pickers, Ctrl+Home and Ctrl+End don't jump to the ends, and line moves use fixed keys. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [QOPEN-10](https://pauta-project.dev/6.2.0/templates/quick-open/#qopen-10) | SHOULD | Go to Request opens a blank list when there are no requests, with no message saying so. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [QUAL-03](https://pauta-project.dev/6.2.0/quality/#qual-03) | SHOULD | There is no branch or per-area coverage floor yet, so coverage can quietly slip. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [QUAL-05](https://pauta-project.dev/6.2.0/quality/#qual-05) | SHOULD | The rules for when a command is enabled live inside the window code and aren't tested yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [QUAL-08](https://pauta-project.dev/6.2.0/quality/#qual-08) | SHOULD | No test opens a window yet, so nothing guarantees tests stay out of your real config folder. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [QUAL-11](https://pauta-project.dev/6.2.0/quality/#qual-11) | SHOULD | No test yet runs every command in a real window, so a broken command can ship unnoticed. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [QUAL-13](https://pauta-project.dev/6.2.0/quality/#qual-13) | SHOULD | No test yet checks that every setting survives a restart. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [QUAL-15](https://pauta-project.dev/6.2.0/quality/#qual-15) | SHOULD | There are no release signing steps yet, so nothing tests that they stay in place. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [REL-02](https://pauta-project.dev/6.2.0/release/#rel-02) | SHOULD | There are no release downloads yet, so none follow a standard naming. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [REL-04](https://pauta-project.dev/6.2.0/release/#rel-04) | SHOULD | There is no changelog yet, so releases would come without notes. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [REL-06](https://pauta-project.dev/6.2.0/release/#rel-06) | SHOULD | After a release, nothing yet moves the version on to the next development build. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [REL-07](https://pauta-project.dev/6.2.0/release/#rel-07) | SHOULD | Nothing checks that every download is present before a release is published. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [REL-08](https://pauta-project.dev/6.2.0/release/#rel-08) | SHOULD | There is no Linux desktop entry yet, so the app's windows aren't grouped under its launcher. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [REL-09](https://pauta-project.dev/6.2.0/release/#rel-09) | SHOULD | There is no Linux AppStream metadata yet, so software centers can't list the app. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [REL-10](https://pauta-project.dev/6.2.0/release/#rel-10) | SHOULD | There is no ahead-of-time start-up cache yet, so launches are slower than they could be. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [REL-12](https://pauta-project.dev/6.2.0/release/#rel-12) | SHOULD | The app can't be installed with Homebrew yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [REL-13](https://pauta-project.dev/6.2.0/release/#rel-13) | SHOULD | The app can't be installed with winget yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [REL-14](https://pauta-project.dev/6.2.0/release/#rel-14) | SHOULD | There is no Homebrew or winget publishing yet, so no token is set up for it. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [REL-17](https://pauta-project.dev/6.2.0/release/#rel-17) | SHOULD | There is no signed Windows installer yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [SET-08](https://pauta-project.dev/6.2.0/settings/#set-08) | SHOULD | Preferences and window/session state share one file, so they can't be reset separately. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [TABS-10](https://pauta-project.dev/6.2.0/tabs-and-panels/#tabs-10) | SHOULD | The window title names the folder and the app but not the open file, and doesn't mark unsaved changes. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [TABS-15](https://pauta-project.dev/6.2.0/tabs-and-panels/#tabs-15) | SHOULD | Whether the sidebar was open isn't remembered; it always reopens shown. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [TABS-19](https://pauta-project.dev/6.2.0/tabs-and-panels/#tabs-19) | SHOULD | Hiding the sidebar while it has focus doesn't return focus to where you were. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [TBAR-14](https://pauta-project.dev/6.2.0/toolbars-and-tooltips/#tbar-14) | SHOULD | Tooltips appear after JavaFX's default delay rather than one shorter, app-wide delay. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [WIN-04](https://pauta-project.dev/6.2.0/window-shell/#win-04) | SHOULD | Dialogs don't all share the app's own styling yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [WIN-08](https://pauta-project.dev/6.2.0/window-shell/#win-08) | SHOULD | The window's position and maximized state aren't restored on the next launch yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [WIN-09](https://pauta-project.dev/6.2.0/window-shell/#win-09) | SHOULD | The response text can't be zoomed from the keyboard yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
| [WIN-15](https://pauta-project.dev/6.2.0/window-shell/#win-15) | SHOULD | On macOS, Settings isn't in the application menu yet. | [#1](https://github.com/adriandeleon/arana/issues/1) |
