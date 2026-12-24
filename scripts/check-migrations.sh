#!/usr/bin/env bash
# Pull-request check for database migrations.
#   usage: scripts/check-migrations.sh <base-ref>      e.g. origin/develop
#
# 1. A migration already on the base branch may have run on a real database, so
#    it must never be edited, renamed or deleted: write a new one instead.
# 2. New migrations must sort after the existing ones, or deployment refuses them.
# 3. SQL that can destroy data needs an explicit "-- destructive-ok: <why>" line,
#    so it's a decision somebody made rather than an accident nobody saw.
set -euo pipefail

base=${1:?usage: check-migrations.sh <base-ref>}
dir=supabase/migrations
failed=0
fail() { echo "::error::$1"; failed=1; }

git rev-parse --verify --quiet "$base^{commit}" >/dev/null || { echo "unknown ref $base" >&2; exit 2; }
from=$(git merge-base "$base" HEAD)

while IFS= read -r file; do
  [ -n "$file" ] && fail "$file is already on $base and must not change. Add a new migration instead."
done < <(git diff --no-renames --name-only --diff-filter=MDT "$from" HEAD -- "$dir")

latest=$(git ls-tree --name-only "$base" "$dir/" | sort | tail -1)
while IFS= read -r file; do
  [ -n "$file" ] || continue
  echo "new migration: $file"
  if [[ ! $(basename "$file") =~ ^[0-9]{14}_[a-z0-9_]+\.sql$ ]]; then
    fail "$file: name it with 'supabase migration new <name>'."
  fi
  if [[ -n "$latest" && ! "$file" > "$latest" ]]; then
    fail "$file sorts before $latest. Give it a newer timestamp."
  fi
  # comments removed, whitespace flattened, so a statement split over lines still matches
  sql=$(git show "HEAD:$file" | sed 's/--.*//' | tr '\n\t' '  ' | tr -s ' ')
  risky=$(grep -oiE 'drop (table|column|schema|type)|truncate( table)? [a-z"]|delete from|alter column [^ ]+ (set data )?type' <<<"$sql" | sort -fu || true)
  if [ -n "$risky" ] && ! git show "HEAD:$file" | grep -qE '^-- destructive-ok: .{10,}'; then
    fail "$file can destroy data ($(paste -sd, - <<<"$risky")). If that is intended, add a line '-- destructive-ok: <why this is safe>'."
  fi
done < <(git diff --no-renames --name-only --diff-filter=A "$from" HEAD -- "$dir")

[ "$failed" = 0 ] && echo "migrations OK"
exit "$failed"
