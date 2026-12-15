#!/usr/bin/env bash
# The smoke test of the crash recovery example.
#
# 1. Write orders. Each order and its outbox row share one transaction, and every tenth one rolls
#    back.
# 2. Kill QueueBox with SIGKILL while it delivers. No shutdown hook runs.
# 3. Write more orders while QueueBox is down.
# 4. Start QueueBox again and wait until no row is pending or processing.
# 5. Assert that every committed order reached the receiver, that no rolled-back order did, and
#    that no row is dead. Print the duplicate deliveries, which at-least-once delivery allows.
#
# Usage: ./smoke-test.sh [compose file]
#   ./smoke-test.sh                            builds the image from this checkout
#   ./smoke-test.sh docker-compose.image.yml   runs the published image
# Environment: ORDERS (default 1000), KILL_AFTER (default 150), DELAY_MS (default 50), KEEP=1.
set -euo pipefail

cd "$(dirname "$0")"
FILE="${1:-docker-compose.yml}"
PROJECT="qb-example-crash"
ORDERS="${ORDERS:-1000}"
KILL_AFTER="${KILL_AFTER:-150}"
BEFORE=$((ORDERS * 6 / 10))
WORK="$(mktemp -d)"

dc() { docker compose -f "$FILE" -p "$PROJECT" "$@"; }
sql() { dc exec -T postgres psql -U queuebox -d queuebox -v ON_ERROR_STOP=1 -qtA "$@"; }
receiver() { dc exec -T receiver curl -fsS "http://localhost:8080/$1"; }

cleanup() {
  status=$?
  if [ "$status" != "0" ]; then
    dc logs queuebox 2>&1 | tail -40 || true
  fi
  if [ "${KEEP:-0}" = "1" ]; then
    echo "The stack still runs. Remove it with: docker compose -f $FILE -p $PROJECT down -v"
  else
    dc down -v >/dev/null 2>&1 || true
  fi
  rm -rf "$WORK"
}
trap cleanup EXIT

# Writes orders $1 to $2. Each order is one transaction: the business row and the outbox row
# commit together or roll back together. Every tenth transaction rolls back.
write_orders() {
  for i in $(seq "$1" "$2"); do
    if [ $((i % 10)) = "0" ]; then end="ROLLBACK"; else end="COMMIT"; fi
    cat <<SQL
BEGIN;
WITH o AS (INSERT INTO orders (id, n) VALUES (gen_random_uuid(), $i) RETURNING id)
INSERT INTO outbox (topic, key, payload)
SELECT 'order.created', o.id::text, jsonb_build_object('orderId', o.id, 'n', $i) FROM o;
$end;
SQL
  done | sql >/dev/null
}

states() {
  sql -c "SELECT coalesce(string_agg(state || '=' || n, ' ' ORDER BY state), 'empty')
          FROM (SELECT state, count(*) AS n FROM outbox GROUP BY state) s"
}

echo "==> start the stack"
if [ "$FILE" = "docker-compose.yml" ]; then build="--build"; else build=""; fi
dc up -d --wait --wait-timeout 300 $build

echo "==> create the business table"
sql -c "CREATE TABLE IF NOT EXISTS orders (id UUID PRIMARY KEY, n INT NOT NULL)"

echo "==> write orders 1 to $BEFORE"
write_orders 1 "$BEFORE"

echo "==> wait until the receiver has $KILL_AFTER deliveries"
for _ in $(seq 1 300); do
  read -r deliveries _ <<<"$(receiver stats)"
  [ "$deliveries" -ge "$KILL_AFTER" ] && break
  sleep 0.2
done
[ "$deliveries" -ge "$KILL_AFTER" ] || { echo "FAIL: only $deliveries deliveries arrived"; exit 1; }

echo "==> kill QueueBox with SIGKILL"
dc kill -s SIGKILL queuebox >/dev/null
echo "outbox at the kill: $(states)"

echo "==> write orders $((BEFORE + 1)) to $ORDERS while QueueBox is down"
write_orders "$((BEFORE + 1))" "$ORDERS"
echo "outbox while down: $(states)"

echo "==> start QueueBox again"
dc up -d --wait --wait-timeout 300 queuebox

echo "==> wait until no row is pending or processing"
for _ in $(seq 1 180); do
  open=$(sql -c "SELECT count(*) FROM outbox WHERE state IN ('pending', 'processing')")
  [ "$open" = "0" ] && break
  sleep 1
done
[ "$open" = "0" ] || { echo "FAIL: $open rows are still open: $(states)"; exit 1; }

committed=$(sql -c "SELECT count(*) FROM orders")
outbox_rows=$(sql -c "SELECT count(*) FROM outbox")
dead=$(sql -c "SELECT count(*) FROM outbox WHERE state = 'dead'")
read -r deliveries unique <<<"$(receiver stats)"
sql -c "SELECT id FROM orders" | sort >"$WORK/committed"
receiver orders | sort >"$WORK/received"
lost=$(comm -23 "$WORK/committed" "$WORK/received" | wc -l | tr -d ' ')
phantom=$(comm -13 "$WORK/committed" "$WORK/received" | wc -l | tr -d ' ')
duplicates=$((deliveries - unique))

echo
echo "==> result"
printf '%-34s %s\n' "orders attempted" "$ORDERS"
printf '%-34s %s\n' "orders committed" "$committed ($((ORDERS - committed)) rolled back)"
printf '%-34s %s\n' "outbox rows" "$outbox_rows ($(states))"
printf '%-34s %s\n' "messages received" "$unique unique, $deliveries deliveries"
printf '%-34s %s\n' "committed but never received" "$lost"
printf '%-34s %s\n' "received for a rolled-back order" "$phantom"
printf '%-34s %s\n' "duplicate deliveries" "$duplicates (same X-Message-Id, so the receiver can drop them)"
echo

fail=0
[ "$lost" = "0" ] || { echo "FAIL: $lost committed orders never reached the receiver"; fail=1; }
[ "$phantom" = "0" ] || { echo "FAIL: $phantom rolled-back orders reached the receiver"; fail=1; }
[ "$outbox_rows" = "$committed" ] || { echo "FAIL: $outbox_rows outbox rows for $committed orders"; fail=1; }
[ "$unique" = "$committed" ] || { echo "FAIL: $unique message ids for $committed orders"; fail=1; }
[ "$dead" = "0" ] || { echo "FAIL: $dead rows are dead"; fail=1; }
[ "$fail" = "0" ] || exit 1

echo "PASS: crash-recovery"
