# 0001. Save as you type instead of crash snapshots

- **Status:** accepted
- **Date:** 2026-12-02
- **Pauta:** a deviation from DIAG-08 (Pauta 6.2.0)

## Context

Pauta's DIAG-08 asks an app with user documents to snapshot unsaved work off the FX thread while the user works,
and to offer the snapshots back in the first window after a crash. It is written for an editor where a document
stays unsaved until the user saves it: minutes or hours of work live only in memory.

Arana's documents are `.http` files, and Arana writes every edit into its file: the form commits an edit to the
document 250 ms after typing pauses (`RequestPane.COMMIT_DELAY`), and the window saves a changed document 400 ms
later (`MainWindow`'s autosave), on the background thread. An edit is on disk within about a second of the last
key. Two cases keep an edit in memory longer:

- the file also changed on disk (Editora, git) while it had edits here: Arana asks which version to keep before it
  writes (CONF-01), and the edit waits for the answer;
- a save failed (the disk is full, the folder went away): Arana keeps the edit, says so in the status bar and the
  Message Log, and tries again on the next change or `Ctrl+S`.

## Decision

No snapshots. Saving as you type is what keeps unsaved work short, so a crash loses at most the last second of
typing, or an edit Arana was already asking or warning about.

Rejected: snapshot files beside the config folder, written on a timer and offered back after a crash. They would
duplicate, in a second place, what is already in the `.http` file a second later, and add a recovery dialog for a
loss that is nearly always empty. They would also have to decide which of two diverged versions to offer, the
question Arana already asks while it is still running.

## Consequences

- A crash during a pending disk-change question, or after a failed save, loses that edit. Both are rare, and in
  both the user was told at the time.
- `pauta.json` lists DIAG-08 as a `deviation` linking this record; the Pauta window and the website say why.
- Revisit if Arana ever lets edits stay unsaved on purpose (a "don't autosave" setting, a scratch request that is
  not in a file).
