#!/usr/bin/env bash
# End-to-end smoke test of a running Officium Local API (docker compose up -d first).
#   scripts/smoke.sh [base-url]        default http://127.0.0.1:${OFFICIUM_API_PORT:-8190}
# Set OFFICIUM_LOCAL_TOKEN when the server was started with one.
set -euo pipefail

BASE="${1:-http://127.0.0.1:${OFFICIUM_API_PORT:-8190}}"
AUTH=()
if [[ -n "${OFFICIUM_LOCAL_TOKEN:-}" ]]; then AUTH=(-H "Authorization: Bearer ${OFFICIUM_LOCAL_TOKEN}"); fi

step() { printf '\n== %s\n' "$*"; }
fail() { printf 'SMOKE FAILED: %s\n' "$*" >&2; exit 1; }

# api METHOD PATH [JSON]  -> prints the body, fails on a non-2xx status
api() {
  local method="$1" path="$2" body="${3:-}" out status
  out="$(mktemp)"
  if [[ -n "$body" ]]; then
    status="$(curl -sS -o "$out" -w '%{http_code}' -X "$method" ${AUTH[@]+"${AUTH[@]}"} -H 'Content-Type: application/json' -d "$body" "$BASE$path")"
  else
    status="$(curl -sS -o "$out" -w '%{http_code}' -X "$method" ${AUTH[@]+"${AUTH[@]}"} "$BASE$path")"
  fi
  if [[ "$status" != 2* ]]; then cat "$out" >&2; rm -f "$out"; fail "$method $path -> HTTP $status"; fi
  cat "$out"; rm -f "$out"
}

mcp() { # mcp JSON-RPC-body
  curl -sS -f -X POST ${AUTH[@]+"${AUTH[@]}"} -H 'Content-Type: application/json' -H 'Accept: application/json' -d "$1" "$BASE/officium/mcp"
}

step "wait for the API"
for _ in $(seq 1 60); do
  if curl -sS -o /dev/null -f ${AUTH[@]+"${AUTH[@]}"} "$BASE/officium/v1/meta" 2>/dev/null; then break; fi
  sleep 2
done
curl -sS -o /dev/null -f ${AUTH[@]+"${AUTH[@]}"} "$BASE/officium/v1/meta" || fail "the API did not come up at $BASE"

if [[ -n "${OFFICIUM_LOCAL_TOKEN:-}" ]]; then
  step "auth: a request without the token is refused"
  code="$(curl -sS -o /dev/null -w '%{http_code}' "$BASE/officium/v1/projects")"
  [[ "$code" == 401 ]] || fail "expected 401 without the token, got $code"
  echo "401 as expected"
  step "device pairing: only setup and direct issue need the Local bearer"
  heartbeat="$BASE/officium/v1/heartbeat"
  for route in setup tokens; do
    code="$(curl -sS -o /dev/null -w '%{http_code}' -H 'Content-Type: application/json' -d '{"machine":"untrusted"}' "$heartbeat/$route")"
    [[ "$code" == 401 ]] || fail "anonymous $route returned $code"
  done
  code="$(curl -sS -o /dev/null -w '%{http_code}' -H 'Content-Type: application/json' -H 'Accept: text/plain' -d '{"machine":"awaiting-approval"}' "$heartbeat/tokens/pending")"
  [[ "$code" == 201 ]] || fail "pending device request returned $code"
fi

step "create a project"
printf -v prefix 'S%04X%04X' "$RANDOM" "$RANDOM"
project="$(api POST /officium/v1/projects "{\"name\":\"Smoke $prefix\",\"keyPrefix\":\"$prefix\"}")"
pid="$(jq -r .id <<<"$project")"
echo "project $pid"

step "create a card (todo)"
card="$(api POST "/officium/v1/projects/$pid/cards" \
  '{"title":"Smoke test card","description":"Created by scripts/smoke.sh","status":"todo","priority":"medium","executor":"ai","category":"documentation"}')"
cid="$(jq -r .id <<<"$card")"; ckey="$(jq -r .key <<<"$card")"; ver="$(jq -r .version <<<"$card")"
echo "card $ckey ($cid) version $ver"

move() { # move STATUS [extra-json-fields]
  local status="$1" extra="${2:-}" res
  res="$(api POST "/officium/v1/projects/$pid/cards/$cid/move" \
    "{\"expectedVersion\":$ver,\"status\":\"$status\",\"position\":0${extra:+,$extra}}")"
  ver="$(jq -r .version <<<"$res")"
  echo "-> $(jq -r .status <<<"$res") (version $ver)"
}

step "move todo -> doing -> review"
move doing
move review

step "send it back from review with a reason from the closed list"
move doing '"reviewReturn":{"reasons":["tests-missing-or-red"],"findings":"Smoke: the change has no test pinning it."}'
returned="$(api GET "/officium/v1/projects/$pid/cards/$cid")"
echo "status after send-back: $(jq -r .status <<<"$returned")"
[[ "$(jq -r .status <<<"$returned")" == doing ]] || fail "the card should be back in doing"

step "spend caps (JAVA-2157): the setting and the card override round-trip, and the card still reads back"
caps="$(api GET "/officium/v1/projects/$pid/spend-caps")"
[[ "$(jq -r .enabled <<<"$caps")" == false ]] || fail "spend caps should be off by default: $caps"
capsver="$(jq -r .version <<<"$caps")"
api PUT "/officium/v1/projects/$pid/spend-caps" "{\"expectedVersion\":$capsver,\"enabled\":true,\"unit\":\"usd\",\"defaults\":{\"documentation\":5}}" >/dev/null
[[ "$(jq -r .enabled <<<"$(api GET "/officium/v1/projects/$pid/spend-caps")")" == true ]] || fail "the spend-cap setting did not stick"
api PUT "/officium/v1/projects/$pid/cards/$ckey/spend-cap" "{\"amount\":7.5}" >/dev/null
echo "card cap: $(api GET "/officium/v1/projects/$pid/cards/$ckey/spend-cap" | jq -c .)"

step "spend caps on Local (JAVA-2157): agent-sessions is served, not gated, and a report reaches the usage service"
# The setup command hands the new machine a single-use code, never the Local token.
payload="$(api POST /officium/v1/heartbeat/setup | jq -ec '{code:(.command | match("ofhc_[a-zA-Z0-9_-]+").string),machine:"local-smoke"}')"
redeem() {
  printf '%s' "$payload" | curl -sS -H 'Accept: application/json' -H 'Content-Type: application/json' \
    --data-binary @- "$BASE/officium/v1/heartbeat/tokens/redeem" "$@"
}
device="$(redeem -f)"
device_id="$(jq -er .id <<<"$device")"
trap 'api DELETE "/officium/v1/heartbeat/tokens/$device_id" >/dev/null' EXIT
code="$(redeem -o /dev/null -w '%{http_code}')"
[[ "$code" == 4?? ]] || fail "reusing a setup code returned $code"
if [[ -n "${OFFICIUM_LOCAL_TOKEN:-}" ]]; then
  code="$(curl -sS -X DELETE -o /dev/null -w '%{http_code}' "$heartbeat/tokens/$device_id")"
  [[ "$code" == 401 ]] || fail "anonymous revocation returned $code"
fi
# Cross one UTC midnight away from the moves above, so one report always creates two entries.
report="$(jq -nc --arg pid "$pid" --arg card "$ckey" '{
  session:("smoke-" + $card), machine:"local-smoke", attended:false, seq:1,
  tracks:[{projectId:$pid, card:$card, provider:"codex", model:"fixture", tokensIn:12, cachedTokensIn:3, tokensOut:2,
           startedAt:"2026-01-01T23:59:58Z", endedAt:"2026-01-02T00:00:03Z"}]}')"
endpoint="$BASE/officium/v1/agent-sessions"
code="$(curl -sS -o /dev/null -w '%{http_code}' -H 'Content-Type: application/json' -d "$report" "$endpoint")"
[[ "$code" != 501 ]] || fail "agent-sessions is still gated off on Local"
[[ "$code" == 401 ]] || fail "an unsigned usage report returned $code"
submit_usage() {
  curl -fsS -H "Authorization: Bearer $(jq -er .token <<<"$device")" -H 'Content-Type: application/json' -d "$report" "$endpoint"
}
receipt="$(submit_usage)"
# A report can span several phases or UTC days. Check the stored totals before and after the retry.
check_usage() {
  api GET "/officium/v1/projects/$pid/cards/$cid" | jq -e '
    [.timeEntries[] | select(.source == "agentSession")] |
    length == 2 and (map(.tokensIn) | add) == 12 and
    (map(.cachedTokensIn) | add) == 3 and (map(.tokensOut) | add) == 2
  ' >/dev/null || fail "the card does not hold the reported token totals"
}
jq -e --arg card "$ckey" '.cards == [$card] and .entries == 2 and .stale == false' <<<"$receipt" >/dev/null || fail "missing usage receipt: $receipt"
check_usage
submit_usage | jq -e '.stale == true and .entries == 0' >/dev/null || fail "a repeated report changed the ledger"
check_usage
api DELETE "/officium/v1/heartbeat/tokens/$device_id" >/dev/null
trap - EXIT
echo "one report, two UTC days, token totals unchanged after retry"

step "trace export (JAVA-2160): the settings route is served on Local, headers are sealed and never returned"
api PUT "/officium/v1/projects/$pid/telemetry" '{"endpoint":"http://127.0.0.1:9/v1/traces","headers":{"x-test":"smoke-secret"}}' >/dev/null
tel="$(api GET "/officium/v1/projects/$pid/telemetry")"
[[ "$(jq -c .headerNames <<<"$tel")" == '["x-test"]' ]] || fail "the header name did not come back: $tel"
grep -q smoke-secret <<<"$tel" && fail "a header value came back: $tel"
tt="$(api POST "/officium/v1/projects/$pid/telemetry/test" '{}')"
jq -e '.status == 0 and (.error | length > 0)' <<<"$tt" >/dev/null || fail "the test trace to a closed port should not be ok: $tt"
echo "test trace refused as expected: $(jq -c . <<<"$tt" | cut -c1-200)"
api DELETE "/officium/v1/projects/$pid/telemetry" >/dev/null
echo "trace export settings round-trip"

step "feature gate: a Cloud-only route answers 501 feature_unavailable_in_local"
gate="$(mktemp)"
code="$(curl -sS -o "$gate" -w '%{http_code}' ${AUTH[@]+"${AUTH[@]}"} "$BASE/officium/v1/usage")"
[[ "$code" == 501 ]] || fail "expected 501 on /officium/v1/usage, got $code"
jq -c . "$gate"; rm -f "$gate"

step "MCP initialize"
mcp '{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-06-18","capabilities":{},"clientInfo":{"name":"smoke","version":"1"}}}' | jq -c '{server: .result.serverInfo, protocol: .result.protocolVersion}'

step "MCP tools/list"
mcp '{"jsonrpc":"2.0","id":2,"method":"tools/list"}' | jq -c '[.result.tools[].name]'

step "MCP tools/call query -> cards.next"
# Move the card back to todo so cards.next has something to offer.
move review
move doing '"reviewReturn":{"reasons":["other"],"findings":"Smoke: back to the queue."}'
move todo
next="$(mcp "{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"tools/call\",\"params\":{\"name\":\"query\",\"arguments\":{\"operation\":\"cards.next\",\"params\":{\"projectId\":\"$pid\"}}}}")"
echo "$next" | jq -c . | cut -c1-700
grep -q "$ckey" <<<"$next" || fail "cards.next did not return $ckey"
echo "cards.next returned $ckey"

step "MCP: a Cloud-only operation answers feature_unavailable_in_local"
cloud="$(mcp '{"jsonrpc":"2.0","id":4,"method":"tools/call","params":{"name":"query","arguments":{"operation":"github.repositories","params":{}}}}')"
grep -q feature_unavailable_in_local <<<"$cloud" || fail "expected feature_unavailable_in_local, got: $cloud"
echo "refused as expected"
issues="$(mcp '{"jsonrpc":"2.0","id":5,"method":"tools/call","params":{"name":"query","arguments":{"operation":"github.setIssueIntake","params":{}}}}')"
grep -q feature_unavailable_in_local <<<"$issues" || fail "github.setIssueIntake: expected feature_unavailable_in_local, got: $issues"
echo "the issues lane is refused as expected"

printf '\nSMOKE PASSED\n'
