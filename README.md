# QueueBox

[![ci](https://github.com/alternayte/queuebox/actions/workflows/ci.yml/badge.svg)](https://github.com/alternayte/queuebox/actions/workflows/ci.yml)
[![security](https://github.com/alternayte/queuebox/actions/workflows/security.yml/badge.svg)](https://github.com/alternayte/queuebox/actions/workflows/security.yml)
[![release](https://img.shields.io/github/v/tag/alternayte/queuebox?label=release&sort=semver)](https://github.com/alternayte/queuebox/releases)
[![license](https://img.shields.io/github/license/alternayte/queuebox)](LICENSE)
[![coverage](https://raw.githubusercontent.com/alternayte/queuebox/badges/jacoco.svg)](TESTING.md)

QueueBox implements the transactional outbox and the idempotent inbox for you. Your application
writes a row and reads a row. It inserts the outbox row in the transaction of its business write:
if the transaction commits, QueueBox delivers the message at least once, and if it rolls back, the
message never existed. QueueBox handles the delivery, the retries, the deduplication, and the
cleanup. It never interprets your payload.

## Why QueueBox?

A distributed system loses webhooks, receives the same event twice, and fails a delivery with no
record of it. Every team writes the same outbox table, the same retry loop and the same
deduplication check again. QueueBox is that code, written once.

- **It deduplicates an incoming message** on an idempotency key. The same webhook twice stores one
  row.
- **It delivers with retries** and moves an exhausted message to a dead-letter state.
- **It transforms a payload** with a JSONata expression, at ingestion or at delivery.
- **It routes a message** to a destination on a topic pattern.
- **It deletes old rows** on a retention policy you configure.

## Why not a library or Debezium?

An outbox library lives in each service and each language, each with its own retries and replay.
QueueBox is one process: any service that can run an `INSERT` gets the same retries, dead letters,
metrics and replay, for the cost of one more process. Debezium streams changes to a broker, and the
retries per destination, the dead letters, the replay and the inbox deduplication stay your code.
[Capture mode](https://queuebox-docs.pages.dev/concepts/capture/) reads the database log inside
QueueBox, with no Kafka Connect. Skip QueueBox if you need exactly-once delivery, if your database
is not PostgreSQL or SQL Server, or if your one service's framework already ships an outbox.

## Quick start

You need Docker. These commands run the published image against a PostgreSQL container. There is
no checkout and no build.

```bash
docker network create qbnet

docker run -d --name qb-pg --network qbnet \
  -e POSTGRES_DB=queuebox -e POSTGRES_USER=queuebox -e POSTGRES_PASSWORD=queuebox \
  postgres:16-alpine

curl -O https://raw.githubusercontent.com/alternayte/queuebox/main/examples/queuebox.yml

docker run -d --name queuebox --network qbnet -p 8080:8080 \
  -e QUEUEBOX_DATABASE_URL=jdbc:postgresql://qb-pg:5432/queuebox \
  -e QUEUEBOX_DATABASE_USERNAME=queuebox \
  -e QUEUEBOX_DATABASE_PASSWORD=queuebox \
  -v "$PWD/queuebox.yml:/etc/queuebox/queuebox.yml:ro" \
  ghcr.io/alternayte/queuebox:0.9.3

curl http://localhost:8080/health
```

The third command downloads [examples/queuebox.yml](examples/queuebox.yml) as `queuebox.yml`, and
the fourth mounts it at `/etc/queuebox/queuebox.yml`. QueueBox needs that file: a destination, a
route and a source are nested structures, so an environment variable cannot carry them. Edit
`queuebox.yml` and run `docker restart queuebox` to change it. You do not rebuild.

A ready instance answers `200` with a body that starts with `{"status":"healthy"`. The first start
applies the migrations, so send the request again if `curl` cannot connect yet. Then send a
message to the example inbox source.

```bash
curl -X POST http://localhost:8080/inbox/stripe \
  -H 'Content-Type: application/json' \
  -d '{"id":"evt_1","type":"payment.succeeded"}'
```

The first request answers `202 Accepted`. The same request again answers `200 OK` with
`{"status":"duplicate"}`.

These two containers run no destination, so QueueBox retries the delivery of the accepted message
and then marks it dead. To watch a delivery arrive, start the stack that
[docker-compose.image.yml](docker-compose.image.yml) describes. It runs the same image with
PostgreSQL and an HTTP receiver.

The commands pin the current release. Pin a version in your own setup too, rather than `latest`;
[the deploy page](https://queuebox-docs.pages.dev/operations/deploy/) holds the tag list and the
production setup.

Remove everything with `docker rm -f queuebox qb-pg && docker network rm qbnet`.

[Deliver your first message](https://queuebox-docs.pages.dev/tutorials/first-outbox-message/) holds the full walkthrough, and
[Write outbox rows](https://queuebox-docs.pages.dev/how-to/write-outbox-rows/) holds the contract your application writes against.

## Kill it and count

[examples/crash-recovery](examples/crash-recovery) commits 900 orders, rolls back 100, and kills
QueueBox with `SIGKILL` during delivery. The receiver then holds every committed order, no
rolled-back order, and a few duplicates with the same `X-Message-Id`. CI runs it every night.
Run it yourself with `./smoke-test.sh docker-compose.image.yml` in that directory.

## Client libraries

Your application talks to QueueBox over HTTP, so no library is required. A pull inbox source is the exception: a worker claims a row, runs your handler
inside a transaction, and then completes, retries or dead-letters it. Install `go get github.com/alternayte/queuebox/clients/go`, `npm install @alternayte/queuebox-inbox`
or `dotnet add package QueueBox.Inbox`, with `QueueBox.Inbox.DependencyInjection` and `QueueBox.Inbox.EntityFrameworkCore` beside the C# client.
[Pull clients](https://queuebox-docs.pages.dev/reference/pull-clients/) holds every setting, and [Consume the inbox](https://queuebox-docs.pages.dev/how-to/consume-the-inbox/) shows a worker from start to end.

## Guarantees

An infrastructure component must state what it promises. QueueBox promises this, and a test proves
each sentence.

**Delivery is at-least-once.** A destination can receive the same message more than once, so a
destination must be idempotent. QueueBox sends the message identifier in the `X-Message-Id` header
so that a receiver can deduplicate.
Proved by `HttpPublisherTest` and `E2EOutboxFlowTest`.

**Ordering holds for one key, at any concurrency.** The outbox delivers the rows that share a
non-empty `key` in insert order, one row of a key at a time. A row that waits for a retry holds back
the later rows of its key, and a dead row releases its key. Rows with an empty `key` and rows of
different keys have no order. See [ordering](https://queuebox-docs.pages.dev/concepts/ordering/#order-and-the-key).
Proved by `OrderingGuaranteeTest.the outbox delivers the rows of one key in insert order at any
concurrency`, `OutboxKeyOrderTest.concurrent claimers deliver each key in insert order` and
`SqlServerOutboxKeyOrderTest.concurrent claimers deliver each key in insert order`.

**A crash can produce a duplicate delivery.** A claimed message that no worker completes returns to
`pending` after the claim timeout. A replacement worker then delivers that message. If the process
died after the destination accepted the message, the second delivery is a duplicate.
Proved by `ReclaimStaleTest.reclaimStale returns a stale outbox claim to pending and keeps the
attempt count` for the reclaim, and by `E2ECrashRecoveryTest.should deliver a message that a
crashed replica left in processing` for the delivery that follows it. The duplicate is the
consequence of that second delivery.

**The inbox deduplicates on `(source, idempotency_key)`.** The deduplication window is the
retention period after the last state change of the first row, because retention measures age from
`updated_at` and then deletes the row. A retention period shorter than the
retry window of the source therefore reopens duplicates. Set retention longer than that window. No
test proves that reopening, so treat the last two sentences as a design note, not as a tested
promise.
Proved by `E2EInboxFlowTest.should detect duplicate when same webhook sent twice` for the
deduplication, and by
`RetentionSemanticsTest.inbox age uses updated_at, which is the last state change` for the age
that retention measures.

**A transform error follows the strategy you configure.** `fail` sends the message to the retry
path. `skip` keeps the original payload and continues. `dead` moves the message to the dead-letter
state at once.
Proved by `TransformPipelineTest.SKIP strategy should use original payload on route transform
error`, `TransformPipelineTest.FAIL strategy should return Error on transform failure` and
`TransformPipelineTest.DEAD strategy should return DeadLetter on transform failure` for the three
outcomes. `OutboxPollerTest.should schedule retry on TransformResult Error` and
`OutboxPollerTest.should mark dead on TransformResult DeadLetter` prove that the poller acts on
each outcome.

## Documentation

The docs live at **[queuebox-docs.pages.dev](https://queuebox-docs.pages.dev)**: tutorials, how-to guides, concepts, the
configuration reference and the operations runbook. QueueBox runs on PostgreSQL and on SQL Server:
[the deploy page](https://queuebox-docs.pages.dev/operations/deploy/) holds the supported versions, and
[Use custom tables](https://queuebox-docs.pages.dev/how-to/use-custom-tables/) holds the column mapping.

- Coding agents read [`/llms.txt`](https://queuebox-docs.pages.dev/llms.txt) or [`/llms-full.txt`](https://queuebox-docs.pages.dev/llms-full.txt), and
  every page is also Markdown at its URL plus `.md`.
- The QueueBox agent skill lives in [skills/queuebox](skills/queuebox/SKILL.md). Install it with
  `npx skills add alternayte/queuebox`, or in Claude Code with
  `/plugin marketplace add alternayte/queuebox` and `/plugin install queuebox@queuebox`.
  [Use QueueBox with coding agents](https://queuebox-docs.pages.dev/how-to/use-coding-agents/) holds the detail.

| In this repository | What it holds |
|--------------------|---------------|
| [docs/adr/](docs/adr) | The architecture decision records. |
| [docs/development/](docs/development) | Building, migrations and releasing QueueBox itself. |
| [CONTRIBUTING.md](CONTRIBUTING.md) | How to build, test and submit a change. |
| [TESTING.md](TESTING.md) | The test strategy and the coverage gates. |
| [CHANGELOG.md](CHANGELOG.md) | What changed in each release. |

## Roadmap

| Feature | Target | Note |
|---------|--------|------|
| OpenTelemetry tracing | 1.1 | 1.0 correlates a message with the `X-Correlation-Id` header, the `correlation_id` column, and the `correlationId` field of every log line. See [the runbook](https://queuebox-docs.pages.dev/operations/runbook/). |
| Rate limit per destination | 1.2 | 1.0 rate limits an inbox source. |
| Admin user interface | not scheduled | |
| Kubernetes Helm chart | not scheduled | The Kubernetes section of [the deploy page](https://queuebox-docs.pages.dev/operations/deploy/#kubernetes) covers the same ground. |

## Support

QueueBox is maintained today. Report a defect as a GitHub issue. Report a security defect through
[SECURITY.md](SECURITY.md), never as a public issue. There is no commercial support contract and
no response time commitment for an issue.

The maintainer, a software architect, designs QueueBox and writes much of the code with AI coding
agents. So nothing rests on an agent's word: each guarantee above names a test that CI runs, and
[docs/hardening.md](docs/hardening.md) lists each review finding and the test that proves its fix.

## License

[LICENSE](LICENSE)
