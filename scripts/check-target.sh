#!/usr/bin/env bash
# Stops a deployment whose settings don't all belong to the same Supabase project,
# e.g. a staging deployment holding the production database password.
# Reads TARGET, PROJECT_REF, DB_URL, SUPABASE_URL, SUPABASE_PUBLISHABLE_KEY.
set -euo pipefail

fail() { echo "::error::$TARGET: $1"; exit 1; }
for name in TARGET PROJECT_REF DB_URL SUPABASE_URL SUPABASE_PUBLISHABLE_KEY; do
  [ -n "${!name:-}" ] || { echo "::error::${TARGET:-target}: $name is not set"; exit 1; }
done

[[ $PROJECT_REF =~ ^[a-z]{20}$ ]] || fail "PROJECT_REF must be the 20-letter project ref"
[ "$SUPABASE_URL" = "https://$PROJECT_REF.supabase.co" ] || fail "SUPABASE_URL is not https://<PROJECT_REF>.supabase.co"
[[ $DB_URL =~ ^postgres(ql)?://postgres\.$PROJECT_REF:[^@]+@[a-z0-9.-]+\.pooler\.supabase\.com:5432/postgres$ ]] ||
  fail "SUPABASE_DB_URL must be this project's Session pooler string (port 5432) with the password filled in"
# the key is compiled into the app, where anyone can read it
[[ $SUPABASE_PUBLISHABLE_KEY == sb_publishable_* ]] || fail "SUPABASE_PUBLISHABLE_KEY must start with sb_publishable_ (never the secret key)"
echo "$TARGET settings all point at project $PROJECT_REF"
