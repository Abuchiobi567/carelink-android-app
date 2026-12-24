#!/usr/bin/env bash
# Creates the develop branch, the GitHub environments and the branch rules.
#   scripts/setup-github.sh           shows what it would do, changes nothing
#   scripts/setup-github.sh --apply   does it (safe to run again)
# Run it after docs/environments.md step 1, when main has the workflows.
# Sets no secrets and deploys nothing.
set -euo pipefail

apply=${1:-}
repo=$(gh repo view --json nameWithOwner -q .nameWithOwner)
me=$(gh api user -q .id)

api() { # method path [json]
  if [ "$apply" != --apply ]; then echo "would $1 $2 ${3:-}"; return; fi
  if [ -n "${3:-}" ]; then gh api -X "$1" "$2" --input - <<<"$3" >/dev/null; else gh api -X "$1" "$2" >/dev/null; fi
  echo "done: $1 $2"
}

gh api "repos/$repo/contents/.github/workflows/deploy.yml?ref=main" >/dev/null 2>&1 ||
  { echo "main has no deploy.yml yet: merge the pull requests first."; [ "$apply" != --apply ] || exit 1; }

if ! gh api "repos/$repo/branches/develop" >/dev/null 2>&1; then
  sha=$(gh api "repos/$repo/commits/main" -q .sha)
  api POST "repos/$repo/git/refs" "{\"ref\":\"refs/heads/develop\",\"sha\":\"$sha\"}"
fi

environment() { # name branch reviewers-json
  api PUT "repos/$repo/environments/$1" \
    "{\"reviewers\":$3,\"prevent_self_review\":false,\"deployment_branch_policy\":{\"protected_branches\":false,\"custom_branch_policies\":true}}"
  if ! gh api "repos/$repo/environments/$1/deployment-branch-policies" -q '.branch_policies[].name' 2>/dev/null | grep -qx "$2"; then
    api POST "repos/$repo/environments/$1/deployment-branch-policies" "{\"name\":\"$2\",\"type\":\"branch\"}"
  fi
}
environment staging           develop '[]'
environment production        main    "[{\"type\":\"User\",\"id\":$me}]"   # waits for your approval
environment production-backup main    '[]'

ruleset() { # branch merge-methods-json
  local name="Protect $1"
  if gh api "repos/$repo/rulesets" -q '.[].name' | grep -qx "$name"; then echo "ruleset '$name' already exists"; return; fi
  api POST "repos/$repo/rulesets" "$(jq -nc --arg name "$name" --arg ref "refs/heads/$1" --argjson methods "$2" '{
    name: $name, target: "branch", enforcement: "active",
    conditions: {ref_name: {include: [$ref], exclude: []}},
    rules: [
      {type: "deletion"}, {type: "non_fast_forward"},
      {type: "pull_request", parameters: {
        required_approving_review_count: 0, dismiss_stale_reviews_on_push: false,
        require_code_owner_review: false, require_last_push_approval: false,
        required_review_thread_resolution: true, allowed_merge_methods: $methods}},
      {type: "required_status_checks", parameters: {
        strict_required_status_checks_policy: false,
        required_status_checks: [{context: "build"}, {context: "database"}]}}
    ]}')"
}
ruleset develop '["merge","squash"]'
ruleset main    '["merge"]'   # squashing develop into main would make the two drift apart
