# 0004. Share Editora's history files by default

- **Status:** accepted
- **Date:** 2026-12-02

## Context

Arana keeps the last responses of each `.http` file and the environment chosen for it. Editora keeps the same
things for the same files, in `~/.editora/http-history/<hash>.json` (or `$EDITORA_CONFIG_DIR`), through the
engine's `com.editora.http.history`. A person who uses both on one folder would otherwise see two histories, and
choose an environment twice.

## Decision

By default Arana reads and writes Editora's history files, with the engine's own code: saves take a file lock and
merge with what is on disk, so neither app drops the other's entries, and a file written by a newer Editora is read
but never overwritten. Credential headers and `$env`/`$dotenv` values are masked before anything is saved, and
`# @no-log` requests are never saved. Settings → History turns the sharing off, which moves the history into
Arana's config folder.

Rejected: a history of Arana's own, always (two histories of one folder); importing Editora's once (they drift the
moment either app sends again).

## Consequences

- What is sent in either app shows in both, with the same environment.
- Arana writes in a folder that belongs to another app: the lock, the merge and the newer-file rule are what keep
  that safe, and they live in the engine, shared with Editora.
- `history.clear` clears Editora's copy too, and says so before it does.
