# Crash recovery

This example kills QueueBox in the middle of a delivery run and shows what happens to the
messages. You need Docker and nothing else.

```bash
./smoke-test.sh docker-compose.image.yml
```

Without an argument, the script builds the image from this checkout instead.

## What the script does

1. It writes 600 orders. Each order and its outbox row share one transaction. Every tenth
   transaction rolls back, so 540 orders commit.
2. When the receiver has 150 deliveries, the script kills QueueBox with `SIGKILL`. No shutdown
   hook runs, and up to 8 deliveries are in flight.
3. While QueueBox is down, the script writes 400 more orders. 360 of them commit.
4. The script starts QueueBox again and waits until no outbox row is `pending` or `processing`.
5. The script compares the committed orders in PostgreSQL with the orders the receiver got.

## What it proves

| Check | Expected |
|-------|----------|
| A committed order never reaches the receiver | 0 |
| A rolled-back order reaches the receiver | 0 |
| Outbox rows | One per committed order |
| Dead rows | 0 |
| Duplicate deliveries | Usually a few. The script prints the count and does not fail on it. |

A committed order is never lost. The order row and the outbox row commit together, and a claim
that the killed process leaves behind returns to `pending` when its lease ends.

A rolled-back order is never sent. Its outbox row never existed.

A duplicate is the price of at-least-once delivery. The receiver records a request when it
arrives and answers 50 ms later. A kill inside that window leaves a message that the receiver has,
but that QueueBox never marked `sent`. QueueBox delivers it again after the lease ends, with the
same `X-Message-Id`. A receiver that stores that identifier drops the second copy. See
[delivery semantics](https://queuebox-docs.pages.dev/concepts/delivery-semantics/).

## Settings

| Variable | Default | Effect |
|----------|---------|--------|
| `ORDERS` | `1000` | Orders in total. The first 60 percent commit before the kill. |
| `KILL_AFTER` | `150` | Deliveries before the kill. |
| `DELAY_MS` | `50` | The receiver delay. A longer delay leaves more deliveries in flight at the kill. |
| `KEEP` | `0` | `1` leaves the stack running, so you can query the `outbox` table. |

`queuebox.yml` sets `outbox.claimTimeoutMs` to 5 seconds, so the demo recovers within seconds.
The default is 300 seconds. Keep it above your slowest publish.

`E2ECrashRecoveryTest` and `ReclaimStaleTest` prove the same recovery inside the test suite.
This example proves it against the real process.
