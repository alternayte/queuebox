# STATUS.md open items

## What it does
QueueBox masks every OAuth2 `extraParams` value in any printed configuration. The Go, TypeScript
and C# client sanitizers mask a SQL Server JDBC password that holds a space or a semicolon. The
README coverage badge shows the measured line coverage of the Kotlin service. `CODE_OF_CONDUCT.md`
names an address that receives conduct reports. `docs/build/STATUS.md` records item 2 and
maintainer questions 1 and 4 as closed.

## Decisions
- `DestinationAuthConfig.OAuth2.extraParams` becomes `Map<String, Secret>` — the project has one
  rule for credentials, and a key-name list misses fields such as `client_assertion`.
- The YAML form and the `QUEUEBOX_DESTINATIONS_<NAME>_AUTH_EXTRAPARAMS_<KEY>` variables do not
  change — `Secret` reads a plain string, so no deployment needs an edit.
- Each `extraParams` value accepts a `file:` reference — `Secret.of` already resolves it, so a
  mounted Kubernetes secret can supply a `client_assertion`.
- `OAuth2TokenManager` calls `reveal()` on each value when it builds the token request — that is
  the one place the value must leave the mask.
- The configuration reference and the authentication guide state that each value is a secret and
  accepts `file:` — a reader must know that the values do not print.
- Each client sanitizer masks a `;password=` property (also `pwd`, `secret`, `token`) up to the
  next `;`, or the whole `{...}` value with `}}` as an escaped brace — the server mask does the
  same since PR #123.
- `clients/redaction-corpus.json` carries the spaced and the braced case — the three clients must
  agree, and the corpus is how they prove it.
- `scripts/coverage-badge.sh` writes the coverage badge from the aggregated JaCoCo CSV, run on
  `main` after `jacocoAggregatedReport` — no outside service can fail CI or freeze the badge, and
  the badge actions on the marketplace report instruction coverage, not line coverage.
- The badge shows line coverage of the aggregated report — CI already gates on that report.
- CI pushes the SVG to a `badges` branch, and the README links the raw file there — a badge commit
  on `main` would trigger CI again.
- Only the `ci` workflow on a push to `main` writes the badge — a pull request must not change it.
- `CODE_OF_CONDUCT.md` names `queuebox.prodigy127@passmail.net` — the maintainer created the alias
  for conduct reports, so the personal address stays private.

## Out
- Coverage figures for the Go, TypeScript and C# clients.
- A hosted coverage service.
- Masking `scope` or any other OAuth2 field.
- Client releases. The maintainer decides when the client fixes ship.

## How I know it works
- `toString()` of an `OAuth2` config with `extraParams = mapOf("audience" to "api")` contains
  `Secret(***)` and not `api`.
- A destination configured with `extraParams.audience: api` sends `audience=api` in the token
  request body.
- `extraParams.client_assertion: file:/run/secrets/assertion` sends the file content without the
  trailing newline.
- Each client sanitizer turns `;password=my secret;encrypt=true` into `;password=***;encrypt=true`,
  and `;password={a;b}}c};encrypt=true` into `;password=***;encrypt=true`.
- After a push to `main`, the `badges` branch holds a new `jacoco.svg`, and the README badge shows
  the same percentage as `build/reports/jacoco/aggregated`.
- A pull request run does not change the `badges` branch.
- `CODE_OF_CONDUCT.md` contains no `noreply` address.
- `STATUS.md` marks item 2 and maintainer questions 1 and 4 as closed.
