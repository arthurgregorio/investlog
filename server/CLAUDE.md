# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Commands

```bash
./gradlew bootRun                                      # run the app
./gradlew build                                        # full build (compile + test)
./gradlew test                                         # run all tests
./gradlew test --tests "br.com.investlog.server.wallets.WalletControllerTest"  # single test class
./gradlew jooqCodegen                                  # regenerate jOOQ sources from the Liquibase schema
./gradlew koverXmlReport                               # run the tests and write build/reports/kover/report.xml
./gradlew koverHtmlReport                              # run the tests and write build/reports/kover/html
./gradlew koverVerify                                  # run the tests and fail if coverage is under a floor
```

`spring-boot-docker-compose` is a `developmentOnly` dependency wired to `compose.yaml`, so
`bootRun` automatically starts the local Postgres container (`investlog-postgres`, db/user/pass
`sa_investlog`, see `compose.yaml`) — no manual `docker compose up` needed for local dev.

`jooqCodegen` (and therefore `build`/`bootRun`/`test`, which depend on it via
`compileKotlin`) requires Docker running locally: it starts a throwaway `postgres:18-alpine`
Testcontainer, applies `db/changelog/db.changelog-master.xml` to it via Liquibase, generates
jOOQ Kotlin sources from it, then tears the container down.

## Coding Conventions

**No abbreviated names** — use full descriptive names everywhere: variables, parameters, jOOQ
table aliases, and loop iterators. Examples of what to avoid and what to use instead:

| Avoid | Use instead |
|-------|------------|
| `val w = WALLETS.as("w")` | `val wallets = WALLETS.as("wallets")` |
| `val sh = STOCK_HOLDINGS.as("sh")` | `val stockHoldings = STOCK_HOLDINGS.as("stock_holdings")` |
| `val fh = FUND_HOLDINGS.as("fh")` | `val fundHoldings = FUND_HOLDINGS.as("fund_holdings")` |
| `qty`, `pct`, `amt`, `cnt` | `quantity`, `percentage`, `amount`, `count` |
| `for (h in holdings)` | `for (holding in holdings)` |
| `baseCurrency` shorthand `base` | always `baseCurrency` |

This applies to both the Kotlin variable name **and** the SQL alias string passed to `.as()`.

**Constructor parameters never carry an inline annotation** — `@Value(...)` (or any other
annotation) goes on its own line above the `private val`/`val`. Function-signature parameters
(not constructors) may keep the annotation inline, e.g. `fun foo(@PathVariable id: UUID)`.

**`@Value` uses Kotlin's `$$` multi-dollar interpolation prefix**, not the old `"\${...}"`
escape: `@Value($$"${investlog.brapi.token:}")`.

**REST controllers always return `ResponseEntity<T>`, never `@ResponseStatus`** — use
`ResponseEntity.ok(...)`, `.status(HttpStatus.CREATED).body(...)`, or `.noContent().build()`
(typed `ResponseEntity<Void>` for delete/no-body responses).

**`@RequestParam`/`@PathVariable` for a value with a fixed set of options is typed as the enum
itself, never `String`** — e.g. `HoldingsOverviewController.findAll`'s `kind: WalletKind?`. Spring
converts the raw query/path string to the enum automatically (matching the constant name), so an
invalid value 400s before the handler method even runs, with no manual validation needed. This
also matches what the client already sends — the frontend posts the enum's own text value, so no
translation step is needed on either side.

**Not every feature needs a `@Service`.** If a controller method would do nothing but call a
repository method and return its result unchanged, skip the service and have the controller call
the repository directly (see `HoldingsOverviewController`/`OverviewController`). Only add a
`@Service` when there's actual work to do between the repository and the response: transforming
the repository's result before it goes to the controller, or real business logic (validation
beyond `@Valid`, multi-step orchestration, side effects, calling other services). A service that
just delegates one-to-one to a repository is a pass-through layer that adds nothing.

**Every `@Service` class carries `@Transactional(readOnly = true)`**; each write method adds its
own explicit `@Transactional`. `StockPriceSyncService` is the reference example.

**`KotlinLogging` instances are named `logger`, not `log`**: `private val logger =
KotlinLogging.logger {}`.

**Class layout follows the official Kotlin conventions, with the companion object last.** Members
go in this order: properties and `init` blocks, then secondary constructors, then methods, then the
`companion object`. A nested type sits next to the code that uses it. No linter enforces this, so
it is checked in review.

See the root `CLAUDE.md` for the repo-wide comment convention and branch-naming rule — both
apply here too.

## Migrations

**Never edit an existing Liquibase changelog file** under
`src/main/resources/db/changelog/changes/**`, even to add "just one more changeset" to a
recent-looking file. Liquibase tracks applied changesets by id+author+checksum in
`database_changelog`; editing one that already ran breaks startup (checksum mismatch) or
silently skips the new SQL. Always create a new file under
`db/changelog/changes/<year>/<month>/<DD-HHMM>-<description>.xml` and add an `<include>` for
it in `db.changelog-master.xml`.

## Architecture

`Application.kt` is the `@SpringBootApplication` bootstrap. Every feature package uses the same flat
layout — `rest/<Controller>.kt` plus `rest/payloads/`, `services/` and `repositories/`, with no
`domain/` layer and no `rest/controllers/` subfolder.

Each package's detail lives in the `CLAUDE.md` named in its row, under `src/main/kotlin/br/com/investlog/server/`, and loads only when Claude reads or edits a file there. Outside that tree, `templates/mail` is covered by `mail/CLAUDE.md`, `templates/reports` by `investmentreport/CLAUDE.md`, and the proxy settings in `application-*.yaml` by `auth/CLAUDE.md`.

| Package | What it owns |
|---|---|
| `shared/security` | Current-user resolution, `system.users`, admin bootstrap → `shared/CLAUDE.md` |
| `shared/utils` | `pagedModelOf(...)`, the one place jOOQ pages become `PagedModel<T>`, and `String.sanitizedForLog()` → `shared/CLAUDE.md` |
| `shared/validation` | `@BoundedAmount` and `@BoundedUnitValue`, the limits every `BigDecimal` request field carries → `shared/CLAUDE.md` |
| `shared/exceptions` | Domain exceptions, each mapped to a `ProblemDetail` → `shared/CLAUDE.md` |
| `shared/http/brapi` | `StocksClient`, the reusable brapi.dev client → `stockpricesync/CLAUDE.md` |
| `config` | Web/security/scheduling/caching config and `GlobalExceptionHandler` → `config/CLAUDE.md` |
| `auth` | Login, register, password recovery, TOTP, trusted devices, Google OAuth → `auth/CLAUDE.md` |
| `usersadmin` | Admin-only user management under `/users` → `usersadmin/CLAUDE.md` |
| `profile` | The current user's own profile and password → `profile/CLAUDE.md` |
| `wallets` | Wallet CRUD → `wallets/CLAUDE.md` |
| `stockholdings`, `cryptoholdings`, `fundholdings` | The three holding kinds — see **Holdings** |
| `holdingsoverview` | `GET /holdings`, the paginated cross-kind view → `holdingsoverview/CLAUDE.md` |
| `holdingledger` | `GET …/ledger` under each holding kind, one holding's history → `holdingledger/CLAUDE.md`, read it before adding a source of events |
| `results` | Withdrawals, `finances.results`, and the average-cost exit math → `results/CLAUDE.md` |
| `stockincome` | Dividends, JCP and FII distributions on stock holdings, `finances.stock_income` → `stockincome/CLAUDE.md` |
| `walletmoves` | Relocating holdings between wallets and `finances.wallet_moves` → `walletmoves/CLAUDE.md` |
| `reinvestments` | Exiting one holding into another and `finances.reinvestments` → `reinvestments/CLAUDE.md` |
| `walletdetail` | `GET /wallets/{id}/detail`, the per-wallet dashboard payload → `walletdetail/CLAUDE.md` |
| `walletledger` | `GET /wallets/{id}/ledger`, every event that touched a wallet → `walletledger/CLAUDE.md` |
| `cash` | Each wallet's cash, transfers between wallets, withdrawals to the bank and the reconciliation list → `cash/CLAUDE.md`, read it before any write that spends, moves or removes cash |
| `investmentreport` | `GET /holdings/report/pdf`, the consolidated investment report as a PDF → `investmentreport/CLAUDE.md` |
| `strategies` | Investment strategies, their classes and targets, and each holding's class → `strategies/CLAUDE.md` |
| `overview` | Portfolio summary, the month-filled capital and result series, and the current month's summary → `overview/CLAUDE.md` |
| `walletsnapshots` | The nightly wallet and holding snapshots behind every chart, delta and month summary → `walletsnapshots/CLAUDE.md` |
| `mail` | SMTP settings, the encrypted SMTP password and sending → `mail/CLAUDE.md`, read it before sending a new email |
| `notifications` | Notification preferences, the periodic and month-end reports, the frozen-holding alert and the fund maturity reminder → `notifications/CLAUDE.md` |
| `stockpricesync`, `cryptopricesync`, `usdpricesync` | Scheduled price refresh → the `CLAUDE.md` in each |
| `typelists`, `currencyrates`, `configurations` | Reference data and runtime feature toggles → the `CLAUDE.md` in each |

## Rules every feature follows

- **Admin-only endpoints carry `@RequiresActiveAdministrator`, never a bare `@PreAuthorize("hasAuthority('ROLE_ADMIN')")`.** Put it on any new admin controller or method. The `ROLE_ADMIN` URL matchers in `SecurityConfiguration` are only defence in depth: path-segment versioning routes `1`, `V1` and `v1.0` to the same controllers as `v1`, and the matchers only know `v1`. A denial reaches the filter chain's 403 only because `GlobalExceptionHandler` rethrows `AccessDeniedException`; without that handler its catch-all would answer 500.
- **When adding any new authorization-relevant, mutable attribute to `CurrentUser` (Phase 4's Google-linked accounts included), route the live check through `CurrentUserProvider`, not just the filter chain — the filter chain alone will always be one login stale.**
- **A password change or an administrator reset ends every other open session.** `system.users.credentials_version` is incremented by `UserRepository.updatePasswordHash` and `UsersAdminRepository.updatePasswordHash`; the session principal carries the value it was issued with, and `getCurrentUser()` rejects it with the same 401 once the live row's value differs. Any new code path that replaces a credential must go through those two repository methods (or bump the column itself).
- **`establishSession` is the only session-issuing code path** — every login flow (password, TOTP verify, and Phase 4's Google callback) must funnel through it rather than open-coding a second way to mint a session, or a gate implemented in one path silently won't apply to another. The same goes for password checks: every path that takes a password goes through `verifyActiveCredentials`, which rejects a `BLOCKED` account only after the password matched.
- **Demo mode is enforced server-side, not just in the UI** (issue #612's fix). On the shared-admin demo every visitor is the admin, so the client's disabled toggles and buttons protect nothing on their own. A write that demo mode forbids calls `DemoModeGuard.assertNotDemoMode()`.
- **The raw token and its link are never logged.** Spring logs parsed request bodies and published events through `toString()`, so `RecoverPasswordRequest` and `MailMessage` override it to leave out the token, the password and the template variables. Keep those overrides, and never add the link to a log line.
- **Every `BigDecimal` in a request body is bounded twice** (issue #632). `BoundedBigDecimalDeserializer`, registered by `JacksonConfiguration`, rejects any number whose precision or absolute scale exceeds 64 with a 400 at parse time, because Jackson's `maxNumberLength` caps the text length and not the exponent, so `1E50000000` would otherwise reach `setScale`/`add` inside a `@Transactional` method. Each `BigDecimal` payload field also carries `@BoundedAmount` (`@Digits(15, 8)`: amounts, fees, taxes, values, fee rates, percentages) or `@BoundedUnitValue` (`@Digits(15, 18)`: quantities, unit prices, exchange rates), both in `shared/validation`. A new `BigDecimal` request field gets one of the two; `BoundedDecimalRequestBodyTest` lists the fields.
- Jackson 3 (Spring Boot 4): inject `tools.jackson.databind.json.JsonMapper`, not
  `tools.jackson.databind.ObjectMapper` — Spring auto-configures a `JsonMapper` bean as the
  concrete JSON mapper; `ObjectMapper` is now a more generic base type not meant for direct
  injection. Needed anywhere you serialize a response body by hand outside the normal
  controller/`ProblemDetail` pipeline (e.g. `SecurityConfiguration`'s `AccessDeniedHandler`).
- **The withdrawn totals are subtracted in `holdings_overview` through scalar correlated subqueries, never a join.** Joining `finances.results` to a branch that already aggregates lots multiplies the `SUM` by the number of result rows, silently inflating quantity and cost basis on any holding exited more than once. Adding a second such aggregate later must follow the same rule.
- A list with a pager keeps `PagedModel`. A list loaded while scrolling returns a Spring `Slice` (`SliceImpl`) instead: it reads `size + 1` rows, runs no count query and tells the client only whether there is a next page (`content`, `number`, `last`).
- **Every price-source client has explicit timeouts, and the scheduler has more than one thread** (issue #622). → `config/CLAUDE.md`

## Holdings

`stockholdings`, `cryptoholdings`, `fundholdings` — the three holding kinds, each nested under
`/private/v1/wallets/{walletId}/{stock|crypto|fund}-holdings` with the same CRUD shape plus a
child collection: `lots` for stocks and crypto, `contributions` for funds. They are separate
packages rather than one generic holdings package because the three kinds differ in their child
entity and in which fields are price-synced.

### Frozen holdings

`frozen` on `stock_holdings`, `crypto_holdings` and `fund_holdings` (issue #236) is a buy-side flag: it blocks a new position and nothing else. It is toggled through the holding's existing `PATCH`, and `holdings_overview` and `holdings_report_rows` both expose it (`bool_or(frozen)` on the report view, so a merged row reads as frozen when any part is). `GET /holdings` and `GET /holdings/report` take an optional `hideFrozen` flag (#416) that drops frozen rows, totals included.

The check lives in the three holding services, in `addLot` / `addContribution` through each repository's `isFrozen`, and in `ReinvestmentService.validate` for the destination. All of them throw `FrozenHoldingException`, which `GlobalExceptionHandler` maps to 409. Editing, repricing, deleting, removing a lot, withdrawals and wallet moves stay allowed, and creating a brand-new holding for an already-frozen ticker is deliberately not blocked.

### Fund maturity

`fund_holdings.maturity_date` (issue #675) is optional for every fund and accepts past dates. It is set through the create request and changed or cleared through `PUT /wallets/{walletId}/fund-holdings/{holdingId}/maturity-date`, because the holding `PATCH` treats `null` as "keep". `holdings_overview`, `holdings_report_rows` and `holdings_valued` expose it, null for stocks and crypto. Every payload that lists a holding carries it with `daysToMaturity`, negative once the date has passed, which `MaturityCalendar` counts from today in `America/Sao_Paulo` so the client never compares dates.

**Two funds with the same name and type but different maturities are different assets, and null equals null.** Wallet moves (`findMatchingActiveHolding`), the `GROUP BY` of `holdings_report_rows` and the PDF's merge key all compare the date. Maturity changes nothing else: an overdue fund stays active and accepts every operation.

## Stack

- Kotlin 2.4.10 / Spring Boot 4.1.1, JVM 25 toolchain. Root package: `br.com.investlog.server`.
- Web: `spring-boot-starter-webmvc` (servlet MVC, not WebFlux).
- Persistence: PostgreSQL via `spring-boot-starter-jooq` + `spring-boot-starter-liquibase`.
- The schema, jOOQ codegen and the other libraries are described in `src/main/kotlin/br/com/investlog/server/config/CLAUDE.md`.

## Testing

- JUnit 5 (`useJUnitPlatform()`, `maxParallelForks = 4`) + `kotlin-test-junit5`. Forks are capped
  (rather than using all available processors) to avoid Docker/Testcontainers connection-pool
  contention when many forks start a Postgres container at once.
- The test harness (Testcontainers, the auto-authenticated admin session) is described in `src/test/kotlin/br/com/investlog/server/CLAUDE.md`.

### Coverage

Kover (`org.jetbrains.kotlinx.kover`) measures the suite and `koverVerify` enforces floors on it. CI's `Run server tests` step runs `./gradlew koverXmlReport koverVerify` instead of `test`, because both tasks run the suite themselves, so a coverage drop fails the build.

**Enforced floors** (`kover.reports.verify` in `build.gradle.kts`): LINE 98, INSTRUCTION 97, BRANCH 80. Kover 0.9.9 can only bound those three units, so METHOD (99% when the floors were last raised) is reported in the XML and HTML reports but not enforced.

**The floors only ever go up.** A PR may raise a number, never lower one; lowering a floor is what a coverage regression looks like in a diff. The floors sit at what the suite achieves, so a feature PR that adds a meaningful amount of untested production code goes red: ship the tests with the feature.

## Packaging

`bootJar` is configured with layered jars (`dependencies`, `spring-boot-loader`,
`snapshot-dependencies`, `application`), output as `server.jar`. `bootBuildImage` targets
JVM 25, builds on BellSoft's Alpaquita Linux builder (`bellsoft/buildpacks.builder:musl`) for a
smaller musl-based image, and produces `investlog/server:v<version>`.
