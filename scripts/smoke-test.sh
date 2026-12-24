#!/usr/bin/env bash
# After a deployment: is the API up, is the new schema there, is data still private?
# Uses only the publishable key, i.e. what any stranger with the app has.
set -euo pipefail
: "${SUPABASE_URL:?}" "${SUPABASE_PUBLISHABLE_KEY:?}"
body=$(mktemp); trap 'rm -f "$body"' EXIT

call() { curl -sS --max-time 20 -o "$body" -w '%{http_code}' -H "apikey: $SUPABASE_PUBLISHABLE_KEY" "$@" || true; }
check() { # name, expected status pattern, actual
  if [[ $3 =~ ^($2)$ ]]; then echo "ok    $1 ($3)"; else echo "::error::$1: expected $2, got $3: $(head -c 300 "$body")"; exit 1; fi
}

for _ in 1 2 3 4 5 6; do status=$(call "$SUPABASE_URL/auth/v1/health"); [ "$status" = 200 ] && break; sleep 5; done
check "sign-in service is up" 200 "$status"
for table in profiles welfare_requests request_internal visits reviews audit_log update_reads; do
  # 401 = refused; 404 would mean the table is missing, 200 that strangers may read it
  check "strangers can't read $table" 401 "$(call "$SUPABASE_URL/rest/v1/$table?select=*&limit=1")"
done
rpc() { call -X POST -H 'Content-Type: application/json' -d "$2" "$SUPABASE_URL/rest/v1/rpc/$1"; }
check "strangers can't call transition_request" 401 "$(rpc transition_request '{"p_request_id":0,"p_action":"SUBMIT"}')"
check "strangers can't call request_activity" 401 "$(rpc request_activity '{"p_request_id":0}')"
check "strangers can't call my_updates" 401 "$(rpc my_updates '{}')"
check "strangers can't call mark_updates_seen" 401 "$(rpc mark_updates_seen '{"p_last_id":0}')"
check "strangers can't call worker_workload" 401 "$(rpc worker_workload '{}')"
