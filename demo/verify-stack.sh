#!/usr/bin/env bash
set -euo pipefail

# Run against a freshly started, dedicated demo stack only. Data is preserved.
cd "$(dirname "$0")/.."
compose=(docker compose -f demo/compose.yaml)
query() {
  "${compose[@]}" exec -T postgres psql -X -U postgres -d tayyar_portfolio -At -v ON_ERROR_STOP=1 -c "$1"
}

for service in migrate seed; do
  container=$("${compose[@]}" ps --all --quiet "$service")
  test -n "$container"
  test "$(docker inspect -f '{{.State.Status}}/{{.State.ExitCode}}' "$container")" = exited/0
done

for service in postgres backend frontend; do
  container=$("${compose[@]}" ps --quiet "$service")
  test "$(docker inspect -f '{{.State.Health.Status}}' "$container")" = healthy
  if [[ "$service" == frontend ]]; then
    test "$(docker port "$container")" = '8080/tcp -> 127.0.0.1:18081'
  else
    test -z "$(docker port "$container")"
  fi
done

for service in backend frontend; do
  container=$("${compose[@]}" ps --quiet "$service")
  test "$(docker inspect -f '{{.HostConfig.ReadonlyRootfs}}' "$container")" = true
  test "$("${compose[@]}" exec -T "$service" id -u)" -ne 0
done

test "$(query "SELECT count(*) FROM flyway_schema_history WHERE success AND version IS NOT NULL")" = 25
test "$(query "SELECT count(*) FROM flyway_schema_history WHERE NOT success")" = 0
test "$(query "SELECT count(*) FROM users")" = 4
test "$(query "SELECT count(*) FROM users WHERE email IN ('customer@portfolio.example.test','owner@portfolio.example.test','driver@portfolio.example.test','admin@portfolio.example.test') AND phone IS NULL")" = 4
test "$(query "SELECT count(*) FROM branches")" = 2
test "$(query "SELECT count(*) FROM branches WHERE phone IS NULL AND address_line1 LIKE '%Fictional%'")" = 2
test "$(query "SELECT count(*) FROM menu_items")" = 4
test "$(query "SELECT count(*) FROM restaurants WHERE name = 'Nile Kitchen'")" = 1
test "$(query "SELECT count(*) FROM customer_addresses WHERE street = 'Fictional Demo Street'")" = 1
test "$(query "SELECT count(*) FROM orders")" = 0
echo 'PASS 25 migrations, four synthetic accounts, clean catalogue, loopback gateway and restricted runtime'

# A snapshot of fixture and business rows includes identifiers, state, amounts,
# timestamps and order histories. Exclude random pg_dump restrict tokens.
snapshot() {
  "${compose[@]}" exec -T postgres pg_dump -U postgres -d tayyar_portfolio \
    --data-only --no-owner --no-privileges \
    --exclude-table='spring_session*' --exclude-table='*rate_limit*' \
    | sed '/^\\restrict /d; /^\\unrestrict /d' | sha256sum | cut -d' ' -f1
}
repeat_seed() {
  before=$(snapshot)
  "${compose[@]}" run --rm --no-deps seed
  after=$(snapshot)
  test "$before" = "$after"
}
repeat_seed
echo 'PASS repeated seed before checkout left the initial database unchanged'

# The fictitious branches close for the last minute of their local day.
# Avoid creating an order across that boundary.
hour=$(TZ=Africa/Cairo date +%H)
minute=$(TZ=Africa/Cairo date +%M)
if [[ "$hour" == 23 ]] && (( 10#$minute >= 55 )); then
  sleep "$(( (60 - 10#$minute) * 60 ))"
fi

smoke=$(mktemp)
trap 'rm -f "$smoke"' EXIT
pwsh -NoProfile -File ./demo/verify.ps1 | tee "$smoke"
http_checks=$(grep -Ec '^PASS [0-9]{3} (GET|POST|PUT|PATCH|DELETE) ' "$smoke")
if [[ "$http_checks" != 41 ]]; then
  echo "Expected 41 HTTP assertions, observed $http_checks" >&2
  exit 1
fi
echo "PASS all $http_checks HTTP assertions"
order=$(sed -nE 's/^PORTFOLIO PASS: all four workspaces, order ([0-9a-f-]+), 145 EGP paid, collectible 0 EGP$/\1/p' "$smoke")
test -n "$order"
test "$(query "SELECT count(*) FROM orders WHERE id = '$order' AND status = 'DELIVERED'")" = 1
test "$(query "SELECT count(*) FROM cash_payment_collectibility WHERE order_id = '$order' AND payment_status = 'PAID' AND amount = 145 AND collectible_amount = 0")" = 1
repeat_seed
echo 'PASS repeated seed after delivery preserved the completed order and payment history'

if [[ -n "${GITHUB_OUTPUT:-}" ]]; then
  printf 'order_id=%s\n' "$order" >> "$GITHUB_OUTPUT"
fi
