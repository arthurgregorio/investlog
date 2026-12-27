# API layer and domain types

| File | Endpoints |
|------|-----------|
| `wallets.ts` | `GET/POST/PATCH/DELETE /wallets` |
| `holdings.ts` | `GET /holdings`, `GET /holdings/report`, `GET /holdings/report/pdf` (`downloadReportPdf`: a blob plus the file name from `Content-Disposition`, `null` on a `204`, cancellable through an `AbortSignal`), stock/crypto/fund CRUD + lots/contributions, `getIssuers` (`GET /holdings/issuers`, the user's fund issuers for the autocomplete), `updateHoldingDetails` (`PUT …/details`: name, type, segment, class and, for funds, maturity date, fee rates, issuer, liquidity and FGC coverage, all replaced at once, `null` clears; declared `inlineErrorStatuses: 'any'`, the dialog shows the error), and each holding's history a page at a time (`GET …-holdings/{id}/ledger`) |
| `overview.ts` | `GET /overview`, `GET /overview/series` (one point per calendar month, with `result` and `marketValued`), `GET /overview/month` (the "Neste mês" card) |
| `fixedIncome.ts` | `GET /fixed-income` (the Renda fixa page: issuers, totals and the funds behind the maturity ladder) |
| `walletDetail.ts` | `GET /wallets/{id}/detail` (the per-wallet dashboard payload) |
| `walletMoves.ts` | `POST /wallets/{id}/moves` (relocate holdings) |
| `walletLedger.ts` | `GET /wallets/{id}/ledger` (every event of a wallet, paginated) |
| `strategies.ts` | `GET`/`POST /strategies`, `PATCH`/`DELETE /strategies/{id}`, `PUT /strategies/{id}/classes`, `GET`/`POST /strategy-classes/{id}/holdings`, `PUT /strategy-classes/{id}/targets`, `GET /strategies/{id}/allocation` and `GET /strategies/{id}/contribution-plan?amount=` (#521); a holding's own class goes through `holdingsApi.updateHoldingDetails` |
| `goals.ts` | `GET`/`PUT`/`DELETE /strategies/{id}/goal` (#812). `GET` answers `{"goal": null}` without a goal and otherwise the goal with its progress beside it; `PUT` answers the bare goal, so the store reloads after saving. Every goal amount is in reais, never the display currency |
| `cash.ts` | `POST`/`DELETE /wallets/{id}/cash-transfers`, `POST`/`DELETE /wallets/{id}/cash-withdrawals`, `GET /cash-reconciliation`, `POST /wallets/{id}/cash-reconciliation` |
| `results.ts` | `GET /results` (paginated), `GET /results/summary` (realised totals), withdrawal `POST`/`DELETE` |
| `reinvestments.ts` | `POST /reinvestments` (exit one holding into another), `GET /reinvestments` (history) |
| `income.ts` | stock income (#687): `GET /income` (paginated), `GET /income/holdings`, `POST /income` (a list, all or nothing, with `lineErrors[].index` on a 400), and `POST`/`PUT`/`DELETE /wallets/{id}/stock-holdings/{id}/income`. Every failed `post`/`put` is shown by its form; a failed delete is toasted |
| `assetTypes.ts` | `GET/POST/PUT/DELETE /holding-types` (each type carries the `kinds` it applies to; `GET` takes an optional `kind`) and `/segments` |
| `rates.ts` | `GET /currency-rates`, `PUT /currency-rates/{code}` |
| `auth.ts` | `POST /auth/login`, `/register`, `/totp/enroll`, `/totp/verify`, `/google/link`, `/forgot-password`, `/recover-password`, `GET /auth/session`, `/auth/config`, `POST /auth/logout`, `GET`/`DELETE /auth/trusted-devices` |
| `usersAdmin.ts` | `GET /users`, `PATCH /users/{id}/approve`\|`block`\|`unblock`\|`role`\|`totp-reset`\|`password`, `DELETE /users/{id}` (admin-only) |
| `profile.ts` | `GET`/`PATCH /profile`, `PATCH /profile/password`, `GET`/`PUT /profile/notifications` (the notification preferences, plus whether email is configured) |
| `configurations.ts` | `GET /configurations`, `PATCH /configurations/{key}` (runtime feature toggles) |
| `mailSettings.ts` | `GET`/`PUT /mail-settings` (the SMTP settings; the password is write-only and the response only says `passwordSet`), `PATCH /mail-settings/enabled`, `POST /mail-settings/test` (admin-only) |
| `stockPriceSync.ts` / `cryptoPriceSync.ts` | `POST /stock-price-sync`, `POST /crypto-price-sync` (admin-only manual triggers) |

An error is toasted by `client.ts` unless the request says its screen shows it: `inlineErrorStatuses` lists those statuses (or `'any'`), and `answersUnauthorized` marks a sign-in form whose 401 is an answer rather than a dead session. Declare both where the function is defined, never as an address list in the interceptor, and check that every caller renders the error. A read that only some callers report takes an `ErrorDisplay` argument (`api/errorDisplay.ts`), and each caller with a `LoadError` passes `FAILURE_SHOWN_ON_SCREEN`. The wallets, rates, asset types and segments, strategies, goals and overview summary stay toasted even where a screen also shows `LoadError`, because other callers show nothing.

`src/api/**` is excluded from the measured set. Every file there is a one-line axios call with no
branching, already exercised through the store tests that mock it, so measuring it only drags the
global number down without saying whether the client works. The other exclusions are test files,
`src/test/**`, `src/main.ts` and `src/types.ts`.

## Domain types (`src/types.ts`)

- `WalletKind` = `'stocks' | 'crypto' | 'funds'`.
- `WalletResponse` — wallet from API with `holdingCount` and `totalInvested`.
- `HoldingRow` — paginated row from `GET /holdings` (summary only, no lots).
- `StockHoldingDetail` / `CryptoHoldingDetail` / `FundHoldingDetail` — full holding fetched
  lazily when a holding's drawer opens from the investments table. It carries no history, only the
  figures computed from it (`HoldingHistorySummary`: `movementCount`, `firstPurchaseDate`,
  `realizedProfit`; stocks add `incomeTotal` and `lastIncomeType`).
- `Slice<T>` — Spring `Slice` envelope of a list loaded while scrolling (`content`, `number`, `last`, no
  totals), used by `HoldingLedgerEntry`; a list with a pager keeps `PagedResponse<T>`.
- `PortfolioSummary`, `KindSummary`, `SeriesPoint` — overview endpoint shapes.
- `AssetType` (a segment), `HoldingType` (`AssetType` plus the `kinds: WalletKind[]` it applies to), `CurrencyRate` — settings endpoint shapes. Every holding detail type carries `typeId`, `typeName`, `segmentId` and `segmentName` (nullable on crypto, where the type is optional).
- `PagedResponse<T>` — Spring `PagedModel` envelope: `{ content, page: { size, number, totalElements, totalPages } }`.
- `IncomeType` = `'DIVIDEND' | 'INTEREST_ON_EQUITY' | 'DISTRIBUTION'` (labels in `utils/incomeLabels.ts`), with `IncomeRow`, `IncomeHolding`, `IncomeValues` and `IncomePayment`.
- `UserStatus` = `'PENDING' | 'APPROVED' | 'BLOCKED'`; `SessionResponse` (`name`, `email`, `role`,
  `status`) and `UserAdminResponse` (adds `id`, `authProvider`, `totpEnabled`) are the auth-facing
  shapes — see `components/auth/CLAUDE.md`.
