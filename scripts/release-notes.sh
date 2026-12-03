#!/usr/bin/env bash
# Writes the release notes JReleaser publishes (jreleaser.yml, changelog.external): the install
# instructions in .github/release-notes-header.md, then this version's section of CHANGELOG.md.
#
# A section starts at a "## " heading naming the version (`## [1.2.3] - 2026-11-06`, `## 1.2.3`,
# `## v1.2.3`) and ends at the next "## " heading. Fails when there is none, so a release cannot go
# out with an empty changelog; --allow-missing (dry runs) falls back to the Unreleased section.
#
# JReleaser cuts a release body over 10,000 characters mid-list. When the notes would be longer, they
# take the section's summary instead (its text before the first "### " heading) and link the whole
# section in CHANGELOG.md at the tag; a long section with no summary fails (a dry run warns), so a
# release is never cut.
#
# Usage: release-notes.sh <version> <out-file> [--allow-missing]
set -euo pipefail

version="${1:?version required}"
out="${2:?output file required}"
allow_missing="${3:-}"
root="$(cd "$(dirname "$0")/.." && pwd)"
changelog="$root/CHANGELOG.md"
[ -f "$changelog" ] || { echo "::error::no CHANGELOG.md"; exit 1; }

section() {
    awk -v v="$1" '
        /^## / {
            if (inside) exit
            h = $0; sub(/^## +\[?v?/, "", h)
            if (index(h, v) == 1 && substr(h, length(v) + 1) ~ /^($|[] ])/) { inside = 1; next }
        }
        inside { print }
    ' "$changelog"
}

body="$(section "$version")"
if [ -z "${body//[[:space:]]/}" ]; then
    if [ "$allow_missing" != "--allow-missing" ]; then
        echo "::error::CHANGELOG.md has no section for $version; add \"## [$version] - $(date +%F)\" and re-tag"
        exit 1
    fi
    echo "::warning::CHANGELOG.md has no section for $version; using Unreleased"
    body="$(section Unreleased)"
fi

notes() {
    cat "$root/.github/release-notes-header.md"
    echo "## Changes"
    echo
    printf '%s\n' "$1"
}

limit=10000
if [ "$(notes "$body" | wc -m)" -gt "$limit" ]; then
    summary="$(printf '%s\n' "$body" | awk '/^### /{exit} {print}')"
    if [ -z "${summary//[[:space:]]/}" ]; then
        if [ "$allow_missing" != "--allow-missing" ]; then
            echo "::error::the notes for $version are over $limit characters; start its CHANGELOG.md section with a short summary before its first ### heading"
            exit 1
        fi
        echo "::warning::the notes are over $limit characters and the section has no summary; the release page would cut them"
    else
        repo="${GITHUB_REPOSITORY:-adriandeleon/arana}"
        body="$(printf '%s\n\nEvery change is listed in [CHANGELOG.md](https://github.com/%s/blob/v%s/CHANGELOG.md).' \
            "$summary" "$repo" "$version")"
        echo "the $version section is too long for the release page; using its summary"
    fi
fi

mkdir -p "$(dirname "$out")"
notes "$body" > "$out"
echo "release notes for $version written to $out"
