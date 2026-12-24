#!/usr/bin/env bash
# Backs up a CareLink database, proves the backup restores, and tries this
# commit's new migrations on the restored copy. The source is only read.
#   usage: DB_URL=postgresql://... scripts/backup-and-rehearse.sh <output-dir>
#
# The dump holds personal data and password hashes. With BACKUP_PUBLIC_KEY set
# (an age1... key) the output is <output-dir>/backup.tar.gz.age and the plain
# files are removed. This repository is public: never upload the plain files.
#
# Only data is dumped. The schema is supabase/migrations, in git: a dump of the
# public schema would miss the on_auth_user_created trigger on auth.users.
set -euo pipefail
umask 077

: "${DB_URL:?set DB_URL}"
out=${1:?usage: backup-and-rehearse.sh <output-dir>}
repo=$(cd "$(dirname "$0")/.." && pwd)
mkdir -p "$out"; out=$(cd "$out" && pwd)
work=$(mktemp -d)
copy_id=carelink-rehearsal
copy_db=postgresql://postgres:postgres@127.0.0.1:56422/postgres
copy_started=0
cleanup() {
  if [ "$copy_started" = 1 ]; then
    supabase stop --workdir "$work/copy" --no-backup >/dev/null 2>&1 || echo "warning: could not stop $copy_id" >&2
  fi
  rm -rf "$work"
}
trap cleanup EXIT

query() { supabase db query --remote="$DB_URL" --read-only --agent no --output-format json "$1"; }
dump() { supabase db dump --remote="$1" --data-only --use-copy --schema auth,public -f "$2"; }
# "table rows" for every table in a dump
row_counts() { awk '/^COPY /{t=$2; n=0; on=1; next} on&&/^\\\.$/{print t, n; on=0; next} on{n++}' "$1" | sort; }

echo "== Which migrations does the database have?"
# anything but a clear yes or no stops here: an unreadable answer must never
# be taken for "nothing to back up"
has_history=$(query "select to_regclass('supabase_migrations.schema_migrations') is not null as yes" | jq -r '.[0].yes')
case $has_history in
  true) ;;
  false) echo "None: this is a brand-new database, so there is nothing to back up."; exit 0 ;;
  *) echo "::error::could not read the migration history"; exit 1 ;;
esac
query "select version from supabase_migrations.schema_migrations order by version" | jq -r '.[].version' > "$work/applied"
cat "$work/applied"

echo "== Back up"
dump "$DB_URL" "$work/data.sql"
row_counts "$work/data.sql" > "$work/row-counts.txt"
grep -q '"auth"."users"' "$work/row-counts.txt" || { echo "::error::the dump has no users table"; exit 1; }

# encrypt and save before the checks below, so a failed rehearsal still leaves a backup
mkdir "$work/backup"
cp "$work/data.sql" "$work/backup/"
cp "$work/row-counts.txt" "$work/backup/"
cp "$work/applied" "$work/backup/migrations.txt"
{ echo "taken: $(date -u +%FT%TZ)"; echo "commit: $(git -C "$repo" rev-parse HEAD)"; } > "$work/backup/info.txt"
if [ -n "${BACKUP_PUBLIC_KEY:-}" ]; then
  tar -C "$work" -czf - backup | age -r "$BACKUP_PUBLIC_KEY" -o "$out/backup.tar.gz.age"
  echo "saved $out/backup.tar.gz.age (encrypted)"
else
  tar -C "$work" -czf "$out/backup.tar.gz" backup
  echo "saved $out/backup.tar.gz (NOT encrypted: keep it off the internet)"
fi

echo "== Restore into a throwaway database"
mkdir -p "$work/copy/supabase/migrations"
sed -e "s/\"project_id\": \"[^\"]*\"/\"project_id\": \"$copy_id\"/" -e 's/: 553\([0-9][0-9]\)/: 564\1/' \
  "$repo/supabase/config.jsonc" > "$work/copy/supabase/config.jsonc"
: > "$work/copy/supabase/seed.sql"
while IFS= read -r version; do
  cp "$repo/supabase/migrations/${version}"_*.sql "$work/copy/supabase/migrations/" ||
    { echo "::error::the database has migration $version, which this commit does not"; exit 1; }
done < "$work/applied"
copy_started=1
supabase db start --workdir "$work/copy"
# replica mode: load rows as they are, without firing the sign-up and audit triggers
{ echo "set session_replication_role = replica;"; cat "$work/data.sql"; } |
  docker exec -i "supabase_db_$copy_id" psql -U postgres -q --single-transaction -v ON_ERROR_STOP=1 >/dev/null
PGSSLMODE=prefer dump "$copy_db" "$work/restored.sql"   # the local copy has no TLS
row_counts "$work/restored.sql" | diff "$work/row-counts.txt" - || { echo "::error::the restored row counts differ"; exit 1; }
echo "restored: $(awk '{n+=$2} END{print n}' "$work/row-counts.txt") rows, all tables match"

echo "== Try this commit's migrations on the copy"
cp "$repo"/supabase/migrations/*.sql "$work/copy/supabase/migrations/"
PGSSLMODE=prefer supabase db push --workdir "$work/copy" --remote="$copy_db" --yes
echo "Backup verified and migrations rehearsed."
