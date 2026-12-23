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
own explicit `@Transactional`. `StockPriceSyncService` is the reference example. Gotcha: a class
that extends a Spring base type with its own protected `logger`/`log` field (e.g.
`ResponseEntityExceptionHandler`) will have that member shadow a file-level `KotlinLogging`
property of the same name — calls silently resolve to the wrong overload and fail with a
confusing `Argument type mismatch: () -> String vs Throwable!` compile error. Fully qualify the
file-level property at the call site (e.g. `br.com.investlog.server.config.logger.error(ex) { }`)
when this happens.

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

| Package | What it owns |
|---|---|
| `shared/security` | Current-user resolution, `system.users`, admin bootstrap — see **Authentication & Authorization** |
| `shared/utils` | `pagedModelOf(...)`, the one place jOOQ pages become `PagedModel<T>`, and `String.sanitizedForLog()` |
| `shared/validation` | `@BoundedAmount` and `@BoundedUnitValue`, the limits every `BigDecimal` request field carries |
| `shared/exceptions` | Domain exceptions, each mapped to a `ProblemDetail` |
| `shared/http/brapi` | `StocksClient`, the reusable brapi.dev client |
| `config` | Web/security/scheduling/caching config and `GlobalExceptionHandler` |
| `auth` | Login, register, password recovery, TOTP, trusted devices, Google OAuth |
| `usersadmin` | Admin-only user management under `/users` |
| `profile` | The current user's own profile and password |
| `wallets` | Wallet CRUD |
| `stockholdings`, `cryptoholdings`, `fundholdings` | The three holding kinds — see **Holdings** |
| `holdingsoverview` | `GET /holdings`, the paginated cross-kind view |
| `holdingledger` | `GET …/ledger` under each holding kind, one holding's history — see **Holding ledger** |
| `results` | Withdrawals, `finances.results`, and the average-cost exit math — see **Results and withdrawals** |
| `stockincome` | Dividends, JCP and FII distributions on stock holdings, `finances.stock_income` — see **Stock income** |
| `walletmoves` | Relocating holdings between wallets and `finances.wallet_moves` — see **Wallet moves** |
| `reinvestments` | Exiting one holding into another and `finances.reinvestments` — see **Reinvestments** |
| `walletdetail` | `GET /wallets/{id}/detail`, the per-wallet dashboard payload — see **Wallet detail** |
| `walletledger` | `GET /wallets/{id}/ledger`, every event that touched a wallet — see **Wallet ledger** |
| `cash` | Each wallet's cash, transfers between wallets, withdrawals to the bank and the reconciliation list — see **Wallet cash** |
| `investmentreport` | `GET /holdings/report/pdf`, the consolidated investment report as a PDF — see **Investment report PDF** |
| `strategies` | Investment strategies, their classes and targets, and each holding's class — see **Strategies** |
| `overview` | Portfolio summary, the month-filled capital and result series, and the current month's summary |
| `walletsnapshots` | The nightly wallet and holding snapshots behind every chart, delta and month summary |
| `mail` | SMTP settings, the encrypted SMTP password and sending — see **Email and notifications** |
| `notifications` | Notification preferences, the periodic and month-end reports, the frozen-holding alert and the fund maturity reminder — see **Email and notifications** |
| `stockpricesync`, `cryptopricesync`, `usdpricesync` | Scheduled price refresh — see **Price sync** |
| `typelists`, `currencyrates`, `configurations` | Reference data and runtime feature toggles |

In detail:

- `shared/security` — cross-cutting current-user resolution: `CurrentUser` (domain model, with a
  nested `CurrentUser.Status` enum — `PENDING`/`APPROVED`/`BLOCKED`), `UserRole`, `AuthProvider`,
  `UserRepository` (queries/updates `system.users` via the generated jOOQ `USERS` table),
  `AdminBootstrapRunner` (seeds the admin account from `ADMIN_DEFAULT_PASSWORD` on first boot),
  and `CurrentUserProvider`/`SecurityContextCurrentUserProvider` — see **Authentication &
  Authorization** below, this is more load-bearing than it looks.
- `auth` — `POST /auth/login`, `POST /auth/register`, `GET /auth/session`, `POST /auth/logout`,
  `POST /auth/totp/enroll`, `POST /auth/totp/verify`, `POST /auth/forgot-password`,
  `POST /auth/recover-password`. `AuthService` owns session establishment
  (the *only* code path that issues a session — see below); `TotpService` wraps
  `dev.samstevens.totp` (QR generation, code verification). `LoginResult` (sealed interface:
  `Authenticated`/`EnrollmentRequired`) is `auth`'s own return type, kept in its own file rather
  than co-located in `AuthService.kt` — one type per file, even for small/tightly-coupled types.
- `usersadmin` — admin-only user management: `GET /users` (paginated), `PATCH
  /users/{id}/approve|block|unblock|role|totp-reset|password`, `DELETE /users/{id}`. The controller
  carries `@RequiresActiveAdministrator`. `block`/`changeRole`/`delete`/`resetPassword` all guard
  against the caller targeting their own account (`SelfActionNotAllowedException`, 400) to
  prevent a self-lockout; `approve`, `unblock`, and `resetTotp` don't need the guard since
  self-targeting them can't lock anyone out. `approve` only moves `PENDING` → `APPROVED` (anything
  else is `InvalidUserStatusTransitionException`, 409, like `block`/`unblock`) and emails the user
  the "Conta aprovada" message through `AccountMailNotifier`; `unblock` sends nothing. The same
  notifier emails every approved admin except `AdminAccount.EMAIL`, one message each, when
  `AuthService` creates a `PENDING` account (local registration or first Google sign-in) (issue
  #538). Each message carries its recipient's accent color (the administrator's for the pending-approval one, the approved user's for the approved one), which the templates read as `theme.brand`; the status pills keep their fixed green and amber. Every operation, reads included, starts
  with `requireApprovedCaller()`, the live `CurrentUserProvider` check, because the route's
  `ROLE_ADMIN` gate is cached at login and would otherwise let a blocked admin's open session
  unblock itself (issue #489).
- `shared/utils` — `pagedModelOf(content, pageable, total)`, the single place jOOQ page
  results become `org.springframework.data.web.PagedModel<T>` for collection endpoints.
  A list with a pager keeps `PagedModel`. A list loaded while scrolling returns a Spring `Slice`
  (`SliceImpl`) instead: it reads `size + 1` rows, runs no count query and tells the client only
  whether there is a next page (`content`, `number`, `last`).
- `shared/exceptions` — domain exceptions (`NotFoundException`, `InvalidCredentialsException`,
  `InvalidTotpCodeException`, `TotpAlreadyEnabledException`, `TotpRequiredException`,
  `UserNotApprovedException`, `SelfActionNotAllowedException`), each mapped by
  `GlobalExceptionHandler` to a `ProblemDetail`.
- `config` — `WebMvcConfiguration` (path-segment API versioning, prefixes `@RestController`s under
  `/private/{version}`; `@EnableSpringDataWebSupport` activates `Pageable` parameter resolution),
  `SecurityConfiguration` (the filter chain — see below; its `AccessDeniedHandler` writes a nested
  `SecurityConfiguration.AccessDeniedResponse` data class, not a shared payload type), and
  `GlobalExceptionHandler` (RFC 7807 `ProblemDetail` error responses: 400 validation errors, 404
  `NotFoundException`, 409 `DataIntegrityViolationException` from unique/FK-restrict violations,
  500 catch-all).
- `profile` — `GET`/`PATCH /private/v1/profile`, `PATCH /private/v1/profile/password`, following
  the flat `rest/<Controller>.kt` + `services/` + `rest/payloads/` layout every feature
  package uses (no `domain/` layer, no `rest/controllers/` subfolder — dropped repo-wide).
- `typelists` — two global, admin-written lists (issue #479). `GET`/`POST`/`PUT`/`DELETE /private/v1/holding-types` is the one type list for every holding kind: each row of `finances.holding_types` declares the kinds it applies to in a `kinds finances.wallet_kind[]` column, `GET` takes an optional `kind` that keeps only the types whose `kinds` contain it, and the payloads are `HoldingTypeCreateRequest`/`HoldingTypeUpdateRequest`/`HoldingTypeResponse` (`kinds` must be non-empty). `HoldingTypeService.resolveId(typeId, kind)` is what every holding service calls: an unknown type is 404 and a type whose `kinds` lack the holding's kind is 400 (`HoldingTypeKindMismatchException`); removing a kind that a holding of that kind still uses is 409 (`HoldingTypeKindInUseException`). `/private/v1/segments` (`finances.segments`) is `{id, name}` and reuses `TypeResponse`/`TypeCreateRequest`/`TypeUpdateRequest`. Both `usageCount`s sum the three holding tables. Extends the `profile` layout with a `repositories/` folder. Stock and fund holdings require a `typeId`; crypto's is optional, because a fresh install has no crypto type until an admin creates one (the migration seeds `Cripto` for existing crypto holdings). A segment is optional on every kind: set on create through `segmentId`, changed or cleared through `PUT /wallets/{walletId}/{stock|fund|crypto}-holdings/{holdingId}/segment` (the holding `PATCH` treats `null` as "keep", so it cannot clear it), and exposed as `segment_label` in both holdings views, where `holdings_report_rows` aggregates it with `MAX` rather than grouping by it so same-ticker rows still merge.
- `currencyrates` — `GET`/`PUT /private/v1/currency-rates`, addressed by `currencyCode` (not
  `external_id`); `PUT` upserts and, when `isBase: true`, clears the previous base row in the
  same transaction. Owns `CurrencyCode` (`currencyrates/rest/payloads/CurrencyCode.kt`) — the
  typed enum used as the path variable here and imported cross-package by `profile` for
  `preferredCurrency`.
- `holdingsoverview` — `GET /private/v1/holdings` with optional `kind` filter and Spring
  `Pageable` for server-side pagination. Returns `HoldingRowResponse` rows from the
  `holdings_overview` VIEW, which carries the owner (`user_id`), the wallet's `wallet_external_id`, `wallet_name` and `wallet_currency`, and the `gain` and `gain_pct` columns, so the repository joins nothing and computes nothing. `gain_pct` is `ROUND(ratio, 10) * 100` — the ratio is rounded to ten places *before* scaling, which is how the Kotlin it replaced behaved and what keeps the payload digits unchanged.
- `overview` — `GET /private/v1/overview` (portfolio summary: `baseCurrency`, totals, per-kind
  summaries with currency conversion) and `GET /private/v1/overview/series` (monthly cumulative
  own-money and reinvested-profit amounts for chart display). `findSeries` is one query against
  `finances.capital_timeline` (issue #509). Each row is one event in its wallet's currency, split
  into `own_money_amount` and `reinvested_profit_amount`. Own money is a purchase's `new_money`
  from the cash replay, plus transfers in, minus transfers out and bank withdrawals. Reinvested
  profit is every exit's `profit` and every stock payment's `net_amount`, on its `income_date`. Two corrections keep the total exact: a reinvestment adds its
  lot's `purchase_amount` and takes away its exit's net amount, and a move's lot counts only when
  it has a `purchase_amount`, which is only true of lots written before that column existed.
  Summed over a user's wallets, the last point equals `totalCostBasis + totalCash` to the cent.
  It groups by the real `DATE` month and takes both running totals with
  `SUM(SUM(...)) OVER (ORDER BY month)`, so nothing is grouped, sorted or accumulated in Kotlin.
  Like `findSummary` below, `findSeries` multiplies each amount by `rate / displayRate`, to keep
  every digit of the payload unchanged. `totalInvested` stays in the payload as the sum of the
  two. `findSummary` reads `finances.holdings_valued`, the one definition of currency conversion: every
  holding of `holdings_overview` with its wallet currency's `rate` (1 when it has no
  `currency_rates` row) and `cost_basis_anchor` / `current_value_anchor`, the amounts restated in
  the rates-anchor currency, the one whose own row stores rate 1. The display currency is a runtime
  parameter and cannot live in a view, so `findSummary` divides by its rate itself, as a scalar
  subselect in the same query. It multiplies `cost_basis * (rate / displayRate)` rather than
  dividing the anchor columns: the two orders agree mathematically but not digit for digit, and
  the summary payload exposes every digit.

  The summary also carries the lifetime result (issue #554): `ownMoney` and `realizedProfit` are
  the two `capital_timeline` sums, `lifetimeResult` is `totalCurrentValue − ownMoney`, and it equals
  `realizedProfit + totalGain` because own money plus realized profit is the cost basis plus the
  cash. `OverviewService` earns its `@Service`: it fills the series to one point per calendar month
  up to the current month, repeating the running totals of quiet months, and adds `result`, the
  running realized profit plus the month-end unrealized gain (the sum, per wallet, of the gain of its
  last `wallet_daily_snapshots` row in that month, converted at today's rates). The current month's
  `result` is the live `lifetimeResult`, and `marketValued` marks the points whose result includes a
  snapshot gain. `GET /overview/month` is the current month's contributions and realized profit (the
  last two series points apart), `income`, the month's net stock payments, already inside that profit, the live `totalGain` against each wallet's last snapshot before the
  month (else its first in the month), and the best and worst stock or crypto holding by price change
  since the same baseline in `finances.holding_daily_snapshots`, which `WalletSnapshotService` fills
  for every active holding alongside the wallet rows. "Today" is the `Clock` bean in
  `America/Sao_Paulo`, the snapshot scheduler's zone.
- `configurations` — `GET /private/v1/configurations`, `PATCH /private/v1/configurations/{key}`.
  Runtime feature toggles keyed by `ConfigurationKey`; this is what gates the price-sync jobs.
- `wallets` — `GET`/`POST /private/v1/wallets`, `GET`/`PATCH`/`DELETE /private/v1/wallets/{id}`. The holding count, invested total, current value, `gain` and `gain_pct` come from the `finances.wallet_totals` view, LEFT JOINed once by `WalletRepository.selectWallets()`, which every read goes through. A wallet with no active holding has no row there, so the count and the invested total are coalesced to zero while the current value, gain and gain percentage stay null; `current_value` deliberately keeps a bare `SUM` so an all-unpriced wallet reads null rather than zero.
- `stockholdings`, `cryptoholdings`, `fundholdings` — the three holding kinds, each nested under
  `/private/v1/wallets/{walletId}/{stock|crypto|fund}-holdings` with the same CRUD shape plus a
  child collection: `lots` for stocks and crypto, `contributions` for funds. They are separate
  packages rather than one generic holdings package because the three kinds differ in their child
  entity and in which fields are price-synced.

### Results and withdrawals

`results` owns every exit from a position. `POST /private/v1/wallets/{walletId}/{stock|crypto|fund}-holdings/{holdingId}/withdrawals` records one, and `GET /private/v1/results` reads them back cross-kind and paginated. The average-cost math and the result write live once, in `PositionExitService`, which both `WithdrawalService` and `ReinvestmentService` call with their own `result_type`.

**`WithdrawalService` reads the position from `finances.holdings_overview`, not from the lot tables.** That view already reports `quantity` and `cost_basis` net of everything withdrawn so far, which makes the average price simply `cost_basis / quantity` — and keeps it correct across repeated partial exits without the service tracking anything itself. The view carries `holding_id` for exactly this reason: it is what lets one query serve all three kinds.

**A full stock or crypto exit records the remaining `cost_basis` itself, not `average × quantity`** (issue #458). The average is rounded to ten places, so when it is a repeating decimal (a partial wallet move writes the destination lot at a scale-20 price) the product misses the remaining cost by a sliver, and the completed holding keeps a tiny `cost_basis` that reads as a −100% `gain_pct`. Partial exits keep the average-price math.

**The withdrawn totals are subtracted in `holdings_overview` through scalar correlated subqueries, never a join.** Joining `finances.results` to a branch that already aggregates lots multiplies the `SUM` by the number of result rows, silently inflating quantity and cost basis on any holding exited more than once. Adding a second such aggregate later must follow the same rule.

**Only stock and crypto subtract withdrawn quantity from `current_value`.** A fund withdrawal decrements `fund_holdings.current_value` directly, so the view nets only its `cost_basis`; subtracting again would double-count.

`holdings_overview` exposes `status` and its consumers filter to `ACTIVE` themselves (`HoldingsOverviewRepository`, `OverviewRepository`), and `wallet_totals` filters inside the view. `holdings_report_rows` is the deliberate exception — it filters to `ACTIVE` inside the view and does not expose the column, because it merges rows sharing `(wallet_id, kind, ticker, type_label, name, maturity_date)` and two such holdings can differ in status; adding `status` to its `GROUP BY` would split the very rows it exists to merge.

A wallet whose holdings have all been completed reports the same shape as an empty wallet — `holdingCount` 0, `totalInvested` 0, a null `currentValue` — because `wallet_totals` has no row for such a wallet and `WalletRepository` LEFT JOINs it. That is the intended outcome, and the wallets view already renders that shape.

`GET /private/v1/results/summary` sums every `finances.results` row, reinvestments included, into totals in the user's preferred currency, optionally restricted to a `from`/`to` range on `result_date`. Stock payments are summed by a second query over `income_date`, never joined to results: `totalIncome` is their net, `totalProfit` includes it and `totalTaxes` includes their tax, while `totalWithdrawn`, `totalNetReceived`, `totalFees` and `exitCount` stay exits only. Conversion goes through `CurrencyRateRepository.findRateOrAnchor`, the same lookup `OverviewRepository` uses, and the controller calls `ResultRepository` directly because there is no work to do between the query and the response.

### Stock income

`stockincome` records what a stock or FII pays (issue #687, umbrella #663). A row of `finances.stock_income` is a `DIVIDEND`, `INTEREST_ON_EQUITY` or `DISTRIBUTION` with a gross amount, the tax withheld and a generated `net_amount`. It is profit and cash on its `income_date` and nothing else: quantity, average price, cost basis and the holding's gain do not change, so no view over the holdings reads it.

`POST`/`PUT`/`DELETE /private/v1/wallets/{walletId}/stock-holdings/{holdingId}/income` manage one payment, `POST /private/v1/income` records 1 to 100 of them in one transaction, `GET /private/v1/income` pages them all newest first and `GET /private/v1/income/holdings` lists every stock holding the user owns, sold ones included. No admin role is needed, and frozen and `COMPLETED` holdings take payments. A date after today (the `Clock` bean in `America/Sao_Paulo`) is refused. A batch with any wrong line saves nothing and answers 400 with `lineErrors: [{index, message}]`, so its lines are validated in `StockIncomeService` rather than by `@Valid`. Deleting a holding cascades its payments.

### Wallet moves

`walletmoves` relocates holdings between two wallets of the same kind and currency (issue #245). `POST /private/v1/wallets/{originWalletId}/moves` takes a destination and a list of holdings, each with an optional `quantity`; `GET /private/v1/wallets/{walletId}/moves` pages the audit rows in and out of a wallet. A move is not an exit: it writes no `finances.results` row and works entirely through the lot, contribution and holding tables, so neither view needs to know about it.

**A holding that has withdrawals or payments is never deleted by a move.** `finances.results` cascades on holding delete, so the spec's merge (reattach the lots, delete the origin) is only used when the origin has no results. Otherwise `WalletMoveService` takes the moved quantity out at the net average from `holdings_overview` — shrinking the origin's lots and rescaling their prices so the cost drops by exactly `average × moved` — and a fully-moved origin is marked `COMPLETED` in place. The decision and its reasoning are on #245. An origin with payments and no withdrawals keeps its cost untouched: a whole move into a matching holding reattaches its lots and then completes the origin instead of deleting it, because `finances.stock_income` cascades too.

`finances.wallet_moves` stores the holdings by external id with no FK and snapshots their name and ticker, because a merge deletes the origin holding; its wallet FKs are `SET NULL`, so deleting an emptied origin wallet keeps the move in the destination's history.

### Reinvestments

`reinvestments` exits part or all of one holding and lands the net proceeds in another, atomically (issue #205, called "Reinvestir" in the UI). `POST /private/v1/reinvestments` writes a `REINVESTMENT` result for the source through `PositionExitService`, then an ordinary lot or contribution on the destination, then a `finances.reinvestments` row linking the result to the destination holding. `GET /private/v1/reinvestments` pages the history newest first with both sides labelled. Because the money arrives as a normal lot or contribution, the views, the Overview and the monthly series need nothing special.

A stock or crypto destination buys at its own `current_price`, so one without a price is rejected; a fund destination gets a contribution and its `current_value` rises by the same amount. Both wallets must share a currency.

**A reinvestment cannot be undone.** `WithdrawalService.deleteWithdrawal` rejects `REINVESTMENT` results with 409, since deleting the result would leave the destination's lot or contribution behind.

**A wallet move that merges and deletes a holding repoints its reinvestments first.** `MovableHoldingRepository.reattachChildren` moves `reinvestments.destination_*_holding_id` to the matched holding along with the lots, because the destination FKs cascade and a holding that only received a reinvestment has no results to stop the delete.

### Holding ledger

`holdingledger` serves `GET /private/v1/wallets/{walletId}/{stock|crypto|fund}-holdings/{holdingId}/ledger`, the history the holding drawer loads while scrolling (issue #688). It returns a `Slice` of `{id, type, date, quantity, unitPrice, grossAmount, fees, taxes, netAmount, profit, incomeType}`, newest first by date, then `created_at`, then id. `PURCHASE` rows come from the kind's lot or contribution table (`netAmount` is quantity × price, or the contribution's amount; funds have no quantity or unit price), `WITHDRAWAL` and `REINVESTMENT` from `finances.results` (unit price is gross ÷ quantity) and, on stocks only, `INCOME` from `finances.stock_income` (gross, the tax in `taxes`, the net in `netAmount` and `incomeType`; no quantity or profit). `id` is the lot's, contribution's, result's or payment's external id, which is what the edit and delete endpoints take. A holding that isn't the user's, or is of another kind, is 404 "Investimento não encontrado". Wallet moves are not events here, and lots that came from a move show as purchases.

The holding payloads carry no lists. `movementCount` (purchases, exits and payments), `firstPurchaseDate` and `realizedProfit` (the exits' profit, payments left out, null without exits) stand in for what the client computed from them, built once in `HoldingFigureFields` as scalar correlated subqueries, never joins. Stock payloads add `incomeTotal` (net) and `lastIncomeType`, from `StockIncomeFields`, both null without payments. `HoldingLedgerSource` is the one place that maps a kind to its tables, so a new source of events goes there, in `HoldingLedgerRepository` and in the figures.

### Frozen holdings

`frozen` on `stock_holdings`, `crypto_holdings` and `fund_holdings` (issue #236) is a buy-side flag: it blocks a new position and nothing else. It is toggled through the holding's existing `PATCH`, and `holdings_overview` and `holdings_report_rows` both expose it (`bool_or(frozen)` on the report view, so a merged row reads as frozen when any part is). `GET /holdings` and `GET /holdings/report` take an optional `hideFrozen` flag (#416) that drops frozen rows, totals included.

The check lives in the three holding services, in `addLot` / `addContribution` through each repository's `isFrozen`, and in `ReinvestmentService.validate` for the destination. All of them throw `FrozenHoldingException`, which `GlobalExceptionHandler` maps to 409. Editing, repricing, deleting, removing a lot, withdrawals and wallet moves stay allowed, and creating a brand-new holding for an already-frozen ticker is deliberately not blocked.

### Fund maturity

`fund_holdings.maturity_date` (issue #675) is optional for every fund and accepts past dates. It is set through the create request and changed or cleared through `PUT /wallets/{walletId}/fund-holdings/{holdingId}/maturity-date`, because the holding `PATCH` treats `null` as "keep". `holdings_overview`, `holdings_report_rows` and `holdings_valued` expose it, null for stocks and crypto. Every payload that lists a holding carries it with `daysToMaturity`, negative once the date has passed, which `MaturityCalendar` counts from today in `America/Sao_Paulo` so the client never compares dates.

**Two funds with the same name and type but different maturities are different assets, and null equals null.** Wallet moves (`findMatchingActiveHolding`), the `GROUP BY` of `holdings_report_rows` and the PDF's merge key all compare the date. Maturity changes nothing else: an overdue fund stays active and accepts every operation.

### Wallet detail

`walletdetail` serves `GET /private/v1/wallets/{externalId}/detail`, the single payload behind the per-wallet dashboard (issue #212). It assembles five sections that would otherwise be five client round-trips: header figures, the snapshot series with day/week/month deltas, best and worst performer, the largest holding's share, and an activity summary.

This one earns its `@Service`. `WalletDetailService` runs three repository queries and derives everything else in Kotlin, so it is not the controller-to-repository passthrough the convention tells you to skip.

**The wallet's investment list is deliberately absent.** The client reuses `GET /private/v1/holdings?walletId=`, which is already paginated and already backs the investments table; duplicating it here would mean a second, unpaginated code path for the same rows.

**Deltas are snapshot-to-snapshot, not snapshot-to-live.** `changeOver` compares the latest snapshot against the most recent one at or before `latest - N days`, and returns null when no such snapshot exists. A wallet gets an empty series and three null deltas until `walletsnapshots` has been collecting for long enough, which is why #174 shipped first.

**`findTransactions` unions stock lots, crypto lots and fund contributions.** The three child tables have different column names for the same idea, so the union aliases them to `transaction_date`/`investment_name`/`amount` and the service reads them by alias.

### Wallet ledger

`walletledger` serves `GET /private/v1/wallets/{walletId}/ledger`, the paginated feed behind the wallet detail's Movimentações tab (issue #462). Each row is one event read from `finances.wallet_ledger`, a `UNION ALL` view over what is already stored: `PURCHASE` from the two lot tables, `CONTRIBUTION` from `fund_contributions`, `WITHDRAWAL` and `REINVESTMENT` from `finances.results`, `INCOME` from `finances.stock_income` (its `amount` is the net, and `income_type` and `tax` are set only on these rows), `MOVE_IN` / `MOVE_OUT` from `finances.wallet_moves`, one branch per side, and `TRANSFER_IN` / `TRANSFER_OUT` / `CASH_WITHDRAWAL` from the two cash tables (#508), whose `counterpart_name` is the other wallet or the bank. Rows come newest first, ordered by `event_date`, then `created_at`, then `event_id`, so pages stay stable. `WalletLedgerService` joins each page to the wallet's cash replay: purchases and contributions get `cashUsed` / `newMoney`, and every row gets `cashBalance` — the replay's balance for a cash event, otherwise the balance as of the row's date and `created_at`.

**The view has no status filter.** The events of `COMPLETED` holdings are the reason it exists: once a holding is fully exited it leaves the investments list, and the ledger is the only place its purchases and withdrawals still show. Only a holding deleted outright drops out, because its lots, contributions and results cascade with it.

**A purchase or contribution is listed under the wallet whose holding owns it today.** The lot tables keep no wallet history. A whole move of a holding with no exits carries its original lots across, so the destination lists them with their original dates and the origin no longer does. A partial move, or a whole move of a holding that already had exits, writes one new lot or contribution on the destination dated the move day, which shows as a purchase next to the `MOVE_IN` row. A reinvestment is two events that are never merged: a `REINVESTMENT` row on the source, whose `counterpart_name` is the destination's ticker (or name) resolved through `finances.reinvestments`, and an ordinary purchase or contribution on the destination.

### Wallet cash

`cash` gives every wallet a cash balance in its own currency (issue #508). It belongs to no strategy and is never a holding. **It is replayed, not stored**: `finances.wallet_cash_replay(wallet_id)`, a `plpgsql` set-returning function, walks the wallet's events in date order (credits before debits on the same date, then `created_at`, then id) and returns each one with the running `balance`. A `WITHDRAWAL` result, a stock payment (`INCOME`, its net amount) and a transfer in credit the balance. A transfer out and a bank withdrawal debit their whole amount. A purchase lot or contribution takes `min(balance, amount)` as its `cash_used`, and the rest is `new_money`. **The balance is kept in whole cents** (issue #563): lot amounts are quantity × price and cross-currency transfers amount × rate, so the replay rounds the running balance to two decimals after every event, and a purchase whose `new_money` would round to zero is paid entirely from cash. Without that, a wallet emptied by a purchase kept a fraction of a cent that every `cash > 0` check read as cash, and the own-money series picked up sub-cent amounts. Storing a running total would go wrong on every backdated entry, and reconciliation registers 2025 transfers on purpose. `finances.wallet_cash` is the last balance per wallet. `WalletRepository`, `WalletDetailService` and `OverviewRepository.findSummary` add it to the current value, never to the gain.

**Only `origin = 'PURCHASE'` lots and contributions spend cash.** `lot_origin` on `stock_lots`, `crypto_lots` and `fund_contributions` marks the ones `ReinvestmentRepository` (`REINVESTMENT`) and `MovableHoldingRepository` (`MOVE`) write. A reinvestment's result and its destination lot both stay out of the replay, so it leaves no cash behind and counts nothing twice. Rows written before the column existed were tagged by matching `created_at` with their reinvestment or move row, since both are inserted in one transaction.

**The replay reads `purchase_amount`, not quantity × price.** A partial move rescales the origin's lots down by the cost it carries away, and replaying the rescaled amounts would hand back cash those purchases really spent. So every lot and contribution keeps what it cost when made, in `purchase_amount`. A `BEFORE INSERT` trigger fills it on every insert path except a move's destination lot, which stays null because the origin still accounts for that money. A user edit through the three lot and contribution repositories shifts it by the change in amount.

**A replay that ends below zero is a refusal, not a state.** Purchases adapt, so only a fixed debit can overdraw. `CashService.shortfallOf` finds the first one, and every write that can strand one checks it inside its transaction:
- a new transfer or bank withdrawal (400, "Maior que o caixa disponível em …");
- deleting a transfer the destination already spent (409);
- undoing a resgate whose cash left (`WithdrawalService.deleteWithdrawal`, 409);
- editing or deleting a payment whose cash left (`StockIncomeService`, 409);
- a move that carries a holding's results or payments away from cash that was already sent on (`WalletMoveService`, 400).

`GET /cash-reconciliation` lists the wallets with `cash_reconciled = FALSE` and cash above zero. Each entry carries the resgates and payments credited since the balance was last zero (`type` tells them apart, and `resultId` is the payment's id for an `INCOME` source), and a suggestion: the purchase in another wallet, 0–30 days after the first source, whose new money converted at current rates is closest to the cash, within 25%. The migration flagged every wallet holding cash on release. `POST /wallets/{id}/cash-reconciliation` ("Continua em caixa") clears the flag, and a wallet whose cash reaches zero simply drops off the list.

### Investment report PDF

`investmentreport` serves `GET /private/v1/holdings/report/pdf` (issue #492), the A4 landscape report behind Investimentos' "Exportar relatório". It takes the same filters as `GET /holdings/report`, reads the same `holdings_report_rows` through `HoldingsOverviewRepository.findAllForReport`, and answers `204` when they select nothing. `InvestmentReportService` converts every amount into the user's `preferredCurrency` (wallet rate over display rate, through `CurrencyRateRepository.findRateOrAnchor`), merges each asset across wallets by (`kind`, `typeLabel`, upper-cased ticker), or by name and maturity date for funds, and groups and totals it class → type. Its `consolidate` is a pure companion function, so the merge rules are unit-tested without a database. A class whose rows all lack a type label renders without type rows; since #479 every crypto holding has one (the seeded "Cripto" type at least), so crypto groups by type like the other classes. `InvestmentReportPdfRenderer` fills `templates/reports/investment-report.html` with Thymeleaf (`org.thymeleaf:thymeleaf`, the bare engine with its own `ClassLoaderTemplateResolver` in `InvestmentReportTemplateConfiguration`, not the MVC starter) and prints it with `io.github.openhtmltopdf:openhtmltopdf-pdfbox`, embedding Inter from `src/main/resources/fonts/`. The renderer swaps openhtmltopdf's default logger, which prints INFO lines to its own console handler on every render and ignores `logging.level`, for `openhtmltopdf-slf4j`'s `Slf4jLogger` (issue #502), so `com.openhtmltopdf` is set to `warn` in `application.yaml` like any other logger.

**openhtmltopdf is a CSS 2.1 engine that parses the template as XML.** The template must stay well-formed XHTML, with no named entities and every value through `th:text`, and its CSS cannot use flexbox, grid, `rgba()` or inline SVG, so layout is tables and the logo mark is positioned spans. The running header and footer are `position: running(...)` elements, the first page suppresses the header through `@page :first`, and "(continuação)" comes from `-fs-running-attr(data-continuation, start)` in the repeated `thead`, which is empty on a table's first page. The summary's "Página" column points `target-counter` at a cell of each section's first body row: an id inside a repeated `thead`, or on a block wrapping the table, resolves to the wrong page.

### Strategies

`strategies` holds each user's investment strategies (issue #518, umbrella #482). `finances.strategies` belongs to a user and `finances.strategy_classes` to a strategy, with a `target_percentage` of it; every holding row (`stock_holdings`, `crypto_holdings`, `fund_holdings`) points at exactly one class through `strategy_class_id` and may carry `class_target_percentage`, its own target in % of that class. `GET`/`POST /strategies`, `PATCH`/`DELETE /strategies/{id}` and `PUT /strategies/{id}/classes` (the whole class list in one call, targets adding up to exactly 100) manage strategies; `GET`/`POST /strategy-classes/{id}/holdings` list a class's active holdings and move many into it, and `PUT /strategy-classes/{id}/targets` saves the holding targets of one class. One holding moves through `PUT /wallets/{walletId}/{stock|crypto|fund}-holdings/{holdingId}/class`, and the create bodies take an optional `strategyClassId`. Holding responses and `GET /holdings` rows carry `strategyId`, `strategyName`, `strategyClassId` and `strategyClassName`.

**Every user has a default strategy, "Sem estratégia", with one default class, "Não definida", and every holding defaults to it.** Two triggers in `27-1000-create-strategies.xml` keep that true for every insert path: `users_create_default_strategy` seeds the pair when a user row is inserted, and `*_holdings_default_strategy_class` fills a missing `strategy_class_id` with the owner's "Não definida", so wallet moves, reinvestments, sample data and test fixtures never need to know about strategies. The default strategy cannot be renamed, deleted or given classes, and "Não definida" takes no targets (`InvalidStrategyException`, 400). Removing a class or deleting a strategy moves its holdings back to "Não definida" with their targets cleared before the rows go, since `strategy_class_id` is `ON DELETE RESTRICT`.

**The holding-target rule lives once, in `ClassTargets`.** Typed targets of a class add up to at most 100; when every holding is typed they add up to exactly 100; blanks split `100 − typed` equally. `finances.holding_strategy_classes` is the cross-kind relation (kind, holding, owner, class, typed target) that the strategy reads and `GET /holdings` join through, and only `ACTIVE` holdings count toward a class.

**Allocation and the contribution planner read, never write** (issue #520). `GET /strategies/{id}/allocation` reports each class and holding against its target (actual %, `driftPercentagePoints` and `driftValue`, both positive when above target), a per-class segment breakdown, and the count and value still in "Não definida". `GET /strategies/{id}/contribution-plan?amount=` splits an amount: classes below target once the amount is in receive in proportion to their gap, and inside each one the unfrozen holdings below target receive in proportion to theirs. A below-target class with no holding able to receive is dropped and the amount re-split among the rest, so lines always add up to `amount` (rounded down to cents, the remainder on the last line); every other holding is listed with a `LeftOutReason`, `FROZEN` first. Both reject the default strategy (400), and the planner rejects an amount that rounds to zero or a strategy where nothing can receive. Both read `StrategyAllocationRepository`, one query on `holdings_valued` joined to `holding_strategy_classes`, with values in the user's `preferredCurrency` through `CurrencyRateRepository.findRateOrAnchor`.

### Email and notifications

`mail` (issue #534) owns the one SMTP configuration, admin-only under `GET`/`PUT /mail-settings`, `PATCH /mail-settings/enabled` and `POST /mail-settings/test`. The SMTP password is stored AES-GCM-encrypted by `MailPasswordCipher` under `investlog.mail.encryption-key` (`MAIL_ENCRYPTION_KEY`); without a key it cannot be saved, and responses only ever say `passwordSet`. Messages are Thymeleaf templates rendered through the `mailTemplateEngine` bean, all inside `templates/mail/layout.html`: a fluid 680px column (`max-width`, `40px 24px` outer and 40px card padding) whose logo tile, "Log" wordmark and footer link take their colors from the `MailTheme` that `MailSender` puts in the context as `theme` (resolved from `MailMessage.accentColor`, blue by default, brand colors chosen for 4.5:1 with white text). The layout also owns the phone CSS in its `<head>` `<style>` block (`@media only screen and (max-width: 480px)`: `mail-desktop`, `mail-phone`, `mail-stack`, `mail-gap`, plus the report headline hooks `mail-phone-title`, `mail-phone-headline`, `mail-phone-tile`, `mail-phone-tile-headline`); content templates use those classes and never add their own `<style>`. `~{layout :: button(url, label)}` is the shared call-to-action. The `button` fragment sits after `</html>` on purpose, so selecting the `layout` fragment does not render it.

**`MailSender.send` never throws.** It logs and skips when demo mode is on, sending is disabled or the settings are incomplete, and logs a warning on any delivery failure, so a broken SMTP server never fails the business call that triggered the email. `sendOrThrow` is the exception, used only by the test send so the SMTP error reaches the admin. Account emails (`AccountMailNotifier`, see `usersadmin`) publish a `MailRequested` event instead of sending inline; `MailRequestedListener` delivers it `@Async` after the transaction commits, so a rolled-back registration or approval sends nothing. The same notifier sends the two password recovery messages, `password-recovery` ("Redefina sua senha do InvestLog", whose `recoveryPath` variable carries the URL-encoded token and email and is appended to `publicUrl` in the template) and `password-changed` ("Sua senha do InvestLog foi alterada", sent only after a recovery), both with the neutral `#eef1f6` badge.

`notifications` (issue #535) keeps each user's preferences behind `GET`/`PUT /profile/notifications` and runs three schedulers in `America/Sao_Paulo`:
- `PerformanceReportScheduler` (07:00 daily) sends every report `ReportPeriod.dueOn(today)` returns — daily on Tuesday to Saturday, weekly on Monday, biweekly on the 1st and 16th, month-end on the 1st — to the users who want that kind, built from `wallet_daily_snapshots`. A period with no snapshot on its end date is skipped. Each report goes out with the recipient's `accent_color` on the `MailMessage`, so the brand color follows their account. "Resultado atual", the period column and "Ganho %" are signed `Figure`s (`+` or `−`, green, red or neutral), each wallet row names its kind (`Ações`, `Cripto`, `Fundos`, as in `client/src/utils/walletTypes.ts`) ahead of any note, and the table has a second, phone-width card layout (`mail-desktop` and `mail-phone`).
- `FrozenHoldingAlertScheduler` (every 2 hours) emails a user once a day, between 08:00 and 22:00, when a frozen holding newly rises above their minimum gain.
- `MaturityAlertScheduler` (08:00 daily, issue #676) sends one email with the active funds that mature today and those that mature in exactly `maturityAlertDaysBefore` days (1 to 365, 30 by default, with the reminder on by default). `MaturityAlertService` checks demo mode and the mail settings before claiming the day, so nothing is recorded as sent when `MailSender` would skip it. Overdue funds get no reminder.

**Every send claims a `system.notification_deliveries` row first** (unique on user, kind and period end, `ON CONFLICT DO NOTHING`), so a restart, a second instance or a re-run never sends the same report twice; a report that fails or has no data releases its claim so the next run can retry.

`walletsnapshots`' `WalletSnapshotScheduler` (23:45 daily, same zone) writes the `wallet_daily_snapshots` and `holding_daily_snapshots` rows those reports, the wallet detail deltas and the Overview read.

### Price sync

Three schedulers refresh prices in place, each gated by its own `ConfigurationKey` toggle
(`STOCK_`/`CRYPTO_`/`USD_PRICE_SYNC_ENABLED`) read through `configurations`. `stockpricesync` and
`cryptopricesync` each expose one admin-only manual trigger; `usdpricesync` has no controller at
all. All three share the same failure rule: a ticker that 404s, times out or otherwise fails is
logged as a warning and skipped, keeping its last-known price, so one bad ticker never blocks a run.

- `stockpricesync` — `StockPriceSyncScheduler` runs
  `@Scheduled(cron = "0 0 10-18 * * MON-FRI", zone = "America/Sao_Paulo")` (B3 trading hours only)
  and calls `StockPriceSyncService.syncPrices()`, which fetches every distinct `ticker` in
  `finances.stock_holdings` and calls the `StocksClient` HTTP service (`GET
  /v2/stocks/quote?symbols={ticker}` on [brapi.dev](https://brapi.dev/) — the current documented
  endpoint; the legacy `/api/quote/{ticker}` still works but is explicitly called out as legacy in
  brapi's own docs — one call per ticker, price nested under `results[].data.regularMarketPrice`)
  to refresh `current_price`/`updated_at`. `StocksClient` lives in
  `shared/http/brapi` rather than inside `stockpricesync` itself — it's a reusable brapi.dev
  client, not owned by this one sync job — and is registered via `@ImportHttpServices(group =
  "brapi")` in `config/http/BrApiHttpClientsConfiguration`; **Spring Boot
  4.1.0 has no `spring.http.serviceclient.*` auto-configuration** (verified against the shipped
  jars — no such properties exist), so the base URL and the `Authorization: Bearer
  ${investlog.brapi.token}` header (from `BRAPI_TOKEN` — brapi requires a token unlike CoinGecko's
  keyless `/simple/price`) are set programmatically on the group's `RestClient.Builder` via a
  `RestClientHttpServiceGroupConfigurer` bean, sourced from `investlog.brapi.base-url`/
  `investlog.brapi.token`, not from Boot-managed YAML properties.
  `config/core/SchedulingConfiguration` (`@EnableScheduling @Profile("!test")`) keeps the cron disabled during
  tests; tests call `syncPrices()` directly and stub brapi with WireMock rather than a
  hand-written fake (this codebase uses no object-mocking framework, but WireMock stubs HTTP, not
  Kotlin objects, so it fits) — `org.wiremock:wiremock-standalone` (not the bare `wiremock`
  artifact) is required, since the bare artifact's transitive Jetty version gets silently
  mangled by Spring's dependency-management BOM. The manual `PATCH
  /wallets/{walletId}/stock-holdings/{holdingId}` endpoint in `stockholdings` still works as an
  override — a hand-edited price is simply overwritten again on the next scheduled run.

- `cryptopricesync` — mirrors `stockpricesync`'s shape (repository/services/scheduler/rest, no
  `domain/` layer) but syncs on `@Scheduled(cron = "0 0 * * * *")`, every hour 24/7 since crypto
  markets don't close, gated the same way by `ConfigurationKey.CRYPTO_PRICE_SYNC_ENABLED` and a
  `POST /crypto-price-sync` admin-only manual trigger (`@RequiresActiveAdministrator`,
  same as `/stock-price-sync`). The price source is CoinGecko's free, keyless
  `/simple/price`, but unlike brapi.dev's stock tickers, crypto ticker symbols are **not**
  globally unique on CoinGecko — e.g. `btc` and `eth` each match 10+ unrelated coins (verified
  against the live `/coins/list`) — so `CryptoPriceSyncService.syncPrices()` never queries
  `/simple/price` by symbol directly. It first resolves each distinct ticker in
  `finances.crypto_holdings` to CoinGecko's canonical coin id via `GET
  /coins/markets?vs_currency=usd&symbols={tickers}&order=market_cap_desc`, which returns exactly
  one, market-cap-ranked row per symbol (CoinGecko's own disambiguation, not a local heuristic).
  That resolve call goes through `CoinGeckoSymbolResolver`, a separate `@Service` (not a method on
  `CryptoPriceSyncService` itself) so its `@Cacheable` annotation actually takes effect — Spring's
  proxy-based caching is a no-op on self-invocation, so cross-bean placement is load-bearing, not
  a style choice. The cache (`CachingConfiguration`, Caffeine, 10-minute `expireAfterWrite`, keyed by the
  sorted distinct ticker list) exists to collapse repeat resolves within a burst of manual
  triggers; it's always fully expired well before the next hourly run. Only the resolve step is
  cached — the subsequent `GET /simple/price?ids={resolved ids}&vs_currencies={wallet currencies}`
  call is never cached, so the price actually written is always fresh. A ticker CoinGecko has no
  match for (typo, delisted) is skipped with a warning and keeps its last-known price, same
  fallback as `stockpricesync`. The two CoinGecko calls are shared by every tenant, so the run
  isolates its inputs: tickers and wallet currencies that do not match `^[A-Za-z0-9]{1,20}$` and
  `^[A-Za-z]{3,5}$` are dropped and logged before any call, and when CoinGecko answers a batch with
  400/404/414/422 the service retries one ticker (resolve) or one currency (prices) at a time and
  skips only the one that fails, while a 5xx, 429 or network error still skips the run. The wallet
  `currency` and the crypto `ticker` carry the same patterns plus `@Size` at the API boundary
  (`WalletCreateRequest`, `CryptoHoldingCreateRequest`, `CryptoHoldingUpdateRequest`).
  `CoinGeckoClient` lives in `cryptopricesync/http` (not `shared/`,
  unlike `StocksClient` — CoinGecko has no other consumer in this codebase) and is registered via
  `@ImportHttpServices(group = "coingecko")` in `config/http/CoinGeckoHttpClientsConfiguration`, base URL
  set programmatically via `RestClientHttpServiceGroupConfigurer` for the same reason documented
  above for brapi — no `spring.http.serviceclient.*` Boot auto-configuration exists in 4.1.0. Base
  URL and the auth header name are plain properties with their real defaults declared once, in
  `application.yaml` (`investlog.coingecko.base-url`/`api-key-header`, defaulting to
  `api.coingecko.com`/`x-cg-demo-api-key`) — not a plan/tier abstraction, and not duplicated as
  constants in `CoinGeckoHttpClientsConfiguration`. A paid CoinGecko Pro account sets
  `COINGECKO_BASE_URL` and `COINGECKO_API_KEY_HEADER` (`https://pro-api.coingecko.com/api/v3` /
  `x-cg-pro-api-key`); the two are deliberately **not** passed through `compose.yaml` the way `COINGECKO_KEY` is —
  `compose.yaml`'s `environment:` block always sets whatever it lists, blank or not, and Spring's
  `${VAR:default}` only falls back on a fully-absent key, not an empty one, so a blank passthrough
  would silently override the YAML default with an empty string and break the `RestClient` with
  `URI with undefined scheme`. Skipping them in `compose.yaml` keeps the key genuinely absent for
  the packaged stack, so `application.yaml`'s default actually applies; a Pro-plan user adds
  both variables in their own Compose customization instead. The header is
  added only when `investlog.coingecko.api-key`/`COINGECKO_KEY` is non-blank; both endpoints used
  here work fully keyless on the demo tier, a key just raises the
  practical rate ceiling. `CryptoPriceSyncRepository.updatePrice` matches on ticker **and** wallet currency
  (joined through `finances.wallets`, filtered to `kind = 'CRYPTO'`) since, unlike stocks which are
  always BRL on B3, a crypto wallet can be BRL or USD — the same ticker can need two different
  prices written to two different sets of rows in the same sync run. Tests stub both CoinGecko
  endpoints with WireMock, including a fixture that only returns the canonical coin for a
  collision-prone symbol, asserting the service trusts CoinGecko's resolved id rather than the raw
  ticker.

- `usdpricesync` — no REST controller. Refreshes the USD reference rate on
  `@Scheduled(cron = "0 0 7,18 * * *", zone = "America/Sao_Paulo")`, twice daily.

**Every price-source client has explicit timeouts, and the scheduler has more than one thread** (issue #622). Left unset, the JDK client waits forever on an upstream that accepts a request and never answers, and a call that never fails never reaches the skip rule above. `withTimeouts` (`config/http/HttpClientTimeouts.kt`) installs a `JdkClientHttpRequestFactory` with a connect and a read timeout on the brapi, CoinGecko and AwesomeAPI groups, read from `investlog.brapi|coingecko|awesomeapi.connect-timeout`/`read-timeout` (defaults `5s` and `15s`, in `application.yaml` and as the Kotlin fallback for code that builds the settings by hand, overridable with `BRAPI_*`, `COINGECKO_*` and `AWESOMEAPI_*` `_CONNECT_TIMEOUT`/`_READ_TIMEOUT`). A timeout surfaces as a `ResourceAccessException`, so it takes the ordinary `RestClientException` path of each sync: a brapi ticker is skipped, a CoinGecko timeout skips the run (it is not one of the 400/404/414/422 rejections that trigger the one-at-a-time retry), and the USD run is skipped. The read timeout covers the wait for the response headers. `spring.task.scheduling.pool.size` (`SCHEDULING_POOL_SIZE`, default `4`) replaces Boot's single scheduler thread, because seven `@Scheduled` jobs share it and several fire on the same hour mark.

### Authentication & Authorization

- **Session authorities are computed once at login and never re-evaluated per request.**
  `AuthService.establishSession` bakes `ROLE_${role}` and `STATUS_${status}` into the session's
  `Authentication` at login time; `SecurityConfiguration`'s filter chain (`hasAuthority(...)`) only ever
  checks those cached values, never the database. Concretely: promoting or approving a
  user takes effect on their *next login*, not immediately, while demoting an admin closes every
  `@RequiresActiveAdministrator` endpoint at once. Rejecting or deleting a
  user is different and more urgent — a stale `STATUS_APPROVED` authority would otherwise leave
  their access open for the rest of that session. That gap is closed by a **second, independent
  check**: `SecurityContextCurrentUserProvider.getCurrentUser()` re-fetches the user row from the
  database on every call (every real business service resolves the current user through this,
  not through the raw session principal) and throws `UserNotApprovedException` the moment status
  is no longer `APPROVED` — so revocation actually lands on the user's *next real action*, not
  their next login. **When adding any new authorization-relevant, mutable attribute to `CurrentUser`
  (Phase 4's Google-linked accounts included), route the live check through `CurrentUserProvider`,
  not just the filter chain — the filter chain alone will always be one login stale.**
  `/auth/session` and `/auth/logout` deliberately read the raw session principal instead (so a
  pending/rejected user can still check their status and log out).
- **A session is bound to the account it was issued for, not to its email.** The live lookup
  in `getCurrentUser()` goes by email, so it also requires the loaded row's `externalId` to equal the
  session principal's; otherwise the account behind the session was deleted and the email has since
  been registered again, and the call fails with the same 401 as a deleted account instead of serving
  the new owner's data to the old session. Keep that comparison if the lookup ever changes.
- **A password change or an administrator reset ends every other open session.** `system.users.credentials_version`
  is incremented by `UserRepository.updatePasswordHash` and `UsersAdminRepository.updatePasswordHash`; the
  session principal carries the value it was issued with, and `getCurrentUser()` rejects it with the same 401
  once the live row's value differs. `ProfileController.changePassword` keeps the changing session usable by
  rewriting its principal through `SessionPrincipalRefresher` with the user the update returned. Any new code
  path that replaces a credential must go through those two repository methods (or bump the column itself).
- **Admin-only endpoints carry `@RequiresActiveAdministrator`, never a bare `@PreAuthorize("hasAuthority('ROLE_ADMIN')")`.**
  The filter chain's `ROLE_ADMIN` gate and a plain `@PreAuthorize` both read the authority cached at
  login, so a blocked, demoted or deleted admin's open session kept every write that never reached
  `CurrentUserProvider` (configuration toggles, price-sync triggers, type lists, currency rates). The
  annotation adds `ActiveAdministratorGuard.isActiveAdministrator()`, which resolves the live row
  through `CurrentUserProvider` (so a blocked admin gets the same 403 `pending_approval` and a deleted
  one the same 401 as `/profile`) and then requires `role == ADMIN`. Put it on any new admin
  controller or method. The `ROLE_ADMIN` URL matchers in `SecurityConfiguration` are only defence in
  depth: path-segment versioning routes `1`, `V1` and `v1.0` to the same controllers as `v1`, and the
  matchers only know `v1`. A denial reaches the filter chain's 403 only because
  `GlobalExceptionHandler` rethrows `AccessDeniedException`; without that handler its catch-all would
  answer 500.
- **Demo mode is enforced server-side, not just in the UI** (issue #612's fix). On the shared-admin demo
  every visitor is the admin, so the client's disabled toggles and buttons protect nothing on their own.
  `DemoModeGuard.assertNotDemoMode()` runs in `ConfigurationService.update`, `StockPriceSyncController` and
  `CryptoPriceSyncController` (the sync guard sits in the controller so the scheduled jobs, which call the
  service directly, are unaffected) and in `MailSettingsService`; each refuses with 403 and
  `error: demo_mode`. Currency rates and the type lists stay editable in demo mode, as the client allows.
- **`establishSession` is the only session-issuing code path** — every login flow (password,
  TOTP verify, and Phase 4's Google callback) must funnel through it rather than open-coding a
  second way to mint a session, or a gate implemented in one path silently won't apply to another.
  The same goes for password checks: every path that takes a password goes through
  `verifyActiveCredentials`, which rejects a `BLOCKED` account only after the password matched.
  `/auth/totp/verify` only confirms a pending enrollment and refuses an account whose TOTP is
  already enabled, so signing in to an enrolled account goes through `/auth/login` alone (issue
  #489).
- **Trusted devices** (`auth/services/TrustedDeviceService.kt`) let a verified device skip the TOTP
  step. `trust()` issues a random token, stores only its hash via `TrustedDeviceRepository`, and
  sets a `trusted_device` cookie scoped to `path=/private/v1/auth`; `isTrusted()` re-hashes the
  incoming cookie to look the device up. Managed through `GET`/`DELETE /auth/trusted-devices`.
  Skipping TOTP is the whole point, so treat any change here as a change to the second factor. An
  administrator's TOTP reset deletes every trusted device of the account in the same transaction
  (`UsersAdminRepository.resetTotp`), since a cookie issued for the old authenticator must not skip
  the new one (issue #623).
- **Google OAuth** (`auth/security/GoogleLogin{Success,Failure}Handler.kt`,
  `GoogleLinkTokenStore.kt`). The success handler first requires the OIDC attribute `email_verified` to be
  the boolean `true`; anything else (absent, `false`, a string) is the same `oauth_failed` redirect as any
  other Google failure and provisions, logs in and links nothing, so an unverified address can never claim
  or link a local account's email. When a Google account's email already belongs to a local account, the
  success handler does **not** log the user in — it issues a short-lived link token from the
  in-memory `GoogleLinkTokenStore` and redirects to `/login?error=email_in_use&linkToken=…`, which
  is the client's `link` step. `POST /auth/google/link` consumes that token with the account's
  password and funnels through `establishSession` like every other login path. Linking converts the
  account to Google-synced (`password_hash` cleared, no TOTP on later Google logins), which is why the
  link request is a second-factor check too: an account with TOTP enabled must also send `totpCode`
  (unless the device is trusted or `TOTP_REQUIRED` is off), verified through the same `verifyTotpCode`
  and `TotpAttemptLimiter`/`IpAttemptLimiter` counters as `/auth/login`. The store is
  in-memory, so pending links do not survive a restart and do not work across instances.
- **The `prod` and `railway` profiles use `server.forward-headers-strategy: native`, not `framework`** (issue #207). With `framework` the forwarded scheme is applied by a servlet filter inside the application, which is too late for Tomcat's own session cookie: `JSESSIONID` came out without `Secure` behind the proxy while `ResponseCookie.secure(servletRequest.isSecure)` (the trusted-device cookie) was already right. `native` makes Tomcat's `RemoteIpValve` apply `X-Forwarded-Proto` before anything reads the request, so both cookies are `Secure` exactly when the proxy reports https, and the compose stack on plain `http://localhost` still gets cookies without it. The valve only trusts the header from internal addresses, and its default covers Docker's bridge network and Railway's private IPv6 range, so no `internal-proxies` override is needed. `SecureCookiesTest` pins both cookies against a real server.
- **Attempt limiting** (issue #209) has two layers on one `AttemptLockoutTracker` with escalating
  lockouts. `LoginAttemptLimiter` and `TotpAttemptLimiter` are keyed by **email and client address**
  (`AttemptKeys.of`, `email|ip`), so an attacker can only lock their own address out of an account,
  never the account's owner; the settings are `investlog.security.login.*` and `totp.*`. A
  second, per-address limiter, `IpAttemptLimiter` (`investlog.security.ip-lockout.*`, default 20
  failures inside a 15 minute `failure-window`), counts **every** failed login and failed TOTP
  code, including attempts against unknown emails, which is what catches one password sprayed across
  many accounts. It is never cleared by a success, otherwise an attacker could reset it with a login
  to their own account, and its failures expire after the window because it is not tied to one
  account. A locked address gets the same 429 `too_many_login_attempts` the per-account lockout
  returns. The trade-off: a distributed attack on one account from many addresses is no longer slowed
  by the per-account lockout, only by each address's own limit. An admin's TOTP or password reset
  clears every key of that email (`clearAllFor`), whatever address it came from.
- **Registration is rate-limited per address and size-bounded.** `POST /auth/register` is anonymous and
  each call runs a bcrypt hash, an insert and the mail fan-out to the admins, so
  `RegistrationAttemptLimiter` (`investlog.security.registration-limit.*`, default 10 registrations
  inside a 1 hour `failure-window`, then a 15 minute lockout with the same escalation) counts **every**
  registration from an address, successful or not, and answers 429 `too_many_registration_attempts`
  once it is over. It reuses `AttemptLockoutTracker`; the test profile raises the limit so suites that
  register many users are unaffected. `RegisterRequest` caps `name` at 100, `email` at 254 and
  `password` at 128 characters, and `name` may not contain control characters (issue #626). Text that
  reaches a log line from a user (the mail subject and recipients in `MailSender`) goes through
  `String.sanitizedForLog()`, so a name stored before that rule cannot split a log record either.
- **Password recovery by email** (`auth/services/PasswordRecoveryService.kt`, issue #669) is two public endpoints. `POST /auth/forgot-password` always answers 202 with no body, so it never tells whether an account exists: an unknown email, a Google account, `AdminAccount.EMAIL` and an instance where recovery is not available all store and send nothing. `POST /auth/recover-password` answers 204, or the same 400 `invalid_token` for an unknown, used or expired token, one combined with another email, and one for a Google or main administrator account. `GET /auth/config` reports `passwordRecoveryEnabled` (`PasswordRecoveryService.isAvailable()`: sending enabled, settings complete, demo mode off).
  - Both paths load the account through `UserRepository.findByEmailIgnoringCaseForUpdate`, which ignores case and surrounding spaces, prefers the exact match and **locks the user's row**. The lock is what makes parallel requests create a single link inside the 5-minute interval, and what keeps a recovery from racing a Google link; login keeps the exact `findByEmail`.
  - `system.password_recovery_attempts` stores only the token's SHA-256 (`SecureTokens`, shared with `TrustedDeviceService`), valid for 3 hours. `markAsUsed` is a single conditional `UPDATE`, so a token works once even when used twice at the same time, and a successful recovery then cancels the account's other unused links (`cancelUnusedOf`). The e-mailed link is `/recover-password#token=…&email=…`: browsers never send what follows the `#`, so the token reaches neither an access log nor a `Referer` header.
  - The new password goes through `UserRepository.updatePasswordHash` (ends every session) and `LoginAttemptLimiter.clearAllFor` with the stored email. TOTP, trusted devices and the account status stay as they were, and no session is issued.
  - `RecoveryAttemptLimiter` (`investlog.security.recovery-limit.*`, `RECOVERY_LIMIT_*`, default 10 requests per address inside a 1 hour window, then a 15 minute lockout with the usual escalation) counts every `forgot-password` call before anything else and answers 429 `too_many_recovery_attempts`.
  - **The raw token and its link are never logged.** Spring logs parsed request bodies and published events through `toString()`, so `RecoverPasswordRequest` and `MailMessage` override it to leave out the token, the password and the template variables. Keep those overrides, and never add the link to a log line.
- **`ClientIpResolver` decides which address that is.** It builds the chain of `X-Forwarded-For`
  entries plus `remoteAddr` and takes the entry `investlog.security.client-ip.trusted-proxy-count`
  positions before the end: `0` by default (compose) and `1` on the `railway` profile (the Railway
  edge in front of nginx). Only `remoteAddr`, as `RemoteIpValve` resolved it under
  `forward-headers-strategy: native` (see above), is trustworthy — any leftover `X-Forwarded-For`
  entries are client-controlled. On the compose stack an attacker whose peer address nginx sees as
  internal (a LAN, Docker-network or VPN/Tailscale client) could prepend a forged `X-Forwarded-For`
  entry that the valve would otherwise walk back to and adopt, becoming the `email|ip` lockout bucket
  (issue #602). So `application-prod.yaml` sets `server.tomcat.remoteip.remote-ip-header:
  X-Real-IP`: nginx overwrites `X-Real-IP` with the real peer (`proxy_set_header X-Real-IP
  $remote_addr`, a single value the client cannot forge), the valve resolves the client from that
  header alone, and with the count at `0` the resolver returns it as `remoteAddr`. The `railway`
  profile keeps `remote-ip-header: X-Forwarded-For` with `trusted-proxy-count: 1`, because there the
  edge — not nginx — appends the client, and `X-Real-IP` would only ever carry nginx's view of the
  edge.
- Jackson 3 (Spring Boot 4): inject `tools.jackson.databind.json.JsonMapper`, not
  `tools.jackson.databind.ObjectMapper` — Spring auto-configures a `JsonMapper` bean as the
  concrete JSON mapper; `ObjectMapper` is now a more generic base type not meant for direct
  injection. Needed anywhere you serialize a response body by hand outside the normal
  controller/`ProblemDetail` pipeline (e.g. `SecurityConfiguration`'s `AccessDeniedHandler`).
- **Every `BigDecimal` in a request body is bounded twice** (issue #632). `BoundedBigDecimalDeserializer`, registered by `JacksonConfiguration`, rejects any number whose precision or absolute scale exceeds 64 with a 400 at parse time, because Jackson's `maxNumberLength` caps the text length and not the exponent, so `1E50000000` would otherwise reach `setScale`/`add` inside a `@Transactional` method. Each `BigDecimal` payload field also carries `@BoundedAmount` (`@Digits(15, 8)`: amounts, fees, taxes, values, fee rates, percentages) or `@BoundedUnitValue` (`@Digits(15, 18)`: quantities, unit prices, exchange rates), both in `shared/validation`. A new `BigDecimal` request field gets one of the two; `BoundedDecimalRequestBodyTest` lists the fields.

### Stack

- Kotlin 2.4.10 / Spring Boot 4.1.1, JVM 25 toolchain. Root package: `br.com.investlog.server`.
- Web: `spring-boot-starter-webmvc` (servlet MVC, not WebFlux).
- Persistence: PostgreSQL via `spring-boot-starter-jooq` + `spring-boot-starter-liquibase`. The
  full schema — `system`/`finances` Postgres schemas, `system.users`, the `finances` portfolio
  tables (wallets, stock/crypto/fund holdings + lots/contributions, type lists, currency rates),
  the `finances.wallet_kind` enum, and the `finances.holdings_overview` regular VIEW
  (so writes are immediately reflected) — is
  defined in `src/main/resources/db/changelog/db.changelog-master.xml` and applied
  automatically by Liquibase on startup. `application.yaml` configures `spring.liquibase.*`
  (tracking tables renamed to `database_changelog`/`database_changelog_lock`);
  `application-prod.yaml` adds `spring.datasource.*` via `DB_HOST`/`DB_PORT`/`DB_NAME`/
  `DB_USER`/`DB_PASSWORD` env vars; `application-dev.yaml` relies on `spring-boot-docker-compose`
  auto-detection.
- jOOQ codegen (`org.jooq.jooq-codegen-gradle` official plugin, configured in `build.gradle.kts`)
  generates Kotlin sources for the `system`/`finances` schemas into
  `build/generated-sources/jooq/main` (package `br.com.investlog.server.jooq`, gitignored) as
  part of `compileKotlin` — see `jooqCodegen`/`startJooqDb`/`stopJooqDb`. `shared/security/UserRepository` is the first consumer, querying
  and updating `system.users` via the generated `USERS` table.
- `jackson-module-kotlin` for Kotlin-aware JSON (de)serialization. `kotlin-reflect` is on the
  classpath for frameworks that need it (jOOQ/Jackson/Spring).
- `kotlin-logging-jvm` (`io.github.oshai:kotlin-logging-jvm`) for structured, Kotlin-idiomatic
  logging via `KotlinLogging.logger {}` (SLF4J-backed).
- Other starters: `actuator`, `cache` (Caffeine), `mail`, `security`, `oauth2-client` (Google
  login), `validation`.
- `spring-data-commons` provides `Pageable`/`Page`/`PagedModel` and the MVC argument-resolver
  auto-configuration for paginated collection endpoints (default page size 20, configured via
  `spring.data.web.pageable.default-page-size`).

### Testing

- JUnit 5 (`useJUnitPlatform()`, `maxParallelForks = 4`) + `kotlin-test-junit5`. Forks are capped
  (rather than using all available processors) to avoid Docker/Testcontainers connection-pool
  contention when many forks start a Postgres container at once.
- `TestcontainersConfiguration` (`src/test/.../TestcontainersConfiguration.kt`) registers a
  Postgres `@ServiceConnection` testcontainer; `BaseIntegrationTest` imports it for
  `@SpringBootTest` and carries `@DirtiesContext(classMode = AFTER_CLASS)` so
  each test class gets its own fresh container/schema — controller test classes assert exact row
  counts assuming a clean table at class start, and the Spring test-context cache would otherwise
  share one container/database across classes with identical `@SpringBootTest` config.
- `RestClientTestConfiguration` / `AdminSessionCookieInterceptor`
  (`src/test/.../AdminSessionCookieInterceptor.kt`, imported by `BaseIntegrationTest` alongside
  `TestcontainersConfiguration`) auto-authenticates every `RestTestClient` request as the seeded
  admin (it injects the admin session cookie into any request that carries no `Cookie` header), so
  test classes don't need to log in explicitly. To test a non-admin or unauthenticated path, capture
  that user's own session cookie through a real login/TOTP-verify call and pass it with
  `.header("Cookie", cookie)` — the explicit header is what short-circuits the injection.

#### Coverage

Kover (`org.jetbrains.kotlinx.kover`) measures the suite and `koverVerify` enforces floors on it. CI's `Run server tests` step runs `./gradlew koverXmlReport koverVerify` instead of `test`, because both tasks run the suite themselves, so a coverage drop fails the build.

**The generated jOOQ sources are excluded.** `kover.reports.filters.excludes` removes `br.com.investlog.server.jooq`, the codegen output under `build/generated-sources/jooq/main`. Left in, the line figure drops by about 21 points on the trial run: a swing caused entirely by generated table and record classes nobody wrote and nobody should test. The exclusion lives in the shared filter, so the XML report, the HTML report and `koverVerify` all measure the same set. Nothing else is excluded.

**Enforced floors** (`kover.reports.verify` in `build.gradle.kts`): LINE 98, INSTRUCTION 97, BRANCH 80. Kover 0.9.9 can only bound those three units, so METHOD (99% when the floors were last raised) is reported in the XML and HTML reports but not enforced.

**The floors only ever go up.** A PR may raise a number, never lower one; lowering a floor is what a coverage regression looks like in a diff. The floors sit at what the suite achieves, so a feature PR that adds a meaningful amount of untested production code goes red: ship the tests with the feature.

**BRANCH sits lower than the other units** because a large share of the missed branches are the Kotlin compiler's own null checks on `?:` and `?.` in the repository mapping code, not decisions anyone wrote. Raise it by covering the branches that are real decisions, not by chasing the intrinsic ones.

### Packaging

`bootJar` is configured with layered jars (`dependencies`, `spring-boot-loader`,
`snapshot-dependencies`, `application`), output as `server.jar`. `bootBuildImage` targets
JVM 25, builds on BellSoft's Alpaquita Linux builder (`bellsoft/buildpacks.builder:musl`) for a
smaller musl-based image, and produces `investlog/server:v<version>`.
