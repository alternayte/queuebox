# Changelog

Every notable change to QueueBox appears in this file.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and QueueBox follows
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).
[docs/development/releasing.md](docs/development/releasing.md) states the compatibility policy for
the configuration schema and for the database schema.

## [Unreleased]

### Added

- **The crash recovery example.** `examples/crash-recovery` kills QueueBox with `SIGKILL` during
  delivery and asserts that no committed message is lost and no rolled-back message is sent. The
  `examples` job of CI runs it.

### Documentation

- **The README states the transaction rule at the top**, and answers "Why not a library or
  Debezium?" and when not to use QueueBox.
- **The README no longer names a version in prose.** It said `0.9.0` while the quick start
  pinned a later tag.
- **`docs/hardening.md` lists the 85 findings of the hardening review**, each with its status and
  the test that proves its fix. It replaces `hardening-doc.md`, `docs/build/` and
  `docs/superpowers/`, which held the internal work order and the build plans and are no longer in
  this repository.

## [0.9.3] — 2026-12-15

This release ships the server image as `v0.9.3`. Migration V15 sets two PostgreSQL column
comments again and changes no data. The configuration does not change. The pull clients do not
change.

### Security

- **The image upgrades busybox and sqlite-libs.** The 0.9.2 image carried CVE-2026-140044 in
  busybox, busybox-binsh and ssl_client 1.37.0-r31, and CVE-2026-119373, CVE-2026-119374 and
  CVE-2026-119379 in sqlite-libs 3.53.4-r0. The image now installs busybox 1.37.0-r32 and
  sqlite-libs 3.54.1-r0.
- **Jackson 3 has a floor of 3.1.7.** logstash-logback-encoder 9.0 brings Jackson 3, and its
  3.0.1 release carries CVE-2026-29062, CVE-2026-68494, CVE-2026-89407, CVE-2026-89425 and
  GHSA-2m67-wjpj-xhg9. The build raises `tools.jackson.core` to 3.1.7, next to the Jackson 2 floor.
- **The CVE-2025-59250 suppression is gone.** It covered a scanner misread of mssql-jdbc
  12.8.2.jre11. The driver is now 13.6.1.jre11, and the scan reports nothing for it.
- **Every OAuth2 `extraParams` value is a secret.** A token endpoint can take a credential in an
  extra field, such as `client_assertion`, and a printed configuration showed every value. Each
  value now prints as a mask and accepts a `file:` reference. The YAML form and the environment
  variables do not change.
- **A braced connection string value no longer prints in part.** The error sanitizer ended a
  `key=value` value at the first semicolon, so `password={a;b}` printed `b}`. The sanitizer now
  reads a braced value to its closing brace. The clients ship the same fix in Go 0.4.2,
  TypeScript 0.4.1 and C# 0.6.1.

### Fixed

- **A SQL Server password with a space no longer prints in part.** The log mask ended a password
  property at whitespace, so `password=my secret;` printed `secret`. In a SQL Server JDBC string a
  property now masks up to the next semicolon, or the whole braced value.

- **The PostgreSQL state column comments name the real states.** The V1 comment on
  `outbox.state` named a `failed` state that no code writes, and the V2 comment on `inbox.state`
  left out `dead`. Migration V15 sets both comments again. It changes no data and no schema
  object, and it does nothing on SQL Server.

- **Every module resolves through the Maven Central mirror.** The 0.9.2 mirror reached the
  settings only. Nine modules declared `mavenCentral()` in their own build file, and that block
  overrides the settings, so the build still met `429 Too Many Requests`. The modules no longer
  declare repositories, and the settings set `FAIL_ON_PROJECT_REPOS`, so a new block fails the
  build.
- **The build logic asks the Gradle Plugin Portal before Maven Central.** The ktlint Gradle plugin
  exists only on the portal, so the mirror missed it and Gradle asked Maven Central next. A `429`
  from Maven Central failed the resolution before Gradle reached the portal, and the Docker build
  failed. The portal now comes first in `buildSrc/settings.gradle.kts`.

### Changed

- **Runtime dependencies move to current releases.** Debezium 3.4.3 to 3.6.3, Kafka (clients and
  Connect) 4.1.2 to 4.3.2, Flyway 11.1.0 to 13.8.0, mssql-jdbc 12.8.2.jre11 to 13.6.1.jre11,
  logstash-logback-encoder 8.0 to 9.0 and slf4j 2.0.16 to 2.0.20. Debezium 3.6.3 builds against
  Kafka 4.3, so Kafka stays on 4.3 and not 4.4. The JSON log format does not change.
- **The build moves to Gradle 9.8.2 and Kotlin 2.5.0.** The Docker build image follows the
  wrapper. The software bill of materials comes from CycloneDX 3.5.1, keeps the same file name,
  and still lists the runtime class path only.

## Client libraries: Go 0.4.2, TypeScript 0.4.1, C# 0.6.1 — 2026-12-02

The tags `clients/go/v0.4.2`, `typescript-v0.4.1` and `csharp-v0.6.1` ship the three clients. The
server image stays at 0.9.2. The clients need no schema change.

### Security

- **A braced connection string value no longer prints in part.** The error sanitizer ended a
  `key=value` value at the first semicolon, so `password={a;b}` printed `b}`. Each client now
  reads a braced value to its closing brace, with `}}` as an escaped brace.
- **A SQL Server password with a space or a semicolon no longer prints in part.** Each client
  masks a `;password=` property (also `pwd`, `secret` and `token`) up to the next semicolon, or
  the whole braced value, as the server does. `clients/redaction-corpus.json` carries both cases,
  so the server and the three clients prove the same result.

## Client libraries: Go 0.4.1 — 2026-12-02

The tag `clients/go/v0.4.1` ships the Go module. The server image stays at 0.9.2. The TypeScript
client and the C# client did not change and stay at 0.4.0 and 0.6.0.

### Fixed

- **The Go client no longer leaves a SQL Server transaction open when it stops.** `Run` cancelled
  the claim with the caller's context. When the cancellation landed after the server ran the
  claim but before the commit, `database/sql` rolled back with the cancelled context, and
  go-mssqldb returned without a rollback on the server. The pool kept the session with the
  transaction open and the claimed rows locked, so every later statement on those rows waited.
  An application that stops a worker and keeps its pool met this lock. The claim now runs
  without the caller's cancellation, as the handler transaction already does, and `Run` stops
  after it. The contract suite hung on this lock in CI.

## [0.9.2] — 2026-11-26

This release ships the server image as `v0.9.2`. It has no migration and no configuration change.
The pull clients do not change.

### Security

- **The image moves to a newer Temurin base.** The pinned Temurin base carried CVE-2026-109908
  in libfontenc 1.1.9-r0. The new digest ships libfontenc 1.1.10-r0.

### Fixed

- **The build resolves dependencies through a Maven Central mirror first.** Maven Central
  answered GitHub runners with `429 Too Many Requests`, so a different CI job failed most days.
  Both settings files now list Google's mirror of Maven Central before Maven Central.
  Plugin marker modules still come from the Gradle Plugin Portal, because the mirror serves
  different marker POMs. `gradle/verification-metadata.xml` checks every artifact, whatever the
  host.

## [0.9.1] — 2026-11-10

This release ships the server image as `v0.9.1`, with migrations V13 and V14. Both change
PostgreSQL only. The pull clients do not change.

### Security

- **snappy-java 1.1.10.9.** The Kafka client brought snappy-java 1.1.10.7, which carries
  CVE-2026-108106 and CVE-2026-93451. A security floor in `gradle/libs.versions.toml` raises it.
- **The image upgrades brotli-libs, musl and zlib.** The pinned Temurin base carried
  CVE-2026-111497 (brotli-libs), CVE-2026-107891 (musl) and CVE-2026-85091 (zlib). The runtime
  stage upgrades the three packages to their fixed releases.

### Added

- **A Compose stack that runs the published image.** `docker-compose.image.yml` starts
  `ghcr.io/alternayte/queuebox:0.9.1` with PostgreSQL and the test receiver, so a first run needs
  no checkout and no build. It mounts the `queuebox.yml` beside it, and `examples/queuebox.yml` is
  that file. `docker-compose.yml` still builds the image from the source for a contributor.

### Fixed

- **The PostgreSQL pull claim no longer reads the whole backlog after a stale `ANALYZE`.** Two
  older indexes held every pending pull row, and the planner chose each of them over
  `idx_inbox_pull_pending`. With statistics from an empty queue, it read every pending row
  through `idx_inbox_pending` and sorted them, so each claim got slower as the backlog grew.
  Migration V13 adds `idx_inbox_push_pending` for the push claim, and drops
  `idx_inbox_consumption_pending` and `idx_inbox_pending`. The build of the new index blocks
  inserts into the inbox until it ends, as V8 does. No client changes. Fixes #117.
- **PostgreSQL refreshes the inbox and outbox statistics while a backlog grows.** Retention keeps
  most rows of both tables, so the default autovacuum thresholds, a fraction of the table, did not
  start an analyze for a backlog. Migration V14 sets `autovacuum_analyze_scale_factor = 0.005`,
  `autovacuum_analyze_threshold = 1000`, `autovacuum_vacuum_scale_factor = 0.01` and
  `autovacuum_vacuum_threshold = 1000` on both tables. It keeps each key that the table already
  carries, so a value that an operator set stays. Fixes #116.
- **Every documented first run uses the published image.** The quick start in `README.md` and the
  [first outbox message](site/src/content/docs/tutorials/first-outbox-message.mdx) tutorial told
  the reader to clone the repository and build the image, although the project publishes one. The
  quick start now runs `ghcr.io/alternayte/queuebox:0.9.1` with `docker run`, and the tutorial runs
  it with `docker-compose.image.yml`.
- **The deploy and security pages name a tag that the registry holds.** Both named
  `ghcr.io/alternayte/queuebox:1.2.3`. The registry answers that tag with `MANIFEST_UNKNOWN`, so
  every copied command on those pages failed. Both name `0.9.1` now, and
  [docs/development/releasing.md](docs/development/releasing.md) carries the release step that
  moves each pin.

## [0.9.0] — 2026-10-16

This release ships the server image as `v0.9.0`, with migration V12. The pull clients that set
the new column ship on their own tags: Go `clients/go/v0.4.0`, TypeScript `typescript-v0.4.0` and
C# `csharp-v0.6.0`. Each needs the V12 schema.

### Added

- **The inbox has an `updated_at` column that every state change sets.** A downstream loader can
  read the rows that changed after its cursor, the change to `dead` included. The store, a claim,
  the recovery of an expired claim, the change to `processed`, a pull retry and the change to
  `dead` set it from the database clock. A lease renewal does not. The cursor is a time, so a
  loader must re-read a lag window that is longer than the longest write transaction; the
  [inbox table](site/src/content/docs/reference/inbox-table.mdx) page states the rules. Migration
  V12 adds the column, fills it for the existing rows with the latest of `created_at`,
  `scheduled_at`, `claimed_at` and `processed_at`, and adds `idx_inbox_updated_at`. The fill
  writes every inbox row once. QueueBox stops at start when a custom inbox table has no such
  column, and it prints the `ALTER TABLE` statement. The column mapping key is
  `database.columnMapping.inbox.updatedAt`. Fixes #100.
- **The PostgreSQL outbox has an index on `updated_at`.** V12 adds `idx_outbox_updated_at`, so a
  loader can read the outbox the same way. SQL Server already has `idx_outbox_state_updated`.

### Changed

- **Inbox retention measures from `updated_at`.** It measured from `created_at`, so a row that
  finished after a long retry, or a replayed row, could go in the same moment it finished. A row
  now stays for the full `maxAge` after its last change.
- **QueueBox writes the outbox `updated_at` from the database clock.** It wrote the clock of the
  replica, so two replicas with different clocks wrote values out of order. On PostgreSQL the
  column default becomes `clock_timestamp()`, the statement time, instead of the transaction
  start. On SQL Server the value is now UTC, from `SYSUTCDATETIME()`. A replica whose JVM did not
  run in UTC wrote a local time before, so the existing rows of such a deployment are off by the
  UTC offset until retention removes them. The image runs in UTC.

### Security

- **`lz4-java` moves to 1.11.4.** `kafka-clients` brought `at.yawk.lz4:lz4-java` 1.10.1, which
  carries CVE-2026-106451, a HIGH advisory for arbitrary code execution through an insecure
  temporary file. A dependency floor raises it to 1.11.4.

### Upgrade

- A replica of 0.8.x keeps running against V12, but it does not set the inbox `updated_at`. A
  loader that reads by `updated_at` during the rollout does one full reload after the last old
  replica stops.
- A pull consumer on Go 0.3, TypeScript 0.3 or C# 0.5 does not set the column either. The rows
  that it claims and finishes move the cursor only after it moves to the new client release.

## [0.8.1] — 2026-10-03

This release ships the server image alone, as `v0.8.1`. It has no migration and no configuration
change. No client library changed.

### Fixed

- **A SQL Server claim no longer comes back empty while another claim commits.** The inbox relay
  claim and the outbox claim on SQL Server take an application lock, so one claim runs at a time.
  The lock was released before the claim transaction committed, so a second claimer could run
  while the first still held its row locks. Its `READPAST` scan then skipped those rows, and with
  some query plans every pending row, so it claimed nothing although rows were free. Delivery was
  never wrong, but a replica lost a polling round. The lock now lasts until the claim commits or
  rolls back. PostgreSQL is not affected.

## [0.8.0] — 2026-10-02

This release ships the server image alone, as `v0.8.0`. It has no migration. The C# client ships
on its own tag, `csharp-v0.5.0`; see the entry below. The TypeScript client and the Go client stay
at 0.3.1.

### Added

- **A source reads the publish time of a message.** The optional keys `scheduledAtHeader` and
  `scheduledAtPath` name a header and a JSONPath that carry the publish time, on all four source
  kinds. QueueBox sets `scheduled_at` to that time plus the `initialDelay` of the source. A pull
  claim and the relay claim take the rows of one aggregate in the order of `scheduled_at`, so the
  messages leave in publish order, at any prefetch and with any number of QueueBox instances. The
  header comes first, then the path, then the time of the broker protocol: the AMQP `timestamp`
  property, the Kafka record timestamp or the JetStream message time. A value is an ISO-8601 time
  or a number of seconds or milliseconds since 1970. A publish time later than the receipt counts
  as the receipt time. A source that sets either key must set an `initialDelay` above zero, or
  the start stops. `scheduledAtHeader: timestamp_in_ms` reads the stamp that RabbitMQ 3.12 and
  later can add at the broker. A message that arrives later than the delay is out of order, and a
  pull retry lets a later message pass. No migration and no client library change. Fixes #91.

### Changed

- **The relay claim orders by `scheduled_at`, then by `created_at`.** It ordered by `created_at`
  alone. Both columns hold the receipt time for a source that sets no `initialDelay` and reads no
  publish time, so such a source sees no change.

## Client libraries: C# 0.5.0 — 2026-10-02

The tag `csharp-v0.5.0` ships `QueueBox.Inbox`, `QueueBox.Inbox.DependencyInjection` and the new
`QueueBox.Inbox.EntityFrameworkCore` 0.5.0 on NuGet. The TypeScript client and the Go client did
not change and stay at 0.3.1. It is a minor release because a consumer of `InboxDbContextFactory`
must change its project; see Breaking.

### Breaking

- **`InboxDbContextFactory` moves to `QueueBox.Inbox.EntityFrameworkCore`.** The type shipped in
  `QueueBox.Inbox.DependencyInjection`, so that package depended on
  `Microsoft.EntityFrameworkCore.Relational` 8.0.11 for one static helper. A consumer that wanted
  `AddQueueBoxInbox` alone took Entity Framework Core and its version floor, and a project pinned
  below 8.0.11 failed to restore with NU1605. `QueueBox.Inbox.DependencyInjection` now depends on
  `QueueBox.Inbox` and `Microsoft.Extensions.*` alone. The type keeps its name, its method and its
  behaviour. Migration: add the package `QueueBox.Inbox.EntityFrameworkCore`, and change
  `using QueueBox.Inbox.DependencyInjection;` to `using QueueBox.Inbox.EntityFrameworkCore;` where
  the code calls `InboxDbContextFactory`. Fixes #90.

## Client libraries: C# 0.4.0 — 2026-10-02

The tag `csharp-v0.4.0` ships `QueueBox.Inbox` and `QueueBox.Inbox.DependencyInjection` 0.4.0 on
NuGet. The server image stays at 0.7.0. The TypeScript client and the Go client did not change
and stay at 0.3.1.

### Added

- **`AddQueueBoxInbox` takes a handler factory.** The new overload takes a
  `Func<IServiceProvider, InboxHandler>` in place of the handler. The factory receives the root
  provider and runs once, when the host creates the worker, so a handler can take a logger, a
  `TimeProvider` or an `IServiceScopeFactory` from the container. The worker opens no scope for a
  message. The overload with a handler value stays as it is. `QueueBox.Inbox` has no change and
  moves to 0.4.0 only because the two packages ship at one version. Fixes #88.

## [0.7.0] — 2026-10-01

This release ships the server image alone, as `v0.7.0`. No client library changed, so all four
client packages stay at 0.3.1. It has no migration.

### Added

- **An inbox source computes its keys with a JSONata expression.** The optional keys
  `idempotencyKeyExpression`, `eventTypeExpression` and `aggregateIdExpression` take a JSONata
  expression on the received body, on all four source kinds. QueueBox evaluates the expression
  before the source transform and before the path key, which stays the fallback. On an HTTP source
  the key header still comes first. A string, a number or a boolean is the value, and a whole
  number has no decimal point. An object, an array, `null` and a blank string give no value. An
  expression that fails gives no value and writes one warning, with a limit of 100 ms and a depth
  of 100. An expression that does not compile stops the start. `aggregateIdExpression:
  $split(subject, "/")[2]` reads `515725` from `/organization/515725/invitation/66725563`, so the
  claim serialises the messages of one aggregate without a write after the claim.
  `idempotencyKeyExpression` satisfies the HTTP check for an idempotency key, and
  `eventTypeExpression` satisfies the check of a `{{ eventType }}` topic. Fixes #83.
- **A path key takes a list of JSONPaths.** `idempotencyKeyPath`, `eventTypePath` and
  `aggregateIdPath` take one JSONPath, as before, or a list. QueueBox reads the paths in order and
  takes the first one that gives a value. Every path stays definite, and an empty list stops the
  start. A list loads from indexed variables, such as `QUEUEBOX_SOURCES_ORDERS_AGGREGATEIDPATH_0`.
  Fixes #85.
- **`initialDelay` holds a received row.** The optional source key takes a duration such as `30s`.
  QueueBox sets `scheduled_at` to the database time of the receipt plus the delay, and no claim
  takes the row before that time. The hold uses no handler slot, no lease and no attempt. The key
  applies to a pull source and to a push source. Fixes #84.

### Changed

- **The relay claim takes a row only when `scheduled_at` has passed.** The relay ignored the
  column before, so a push row could not be held. QueueBox writes `scheduled_at` at the receipt
  time for a source without `initialDelay`, so a deployment that sets no delay sees no change.
  During a rolling upgrade, a 0.6.0 instance still forwards a held push row at once. Set
  `initialDelay` on a push source after every instance runs this release.

### Security

- The Jackson version floor is raised to 2.21.7, which closes CVE-2026-68497, CVE-2026-91776 and
  CVE-2026-91777 in `jackson-databind`.

## [0.6.0] — 2026-09-29

### Added

- **An HTTP source reads its keys from a request header.** The optional keys
  `idempotencyKeyHeader`, `eventTypeHeader` and `aggregateIdHeader` name a header for the
  idempotency key, the event type and the aggregate ID. The header wins, and the matching path key
  is the fallback. A header name matches in any letter case. QueueBox trims the value, and an
  empty value counts as missing. A request with no idempotency key gets `400`, as a missing path
  does. `idempotencyKeyPath` is now optional on an HTTP source, but the source must set it or
  `idempotencyKeyHeader`. A key header named `Authorization`, `Proxy-Authorization`, `Cookie` or
  the `auth.headerName` of the source stops the start, because QueueBox never stores those
  headers. The keys load from YAML and from `QUEUEBOX_*` variables. A GitHub source keys on
  `X-GitHub-Delivery`, so a redelivery is a duplicate and two deliveries with the same body are
  two rows. Fixes #80.

### Fixed

- **The GitHub sample sources key on `X-GitHub-Delivery`.** The packaged configuration,
  `examples/queuebox.yml` and the docs read `$.delivery` and `$.action` from the body. A GitHub
  body has no `delivery` field, so the samples rejected every delivery with `400`. They now read
  `X-GitHub-Delivery` and `X-GitHub-Event`.

## [0.5.0] — 2026-09-26

This release ships the server image alone, as `v0.5.0`. No client library changed, so all four
client packages stay at 0.3.1. It is a minor release because a configuration that 0.4.1 accepted
can now stop the start; see Breaking for each migration step.

### Breaking

- **An unknown configuration key or `QUEUEBOX_*` variable stops the start.** QueueBox used to
  ignore both, so a misspelled key ran with its default without a sign. One error now lists every
  offending path, with a suggestion for a near miss. A `QUEUEBOX_*` name in a Kubernetes
  service-link form that binds no setting, such as `QUEUEBOX_DB_SERVICE_HOST`, is ignored.
  Migration: fix each path that the error lists. Fixes #65.
- **`type` selects the kind of a destination, a source and an auth block.** QueueBox used to infer
  the kind from the keys and ignore `type`, so `type: rabbitmq` with a `baseUrl` ran as an HTTP
  destination. `type` is now required on every destination and every auth block. A source without
  `type` is `http`, as before. A key that the kind does not take stops the start. Migration: add
  `type` to each destination and auth block that lacks it. Fixes #65.
- **A database with QueueBox tables but no migration history stops the start.** Flyway used to
  baseline such a database at version 0 and replay every file, which failed at V6 on a schema an
  operator applied by hand. The start now names the fix: run
  `queuebox migrate --baseline <version>` once with the last version applied by hand. Fixes #66.

### Added

- **`queuebox migrate`** applies the bundled migrations and exits, with the same image,
  configuration and history as the startup migration. A privileged operator runs it, and the
  service runs with `database.migrate: false` and no DDL rights. `migrate --baseline <version>`
  records the history of a hand-applied database. Exit codes: 0 success, 1 failure, 2 usage.
  This replaces applying the migration files by hand. Fixes #66.

## [0.4.1] — 2026-09-26

This release ships the server image as `v0.4.1`, and the three client libraries as 0.3.1:
`QueueBox.Inbox` and `QueueBox.Inbox.DependencyInjection` on NuGet, `@alternayte/queuebox-inbox`
on npm, and the Go module `clients/go`. The client libraries change only their license metadata.

### Fixed

- **HMAC authentication works on the admin routes.** The admin routes checked a signature before
  they read the body, so every HMAC request got 500. They now read the body under
  `admin.maxPayloadBytes` first, as the inbox routes do. A correctly signed request passes, and a
  wrongly signed one gets 401. An unauthenticated request with a body over the limit now gets 413
  instead of 401. Fixes #62.
- **`signaturePayloadFormat: timestamp-dot-body` loads.** The loader accepted only the constant
  names `BODY` and `TIMESTAMP_DOT_BODY`, although the validator message and the docs name
  `timestamp-dot-body` and `body`. All four spellings now load, from YAML and from `QUEUEBOX_`
  variables. Fixes #63.
- **Inbox transforms bind `$idempotencyKey` and `$eventType`.** Both variables were documented but
  never bound. A missing value binds as JSON null. Every variable bound before stays bound. Fixes
  #64.
- **The client packages declare the MIT license.** The npm package, both NuGet packages and the
  three client READMEs declared Apache-2.0, but the repository is MIT. The metadata changes on the
  next client release. Fixes #67.

## [0.4.0] — 2026-09-25

This release ships the server image alone, as `v0.4.0`. No client library changed, so all four
client packages stay at 0.3.0. It is a minor release because a custom outbox table needs a new
column; see Breaking.

### Breaking

- **The outbox table needs a `sequence` column.** Migration V11 adds it to the default
  schema on PostgreSQL and SQL Server and numbers the existing rows in `created_at` order. Stop
  every replica of the old version before V11 runs, because the old claim ignores the key rule. A
  custom outbox table must add a `BIGINT` column that the database fills on insert and map it as
  `database.columnMapping.outbox.sequence`. QueueBox stops at startup without it and prints the
  `ALTER TABLE` statement.

### Fixed

- **The outbox delivers the rows of one key in insert order.** The poller published the rows of one
  `key` in parallel, rows that one transaction wrote shared `created_at` and had no fixed order, and
  a retry let the later rows of its key pass it. The claim now takes a row of a non-empty key only
  when no earlier row of that key is `pending` or `processing`, and it orders one key by the new
  `sequence` column. A dead row releases its key. Rows with an empty `key` keep parallel delivery.
  See [ordering](https://queuebox-docs.pages.dev/concepts/ordering/#order-and-the-key). Fixes #58.

### Security

- **Dependencies and the image carry no known HIGH or CRITICAL advisory.** `io.nats:jnats` moves to
  2.26.3, which brings `org.bouncycastle:bcprov-lts8on` 2.73.12.1 and fixes CVE-2026-8763
  (critical) and CVE-2026-13506. `com.rabbitmq:amqp-client` moves to 5.35.0 and fixes
  CVE-2026-75516. The image upgrades Alpine `libexpat` to 2.8.5-r0, which fixes CVE-2026-66046,
  CVE-2026-76641, CVE-2026-93990, CVE-2026-76956 and CVE-2026-76957; the last two were suppressed
  in `.trivyignore` and are no longer.

## [0.3.2] — 2026-09-15

This release ships the server image alone, as `v0.3.2`. No client library changed, so all four
client packages stay at 0.3.0.

### Fixed

- **A RabbitMQ destination publishes persistent messages.** The publisher set no AMQP delivery
  mode, so the broker treated every message as transient, and a broker restart lost every
  delivered message that still waited in a durable queue. The publisher now sets delivery mode 2
  by default. The new destination field `deliveryMode` accepts `persistent`, the default, or
  `transient`. Kafka destinations already publish with `acks=all` and idempotence, and NATS
  destinations already persist through JetStream by default, so neither changes.

## [0.3.1] — 2026-09-15

This release ships the server image alone, as `v0.3.1`. No client library changed, so
`QueueBox.Inbox`, `QueueBox.Inbox.DependencyInjection`, `@alternayte/queuebox-inbox` and the Go
client all stay at 0.3.0.

### Fixed

- **The image reports its release version.** The image build had no access to the Git tag, so the
  `queuebox_info` metric of every published image carried `version="0.0.0-SNAPSHOT"`, including
  0.2.1 and 0.3.0. The release now passes the tag version into the image build, and the release
  workflow checks the pushed image before it publishes the GitHub release. The code in the image
  is otherwise identical to 0.3.0.

## [0.3.0] — 2026-09-15

Four tags publish together at this release: `v0.3.0`, which ships the server image, and
`csharp-v0.3.0`, `typescript-v0.3.0` and `clients/go/v0.3.0`, which each ship one pull client
library.

The release is a MINOR release that carries a breaking change, which Semantic Versioning permits
below 1.0.0. The change affects a deployment with a custom inbox table or with
`database.migrate: false`. A deployment that the bundled migrations manage needs no action.

### Breaking

- **A custom inbox table needs a `headers` column.** QueueBox stops at startup when the inbox table
  has no column for `database.columnMapping.inbox.headers`. The error gives the `ALTER TABLE`
  statement. A schema that the bundled migrations manage gets the column from
  `V10__add_inbox_headers.sql` and needs no action. A deployment with `database.migrate: false`
  must add the column before it upgrades:

  ```sql
  -- PostgreSQL
  ALTER TABLE inbox ADD COLUMN headers JSONB NOT NULL DEFAULT '{}';
  -- SQL Server
  ALTER TABLE inbox ADD headers NVARCHAR(MAX) NOT NULL DEFAULT '{}';
  ```

  Replace `inbox` and `headers` with your own table and column names.

### Added

- **The inbox stores the headers of each received message.** The new `headers` column holds one
  string value per key. RabbitMQ, Kafka, NATS and HTTP sources fill it. An HTTP source omits
  `Authorization`, `Proxy-Authorization`, `Cookie` and the header of the source authentication.
  `docs/integration.md` describes how each source converts its values.
- **Each source can filter messages on their headers.** `sources.<name>.filter.require` and
  `sources.<name>.filter.exclude` hold rules with `equals`, `in`, `matches` or `exists`. A broker
  acknowledges a filtered message, and an HTTP source answers `202` with
  `{"status":"filtered"}`. QueueBox stores no row. The new counter
  `queuebox_inbox_filtered_total{source}` counts the drops. See `docs/configuration.md`.
- **An inbox transform can read `$headers`.**
- **The relay carries the inbox headers onto the outbox row.** `x-inbox-id`, `x-source`,
  `x-idempotency-key` and `X-Correlation-Id` replace a received header of the same name in any
  letter case.
- **The pull clients expose the stored headers** (`csharp-v0.3.0`, `typescript-v0.3.0`,
  `clients/go/v0.3.0`). `InboxMessage.Headers` in C#, `message.headers` in TypeScript and
  `Message.Headers` in Go carry the `headers` column. Each client maps the column name through its
  schema options. A client at this version needs the V10 schema.

### Changed

- **The server runs on Kotlin 2.4.20 and Exposed 1.5.0** (`v0.3.0`). Ktor, kotlinx, Micrometer,
  Logback, HikariCP, json-path, jsonata and the PostgreSQL driver also moved to their current
  versions. The dependency verification metadata carries the checksums of every new artifact.
- **The image pins each base image by tag and digest** (`v0.3.0`). The build image stays on
  `gradle:8.13-jdk21` and the runtime image stays on `eclipse-temurin:21-jre-alpine`.

## [0.2.1] — 2026-09-11

This release ships the server image alone, as `v0.2.1`. No client library changed, so
`QueueBox.Inbox`, `QueueBox.Inbox.DependencyInjection`, `@alternayte/queuebox-inbox` and the Go
client all stay at 0.2.0.

Both fixes below affect one deployment shape: a deployment that configures QueueBox with the
`QUEUEBOX_` variables and mounts no configuration file. `docs/configuration.md` documents that
shape, and it did not work. A deployment that mounts a configuration file is unaffected by either
fix.

### Fixed

- **A deployment that configures QueueBox through the `QUEUEBOX_` variables alone no longer
  inherits the packaged demonstration configuration.** QueueBox packages a `queuebox.yml` in the
  image as a fallback for a local run. It carries two demonstration inbox sources, `stripe` and
  `github`, two destinations, and two routes. A deployment that set only the `QUEUEBOX_` variables
  read that file as its base, and Hoplite merged it key by key, so the deployment served
  `/inbox/stripe` and `/inbox/github` although its own configuration declared no source, and it
  carried a route to `https://api.example.com`. QueueBox now reads the packaged file only when the
  deployment supplies no external file **and** sets no `QUEUEBOX_` variable.

  An external file already replaced the packaged file rather than merging with it. Only the
  variable-only path was affected.

  **Check this before you upgrade.** On a deployment that sets the `QUEUEBOX_` variables and
  mounts no configuration file, request `POST /inbox/stripe` and `POST /inbox/github`. An answer
  other than 404 means the deployment served an inherited endpoint, and this upgrade closes it.
  A deployment that relied on an inherited source, destination or route must now declare it. A
  deployment that mounts a configuration file, as every `docker-compose.yml` in this repository
  does, is unaffected.

- **A route now binds from the `QUEUEBOX_` variables.** `routes` is the one list in the
  configuration. QueueBox passed every variable to Hoplite as a flat path, so
  `QUEUEBOX_ROUTES_0_TOPICPATTERN` arrived as `routes.0.topicpattern`, which reads as a map keyed
  by `0`. Hoplite builds no list from a map, and the start failed with `'routes': Required a List
  but a Map cannot be converted to a collection`. A deployment could therefore declare no route
  through the variables, and had to supply a configuration file. QueueBox now builds a real list
  from the indices, in index order.

  `EnvConfigLoader` documented this as working, and named `QUEUEBOX_ROUTES_0_TOPIC_PATTERN` as an
  example. The example was wrong twice: the feature did not work, and a leaf name carries no
  underscore, so the variable is `QUEUEBOX_ROUTES_0_TOPICPATTERN`.

- **The environment only example in `docs/configuration.md` now starts.** Its `docker run` block
  and its Compose block declare the `stripe` source but set no `eventTypePath`. The startup
  validator rejects that, because the default topic template reads `eventType` and every message
  of the source would go dead. Both blocks now set it. A test carries the same variables, so a
  later change to either block that breaks the deployment fails the build.

## [0.2.0] — 2026-09-10

Four tags publish together at this release: `v0.2.0`, which ships the server image alone, and
`csharp-v0.2.0`, `typescript-v0.2.0` and `clients/go/v0.2.0`, which each ship one pull client
library. A tag ships only the artifact it names. The entries below say which tag carries each
change, so an operator upgrading the image, or a consumer upgrading one client library, can tell
what they actually get.

This is also the first entry in this file for Kafka, for NATS, and for the three pull client
libraries, none of which the `0.1.0` entry named. The client libraries already shipped once each,
as `csharp-v0.1.0` and `csharp-v0.1.1`, as `typescript-v0.1.0`, and as `clients/go/v0.1.0` and
`clients/go/v0.1.1`, each carrying an initial pull worker for PostgreSQL and SQL Server. This
release is the first to record any of that here.

### `v0.2.0` — the server image

#### Added

- **A Kafka inbox source and outbox destination.** Kafka has no per-message acknowledgement, only
  an offset, so the consumer processes one partition in offset order and commits only the run that
  the inbox already stored. A body that is not JSON is stored dead and its offset still moves.
- **A NATS JetStream inbox source and outbox destination.** The source is JetStream only, because
  core NATS delivers a message once, to whoever is listening, and cannot acknowledge anything. The
  consumer is durable and pull based, and it acknowledges one message at a time, only after the
  inbox row commits.
- **A per-row destination address.** A RabbitMQ destination can set its own `exchange` as a
  template, or read the exchange from a row column through `exchangeFrom`. The same choice exists
  for the Kafka `topic` (`topicFrom`) and the NATS subject (`subjectFrom`). The column a `*From`
  setting names must be one of exactly three permitted names: `aggregate_type`, `topic`, or `key`;
  any other name fails the startup. A service with many aggregate types no longer needs one
  destination and one route per type. A rendered address that is empty, or that the broker refuses,
  fails the row through the normal retry path; QueueBox never guesses a name and never falls back
  to a default.
- **An `aggregate_type` field to render an address from.** A row can carry `aggregate_type`, and a
  destination template can read it, in the same way Debezium reads `aggregatetype`.
- **Startup validation of every address template.** QueueBox now checks the exchange template, the
  topic template and the subject template of every destination at startup, and fails fast with the
  name of the unknown field and the name of the destination, instead of failing on the first
  message.
- **A RabbitMQ destination can set its own `routingKeyTemplate`.** The router renders it against the
  row, and the publisher uses the result when the matched route sets no `routingKeyTemplate` of its
  own.
- **A documented outbox insert.** `docs/integration.md` now shows a worked insert for each database,
  inside the application transaction, with `headers` and `aggregate_type` populated, together with
  the Entity Framework Core mapping for both columns.
- **A queue-not-found error that names its own fix.** A missing RabbitMQ source queue now states
  that the queue does not exist, that QueueBox does not declare a source queue by default, and that
  `declareQueue: true` changes that. A new per-source `declareQueue` setting, default `false`,
  declares a durable queue with the configured name before QueueBox consumes from it.
- **Two lag metrics, in seconds.** `queuebox_outbox_oldest_pending_age_seconds` and
  `queuebox_inbox_oldest_pending_age_seconds` report the age of the oldest row in state `pending`
  for the outbox table and the inbox table, and zero when no row is pending. A row count alone
  cannot tell an operator whether the relay is busy or has stopped. Each gauge refreshes at most
  once per interval: `outbox.pendingGaugeIntervalMs` and `inbox.relay.pendingGaugeIntervalMs`,
  both 5000 by default, so a metrics scrape runs no extra database query.
- **`POST /admin/replay`.** Behind the existing admin guard, the endpoint moves a selected set of
  `sent` or `dead` rows back to `pending`, selected by a time range, by source, by destination, or
  by an explicit list of identifiers. A request with no filter answers 400, because a replay of
  everything must never be an accident. A row in `pending` or `processing` never moves, because the
  relay owns it. The response reports the count of rows moved.
- **A per-source `attributeHeaders` block.** A source can map the three inbox attribute header
  names, `idempotencyKey`, `aggregateId` and `eventType`, to the header names its own producer
  sends. Each name defaults to the value QueueBox has always read, so no existing deployment
  changes. The setting replaces a header name inside the existing fallback chain and keeps the
  chain order. RabbitMQ, Kafka and NATS all read this setting.
- **The ordering guarantee, stated in `docs/delivery-semantics.md`.** QueueBox delivers at least
  once. In push mode, one aggregate holds at most one message in flight, so the relay preserves the
  order of that aggregate. In pull mode the same rule now holds, and it holds across every worker
  instance. QueueBox preserves no order between two different aggregates. A poller delivers in claim
  order, not in commit order, so a reader that needs commit order must not rely on the row
  identifier.

#### Fixed

- **The RabbitMQ consumer no longer requeues a body that never parses.** A body that is not JSON now
  produces one row in state `dead`, in one transaction, with the raw body and the reason, and one
  acknowledgement. Before this fix the consumer requeued the same body forever at broker speed, and
  an operator had to stop the container and purge the queue by hand. A genuine storage failure still
  requeues, because that failure is transient and a body that is not JSON is not.

#### Breaking changes

- **A route-level `routingKeyTemplate` no longer selects the NATS subject.** Use the destination's
  `subject` template or `subjectFrom` instead.

#### Security

- The Netty version floor is raised to 4.2.17.Final, which closes CVE-2026-75595.
- The redaction of a driver error and of a masked credential now runs in time linear to the length
  of the text. The previous pattern was quadratic, so a destination or a driver that returned a
  long error text could stall the caller. The behaviour is unchanged for every real credential and
  every registered URI scheme.

#### Known limitations

- **SQL Server pull claim throughput has a per-source ceiling.** The claim serializes per source
  through an application lock, so one source reaches roughly 110 to 140 claims per second, and
  adding more workers to that source does not raise the ceiling. Scale by adding sources instead of
  workers. PostgreSQL has no such constraint, because its claim does not serialize through an
  application lock.
- **SQL Server stores `created_at` as the local wall clock of the writing host, not as a UTC
  instant**, because the column is `DATETIME2` and the driver converts it through the JVM default
  calendar. This release adds three operator-visible features that read that column: the two age
  gauges and the `POST /admin/replay` time-range filter. Claim order and retention age already
  depended on it. Each is wrong by the host's UTC offset when application instances, or the
  database itself, do not share one time zone. Run every QueueBox instance for one SQL Server
  database in the same time zone, and prefer UTC for all of them.

### Migrations

Two migrations ship with this release, for both PostgreSQL and SQL Server.

- **`V9__add_aggregate_type.sql`** adds a nullable `aggregate_type` column to the outbox table. It
  is additive. An existing writer that never sets the column keeps working.
- **`V8__add_pull_claim_indexes.sql`** adds two indexes that the pull claim needs. On both engines
  the migration uses a plain `CREATE INDEX`, which locks out inserts to the inbox table for the
  duration of the build. **Applying this migration to a populated database needs a maintenance
  window.** An operator who cannot take one must apply the index online instead:
  `CREATE INDEX CONCURRENTLY` on PostgreSQL, run outside a transaction block; on SQL Server,
  `CREATE INDEX ... WITH (ONLINE = ON)`, available on Enterprise Edition and on Azure SQL. Both
  migrations create filtered indexes, which on SQL Server need `SET QUOTED_IDENTIFIER ON` at
  create time. Flyway's own driver sets this on by default, but an operator who applies `V8`
  by hand on SQL Server must set it explicitly first. See `docs/development/migrations.md`.

### `csharp-v0.2.0`, `typescript-v0.2.0`, `clients/go/v0.2.0` — the pull client libraries

These three tags publish together, each at 0.2.0, and each carries the same three changes.

#### Added

- **`QueueBox.Inbox.DependencyInjection`, a new NuGet package, published for the first time
  alongside `csharp-v0.2.0`.** It ships `AddQueueBoxInbox`, which registers the options, the
  connection source, and exactly one hosted service per named worker. A second registration under
  the same name throws instead of silently replacing the first worker. It also ships an Entity
  Framework Core helper that builds a database context on the connection and the transaction of the
  message, so the application write and the completion commit together or neither does. The core
  package, `QueueBox.Inbox`, keeps its single dependency on
  `Microsoft.Extensions.Logging.Abstractions`, which is why these helpers ship in a second package
  rather than in the core one. Both packages publish at the same version, and
  `QueueBox.Inbox.DependencyInjection` depends on `QueueBox.Inbox` pinned to that exact version, so
  the two can never drift apart.
- **The pull claim now reserves one in-flight message per aggregate**, in all three client
  libraries, on both PostgreSQL and SQL Server. Before this fix, several handlers of one aggregate
  ran at the same time in an arbitrary order, and a handler that read a row and then wrote it failed
  with a duplicate key error whenever it met a sibling message.

#### Breaking changes

- **The pull client concurrency default is now one**, in all three client libraries. It was the
  batch size, so as many handlers ran at one time as the batch size configured, and nothing in the
  API said so. A handler that read a row and then wrote it failed with a duplicate key error when it
  met a sibling message. To restore the old behaviour, set `MaxConcurrency` (C# and Go) or
  `maxConcurrency` (TypeScript) to the batch size.
- **The SQL Server pull claim's lock timeout is now ten seconds**, down from a longer wait that
  competed with driver defaults. Set every driver request timeout or command timeout to at least 30
  seconds, so the server always raises `Msg 51000` before the driver itself gives up. A driver
  timeout that fires first hides the retry signal and can leave the per-source lock held until the
  connection resets.
- **`Msg 51000` from a pull claim is now a transient error, and a client must retry it rather than
  treat it as a data error.** The message means that `sp_getapplock` could not take the per-source
  lock in time, because another worker of the same source holds it, not that the claimed row is
  invalid. A client that already retries a transient failure needs no code change; a client that
  distinguishes error codes must add this one to its retry list.

## [0.1.0] — 2026-09-06

The first release. QueueBox is a transactional outbox and inbox relay between HTTP endpoints,
PostgreSQL or SQL Server, and RabbitMQ. Everything below is new to a user, because no earlier
release exists.

### Added

- **Inbox to outbox relay.** An HTTP or AMQP source writes a message to the inbox table. The relay
  moves the message into the outbox table in one transaction. The outbox poller then delivers it.
- **Message ordering per aggregate.** The inbox claim serialises the messages of one aggregate, so
  a consumer sees them in the order that the producer sent them.
- **Crash recovery.** A claim records an opaque token and a lease. A restarted instance reclaims an
  expired claim, so no message is lost when a process dies between the claim and the delivery.
- **Push and pull sources.** A source declares `consumption: push` or `consumption: pull`, and the
  value is stored on the inbox row when the message arrives. The relay claims push rows only, so a
  pull source needs no topic, no route and no destination. `push` is the default.
  [`examples/pull`](examples/pull) publishes the claim, renewal, completion, retry and dead letter
  SQL of both databases, and the tests execute those files. For a pull row `processed` means the
  application finished the work; for a push row it means QueueBox forwarded the row into the
  outbox. See [docs/delivery-semantics.md](docs/delivery-semantics.md).
- **A claim fence that a clock cannot move.** Every terminal write of both tables needs the claim
  token that the claim returned and a lease that has not expired. The comparison happens inside
  SQL against the database clock, so no driver time zone can change an ownership decision. A
  worker renews the lease while it works, and losing ownership cancels the work.
- **Change data capture, optional and off by default.** `outbox.capture.mode` accepts
  `postgres-logical` or `sqlserver-cdc`. An embedded connector reads the database log and wakes
  delivery when an outbox row is inserted, which shortens the delay between the commit and the
  delivery. Nothing external is needed: no Kafka, no Kafka Connect, no Debezium Server. Capture
  never delivers anything, so delivery continues while capture is down or disabled. Exactly one
  process may own a capture identity, and recovery from lost or changed capture state is an
  explicit operator decision. See [docs/capture.md](docs/capture.md) and
  [`examples/cdc`](examples/cdc).
- **Retry with a recorded reason.** A failed delivery is rescheduled with a backoff. The outbox row
  carries the sanitised error in `last_error`, so an operator can see why the delivery failed.
- **Dead letter handling.** A message that exhausts its retries moves to the dead state.
  `docs/operations/dead-letter.md` documents how to list and requeue such a message.
- **Retention.** A background service deletes processed and dead rows in bounded batches, so the
  delete does not lock the table for a long time.
- **Database migrations at startup.** Flyway applies the bundled migration set for PostgreSQL or
  for SQL Server. `docs/development/migrations.md` holds the policy.
- **Custom table and column names.** A deployment can map every table and every column to an
  existing schema. QueueBox quotes each identifier and validates it.
- **Inbox authentication.** A source can require an HMAC signature over the timestamp and the body,
  a bearer credential, or a static header. Every credential comparison runs in constant time.
- **Request limits.** Each route caps the request body size and applies a per-source rate limit
  that answers 429 with `Retry-After`.
- **Outbound URL validation.** QueueBox validates every configured destination URL, follows no
  redirect, and rejects a dot segment in the path.
- **Credential masking.** A `Secret` type carries every credential. A log line, an error body, a
  metric and a configuration dump all show a masked value.
- **A `file:` credential reference.** A credential field can read its value from a file, which
  suits a Kubernetes secret mount.
- **Structured logging.** SLF4J and Logback replace every `println`. The mapped diagnostic context
  carries the message-scoped fields.
- **Correlation identifiers.** The inbox accepts or generates `X-Correlation-Id`, stores it, and
  the relay forwards it to the destination.
- **Health endpoints.** `/health/live` does no input or output. `/health/ready` reports the state
  of the database, the broker, and each background service.
- **Prometheus metrics.** Counters for the accepted, delivered, retried and dead messages, a queue
  depth gauge, and an information gauge that carries the build version.
- **A separate management port.** `server.managementPort` moves the health, metrics and admin
  endpoints to a second server, so they need not face the internet.
- **Admin endpoints.** The admin endpoints are disabled by default. When enabled they require
  authentication and clamp the timeout and the payload size.
- **Graceful shutdown.** The instance drains the in-flight work, stops the HTTP server, stops the
  services, then closes the resources, inside a bounded timeout.
- **A start that waits for the database.** The start retries the database connection with a
  backoff, so a container does not fail because the database is still coming up.
- **Startup validation.** QueueBox compiles every configured transform and validates the routing
  configuration at startup, so a broken configuration fails fast with a named error.
- **A JSONata transform pipeline.** A route can transform a message body before delivery.
- **Java 21 support.** The build and both container images target the Java 21 long term support
  release.
- **A software bill of materials.** The build produces a CycloneDX bill of materials, and the
  security workflow scans it. Both base images are pinned by digest.
- **Operator documentation.** `docs/operations/` holds a runbook, a security guide and a dead
  letter guide. `TESTING.md` documents the coverage gates.
- **Community documents.** `CONTRIBUTING.md`, `CODE_OF_CONDUCT.md`, `SECURITY.md`, this changelog,
  the issue templates, the pull request template, and `CODEOWNERS`.
- **Continuous integration.** A workflow builds the project, runs the tests against a matrix of
  database versions, runs the style checks, and scans the container image. A tagged release
  publishes a multi-architecture image to the GitHub container registry.
- **Code style enforcement.** ktlint and detekt run as part of `./gradlew check`.

### Fixed

- **A scheduled retry on SQL Server no longer waits for the reconciliation interval.** The two
  deadline columns do not share one clock: `scheduled_at` is written through the driver from the
  application clock, and `lease_expires_at` is written by `SYSUTCDATETIME()`. The wake query
  compared one against the other, which put the wake off by the offset of the application time
  zone on any host that does not run in UTC. Each deadline is now measured against its own clock.

### Breaking changes

- **The default `topic` of a RabbitMQ source is now `{{ source }}`.** The default was
  `{{ eventType }}`. A RabbitMQ source reads the event type from the AMQP header `x-event-type`
  only, and that header was documented nowhere. A publisher that did not set it produced an empty
  topic, and the relay marked every such message dead after the acknowledgement to the broker. The
  message was destroyed. The new default renders the source name, which every message carries, so
  no default can destroy a message. A RabbitMQ source can now also set `eventTypePath`, which
  reads the event type from the message body, like an HTTP source. QueueBox refuses the start when
  the topic template of a RabbitMQ source uses `{{ eventType }}` and neither `eventTypePath` nor
  `eventTypeFromHeader` is set. A deployment that relied on the old default must set
  `topic: "{{ eventType }}"` and one of those two fields.

- **The inbox accepts a new message with 202.** The `POST /inbox/<source>` route returned 200 for a
  message that it stored. It now returns 202 Accepted, because the message is stored but not yet
  forwarded. A duplicate message still returns 200. There is no compatibility flag. A client that
  tests for the exact code 200 must accept 202 as well.
  `docs/adr/0002-inbox-accept-returns-202.md` records the decision.

- **`retention.inbox.policy: COUNT` fails the startup.** The value was accepted and then did
  nothing: the service logged a warning and deleted no row, so the inbox table grew without bound
  while the startup looked clean. QueueBox now rejects the value at startup and names the two that
  work, `AGE` and `DISABLED`. A deployment that set `COUNT` was never getting the cleanup it asked
  for, so the loud failure reports a defect that already existed.

- **The V6 migration needs every old worker stopped first.** `V6__add_consumption_and_leases.sql`
  adds the consumption, claim token and lease columns, and `V7__capture_state.sql` adds the capture
  registry. Both are additive and rewrite no data. The old worker fences a claim on a timestamp and
  the new worker fences it on a token and a lease, and the two must never run at the same time,
  because an old worker can complete a row that a new worker owns. Stop every worker, apply both
  files, then start the new workers. Existing inbox rows migrate as `push`, which keeps the
  previous behaviour. A custom schema must add and map the new columns by hand. See
  [docs/development/migrations.md](docs/development/migrations.md).

- **`outbox.maxAttempts` now reaches the message.** The value was validated and never applied.
  Every message that QueueBox created took the schema default of 5, whatever the configuration
  said. QueueBox now stamps the configured value on every row it creates. A deployment that set a
  value other than 5 sees its retry ceiling change to the value it configured. The `max_attempts`
  column still wins, so an adopter can still override the ceiling for one message.

### Security

- The inbox HMAC check covers the timestamp and the body together, which blocks a replay of the
  signature against a different body.
- A failed HTTP delivery reads a bounded part of the error body, then redacts it, so a destination
  cannot push a credential into a log.
- The admin surface is off by default.

[Unreleased]: https://github.com/AlterNayte/queuebox/compare/v0.9.3...HEAD
[0.9.3]: https://github.com/AlterNayte/queuebox/compare/v0.9.2...v0.9.3
[0.9.2]: https://github.com/AlterNayte/queuebox/compare/v0.9.1...v0.9.2
[0.9.1]: https://github.com/AlterNayte/queuebox/compare/v0.9.0...v0.9.1
[0.9.0]: https://github.com/AlterNayte/queuebox/compare/v0.8.1...v0.9.0
[0.8.1]: https://github.com/AlterNayte/queuebox/compare/v0.8.0...v0.8.1
[0.8.0]: https://github.com/AlterNayte/queuebox/compare/v0.7.0...v0.8.0
[0.7.0]: https://github.com/AlterNayte/queuebox/compare/v0.6.0...v0.7.0
[0.6.0]: https://github.com/AlterNayte/queuebox/compare/v0.5.0...v0.6.0
[0.5.0]: https://github.com/AlterNayte/queuebox/compare/v0.4.1...v0.5.0
[0.4.1]: https://github.com/AlterNayte/queuebox/compare/v0.4.0...v0.4.1
[0.4.0]: https://github.com/AlterNayte/queuebox/compare/v0.3.2...v0.4.0
[0.3.2]: https://github.com/AlterNayte/queuebox/compare/v0.3.1...v0.3.2
[0.3.1]: https://github.com/AlterNayte/queuebox/compare/v0.3.0...v0.3.1
[0.3.0]: https://github.com/AlterNayte/queuebox/compare/v0.2.1...v0.3.0
[0.2.1]: https://github.com/AlterNayte/queuebox/compare/v0.2.0...v0.2.1
[0.2.0]: https://github.com/AlterNayte/queuebox/compare/v0.1.0...v0.2.0
[0.1.0]: https://github.com/AlterNayte/queuebox/releases/tag/v0.1.0
