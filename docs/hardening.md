# Hardening review

In September 2026 a review read the whole repository at commit `448944e`: every main source file,
every build file, `README.md`, `TESTING.md`, the `Dockerfile` and both Compose files. It recorded
85 findings, F-001 to F-085, in six groups: behaviour that the documents promised and the
application did not perform (F-001 to F-012), durability and correctness of the message path
(F-013 to F-033), security (F-034 to F-045), observability and operations (F-046 to F-057), open
source governance (F-058 to F-071), and documentation (F-072 to F-085).

Each finding closed only on evidence. The table names the test in this repository that proves each
fix, and CI runs those tests. A few findings concern a file, a workflow or the build, which no unit
test can hold; for those the last column names the CI job, the build task or the file instead.
84 findings are closed, and one is deferred with a target version.

| ID | Finding | Status | Proof |
|----|---------|--------|-------|
| F-001 | The inbox claim took no row locks, so two replicas processed the same message | closed | `InboxRepositoryConcurrencyTest`, `SqlServerInboxRepositoryConcurrencyTest` |
| F-002 | No inbox relay existed, so stored messages were never processed | closed | `InboxRelayTest`, `E2EInboxRelayTest` |
| F-003 | The RabbitMQ publisher was never registered, so its messages were dead-lettered | closed | `PublisherRegistrationTest`, `E2EOutboxFlowTest` |
| F-004 | Route routing keys were computed and then discarded | closed | `RabbitPublisherRoutingKeyTest`, `OutboxPollerTest` |
| F-005 | The documented routing key template syntax did not match the implementation | closed | `RoutingKeyTemplateContractTest` |
| F-006 | A message stuck in `processing` was never recovered | closed | `ReclaimStaleTest`, `SqlServerReclaimStaleTest`, `E2ECrashRecoveryTest` |
| F-007 | Inbox age retention deleted nothing | closed | `RetentionBatchingTest` |
| F-008 | Retention batching was not batched | closed | `RetentionBatchingTest` |
| F-009 | The outbox claim had no ordering and no `SKIP LOCKED` | closed | `OutboxRepositoryConcurrencyTest`, `SqlServerOutboxRepositoryConcurrencyTest` |
| F-010 | The transform cache mutated its own map inside `computeIfAbsent` | closed | `TransformEngineCacheTest` |
| F-011 | Table names were interpolated into SQL without validation | closed | `ConfigValidatorTest`, `CustomTableNameTest` |
| F-012 | The README declared MIT and no LICENSE file existed | closed | `ReadmeStructureTest` (the README link to [LICENSE](../LICENSE) resolves) |
| F-013 | One failure aborted the rest of the batch | closed | `OutboxPollerTest` |
| F-014 | Messages were processed strictly one after another | closed | `OutboxPollerTest` |
| F-015 | The pending count query ran on every poll | closed | `OutboxPollerTest` |
| F-016 | Publish errors were discarded, and the outbox had no error column | closed | `ErrorSanitizerTest`, `E2EOutboxFlowTest` |
| F-017 | Two methods incremented `attempt` | closed | `OutboxRepositoryTest`, `E2EOutboxFlowTest` |
| F-018 | Several coroutines acknowledged on one AMQP channel | closed | `RabbitConsumerConcurrencyTest` |
| F-019 | The consumer stop cancelled work before its acknowledgement | closed | `RabbitConsumerConcurrencyTest` |
| F-020 | Each published message opened a channel and declared the exchange again | closed | `RabbitPublisherThroughputTest` |
| F-021 | Publisher confirms are awaited one message at a time, with no measured throughput | closed | `RabbitPublisherThroughputTest` |
| F-022 | The `mandatory` flag was set with no return listener | closed | `RabbitPublisherIntegrationTest` |
| F-023 | No request body size limit | closed | `BodySizeLimitTest`, `InboxRoutesTest` |
| F-024 | No rate limit on the inbox | closed | `InboxRoutesTest` |
| F-025 | The payload was serialised again for each extraction | closed | `IdempotencyExtractorTest` |
| F-026 | Topic regular expressions were recompiled per message, unanchored and unvalidated | closed | `MessageRouterTest` |
| F-027 | The retention shutdown blocked for the cleanup interval | closed | `RetentionServiceTest` |
| F-028 | The poller shutdown wait was unbounded | closed | `OutboxPollerTest` |
| F-029 | The HTTP server was never stopped on shutdown | closed | `ShutdownSequenceTest`, `E2EShutdownTest` |
| F-030 | Migrations existed and nothing applied them | closed | `PostgresMigratorTest`, `SqlServerMigratorTest`, `MigrationGuardTest` |
| F-031 | Migration numbering differed between PostgreSQL and SQL Server | closed | `MigrationParityTest` |
| F-032 | PostgreSQL identifiers were not quoted | closed | `CustomTableNameTest`, `SqlServerCustomColumnTest` |
| F-033 | The retention age column differed per table and was undocumented | closed | `RetentionSemanticsTest` |
| F-034 | The admin transform endpoint needed no authentication | closed | `AdminGuardTest`, `AdminRoutesTest` |
| F-035 | The HMAC replay protection did not sign the timestamp | closed | `InboxAuthValidatorTest` |
| F-036 | A bearer token was accepted without the scheme | closed | `InboxAuthValidatorTest` |
| F-037 | `secureCompare` was not the recommended constant-time primitive | closed | `InboxAuthValidatorTest` |
| F-038 | Configuration data classes printed secrets in `toString` | closed | `SecretTest`, `ConfigSecretTest` |
| F-039 | Error response bodies were captured without a bound | closed | `HttpPublisherTest` |
| F-040 | Destination URLs were not validated | closed | `ConfigValidatorTest`, `HttpPublisherTest` |
| F-041 | No TLS guidance | closed | No test. The "Transport security" section of [the security page](../site/src/content/docs/operations/security.mdx) |
| F-042 | The image ran a JRE with no long-term support | closed | No test. The [Dockerfile](../Dockerfile) pins Java 21, and the `docker` job of `ci.yml` builds it |
| F-043 | No dependency scanning and no bill of materials | closed | No test. `security.yml` builds and scans the bill of materials, and `release.yml` attaches it to each release |
| F-044 | The image was not scanned and its base images were not pinned | closed | No test. The [Dockerfile](../Dockerfile) pins both base images by digest, and `security.yml` scans the built image |
| F-045 | No way to read a secret from a secret manager | closed | `ConfigSecretTest`, `SecretTest` |
| F-046 | No logging framework; `println` throughout | closed | `LoggingTest`, `LogContextTest` |
| F-047 | No correlation identifier | closed | `E2ECorrelationTest`, `InboxRoutesTest` |
| F-048 | No tracing | deferred | Target version 1.1, stated in the [README](../README.md#roadmap) roadmap. `ReadmeStructureTest` requires the target |
| F-049 | Liveness and readiness were not separated | closed | `HealthRoutesTest` |
| F-050 | Health ignored the broker and the background workers | closed | `HealthManagerTest` |
| F-051 | Metrics were served on the public port | closed | `ManagementPortTest` |
| F-052 | Metric gaps | closed | `QueueBoxMetricsTest`, `MetricsRoutesTest` |
| F-053 | The version tag of a metric was hard coded | closed | `QueueBoxMetricsTest` |
| F-054 | No operations runbook | closed | `RunbookSqlTest` |
| F-055 | No way to inspect or replay a dead letter | closed | `E2EDeadLetterReplayTest` |
| F-056 | No startup retry for the database | closed | `DatabaseStartupTest`, `E2EStartupTest` |
| F-057 | Transform expressions were not validated at startup | closed | `StartupValidatorTest` |
| F-058 | Missing LICENSE, the same defect as F-012 | closed | `ReadmeStructureTest` (the README link to [LICENSE](../LICENSE) resolves) |
| F-059 | No continuous integration | closed | No test. `ci.yml` runs on every pull request |
| F-060 | No SECURITY.md | closed | No test. [SECURITY.md](../SECURITY.md) |
| F-061 | No contributing guide, code of conduct, code owners or templates | closed | No test. [CONTRIBUTING.md](../CONTRIBUTING.md), [CODE_OF_CONDUCT.md](../CODE_OF_CONDUCT.md), `.github/CODEOWNERS`, and the issue and pull request templates |
| F-062 | The build needed Java 23 while the README said Java 21 | closed | No test. The `build` job of `ci.yml` builds on Java 21 |
| F-063 | No version and no published artifact | closed | No test. `release.yml` publishes the image for two architectures on each tag |
| F-064 | No changelog and no release process | closed | No test. [CHANGELOG.md](../CHANGELOG.md) and `release.yml` |
| F-065 | Agent tooling directories (`.taskmaster`, `.cursor`, `.claude`, `.mcp.json`) were committed | closed | No test. `git ls-files` lists none of them |
| F-066 | No lint or format enforcement | closed | The `lint` job of `ci.yml` runs `./gradlew ktlintCheck detekt` |
| F-067 | Dependency versions were declared outside the version catalog | closed | No test. Every version is in `gradle/libs.versions.toml` |
| F-068 | No dependency locking | closed | Gradle verifies every artifact against `gradle/verification-metadata.xml` on each build |
| F-069 | The coverage gates were too low | closed | `./gradlew check` runs `jacocoAggregatedVerification` and the per-module rule |
| F-070 | Coverage exclusions hid real code | closed | No test. [TESTING.md](../TESTING.md) names each excluded class and its reason |
| F-071 | Template `Main.kt` files and an unused `utils` module were committed | closed | No test. The files are deleted |
| F-072 | `docs/` was empty and the README carried everything | closed | `ReadmeStructureTest` |
| F-073 | `.env.example` described AI provider keys, not QueueBox settings | closed | `ComposeEnvExampleTest`, `EnvVariableNamingTest` |
| F-074 | Compose set variables that the application ignored | closed | `ComposeEnvExampleTest`, and the `compose` job of `ci.yml` |
| F-075 | The manual setup instructions did not work | closed | The `manual-setup` job of `ci.yml` |
| F-076 | The configuration lived inside the jar | closed | `ExternalConfigFileTest` |
| F-077 | The documented states and column widths were wrong | closed | `DocumentedStateSetTest`, `DocumentedExamplesTest` |
| F-078 | The inbox response codes were undocumented and non-standard | closed | `InboxRoutesTest`, `E2EInboxFlowTest` |
| F-079 | The metrics table was incomplete | closed | `MetricsDocTest` |
| F-080 | No architecture documentation | closed | `DatabaseProviderFactoryTest`, and the page [How QueueBox works](../site/src/content/docs/concepts/how-queuebox-works.mdx) |
| F-081 | No runnable examples | closed | The `examples` job of `ci.yml` runs the smoke test of each example |
| F-082 | The roadmap made unqualified promises | closed | `ReadmeStructureTest` |
| F-083 | No badges and no support statement | closed | No test. The badges and the Support section of the [README](../README.md) |
| F-084 | The integration contract for the outbox insert was not documented | closed | `IntegrationDocSqlTest` |
| F-085 | The delivery guarantees were never stated | closed | `GuaranteesTest` |
