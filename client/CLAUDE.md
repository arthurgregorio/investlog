# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Commands

Node 24.15 or newer is required (`engines.node` in `package.json`); `vitest` and `jsdom` refuse
older runtimes.

```bash
npm install
npm run dev        # dev server at http://localhost:8081
npm run build      # vue-tsc --noEmit -p tsconfig.app.json, then vite build (fails on type errors)
npm run preview    # preview the production build
npm run type-check # vue-tsc --noEmit -p tsconfig.app.json only
npm run test       # vitest in watch mode — hangs a non-interactive shell, don't use it in scripts
npm run test:run   # vitest run (single pass, what CI runs)
npm run test:coverage # vitest run --coverage (v8, writes client/coverage/)
npm run lint       # eslint . --fix
npm run lint:css   # stylelint over src/**/*.css and the <style> blocks of src/**/*.vue
```

**Prettier runs on touched files only.** `src/` is not prettier-clean, so never run
`prettier --write src/` or the `npm run format` script that wraps it: on #345 it rewrote ~160
unrelated files that had to be undone by hand. Format only the files you changed (`npx prettier --write <files>`).
If a touched file was already unformatted at `HEAD`, keep only your own hunks formatted rather than
reformatting the whole file.

Code style is enforced by `.prettierrc.json` (no semicolons, single quotes, trailing commas) and
`eslint.config.js` (Vue + TypeScript + Prettier, flat config). Point WebStorm's formatter at
Prettier (Settings → Languages & Frameworks → JavaScript → Prettier → set package path, enable
"On code reformat" and "On save") so `Ctrl+Alt+L` applies the same rules as `npx prettier --write`
and `npm run lint`, one file at a time; the touched-files-only rule above applies to it too.

`tsconfig.app.json` has `strict`, `noUnusedLocals` and `noUnusedParameters` enabled,
so unused imports/variables fail `npm run build` / `npm run type-check`.

**TypeScript stays on the 6.0 line.** TS 7 is not usable here: it stopped exporting
`typescript/lib/tsc`, which crashes `vue-tsc` 3, and typescript-eslint refuses to load under it
(its peer range is `>=4.8.4 <6.1.0`). TS 6.0 is the line both tools support. Relatedly,
`tsconfig.app.json` carries no `baseUrl` — TS 6 hard-errors on it (TS5101) and the `@/*` path
alias does not need one, so don't re-add it.

## Tests

**Test files end in `.test.ts` — never `.spec.ts`.** `vite.config.ts` pins `test.include` to
`src/**/*.test.ts`, so a file with any other suffix is silently never run. Tests are **co-located**
next to the code they cover; there are no `__tests__/` directories and none should be added.

`src/test/setup.ts` runs before every file (`test.setupFiles`) and does the bootstrapping no test
should repeat: it installs Buefy into `@vue/test-utils`' global config, and clears `document.body`
after each test because Buefy's `append-to-body` components teleport outside the wrapper. Don't
pass `Buefy` in a mount's `global.plugins` — it is already there.

Pinia has one rule that decides itself:

| The test | Uses |
|----------|------|
| mounts a component | `createTestingPinia()` from `@pinia/testing`, passed in `global.plugins` |
| exercises a store or composable directly | `setActivePinia(createPinia())` |

`createTestingPinia()` stubs every action by default, which is what a component test wants — the
actions become spies to assert on and no API call escapes. Pass `{ stubActions: false }` only when
the component's behaviour under test *is* the real action running (`TrustedDevicesModal.test.ts`
and `LoginView.test.ts` are the two cases).

Assert on rendered output, emitted events and user interactions — never on `wrapper.vm` or private
methods, which couple the test to the implementation and break on refactor. No snapshot-only tests:
a snapshot nobody reads passes while the feature is broken.

Coverage is measured with `npm run test:coverage` (v8 provider, report in `client/coverage/`) and
**enforced**: `coverage.thresholds` in `vite.config.ts` sets a floor for statements, lines,
functions and branches, and CI's client `Test` step runs `npm run test:coverage`, so a PR that
drops any of the four below its floor fails the build. The floor today is **98% statements, 99%
lines, 97% functions and 97% branches** (the suite reaches 98.44 / 99.14 / 97.37 / 97.53), and every
file under `src/views/` is above 80% statements.

`src/api/**` is excluded from the measured set. Every file there is a one-line axios call with no
branching, already exercised through the store tests that mock it, so measuring it only drags the
global number down without saying whether the client works. The other exclusions are test files,
`src/test/**`, `src/main.ts` and `src/types.ts`.

**The ratchet:** a PR may raise these numbers but never lower them. A PR that adds tests sets each
threshold to the whole-percent value (rounded down) its own `npm run test:coverage` run reports; a
PR that changes nothing about coverage leaves the numbers alone. The only way to make a coverage
regression pass CI is to lower a threshold, and a PR never does that. Set each floor to what the suite
actually reaches, not to a round target: Vue templates are dense with defensive `?.` and `?? 0`
fallbacks that v8 counts as branches and no realistic test drives both sides of, so branches is the
metric to watch when a new view lands.

## Coding Conventions

**No abbreviated names** — use full descriptive names for variables, props, loop iterators,
and composable locals. Examples:

| Avoid | Use instead |
|-------|------------|
| `w in wallets` | `wallet in wallets` |
| `h in holdings` | `holding in holdings` |
| `qty`, `pct`, `amt` | `quantity`, `percentage`, `amount` |
| `baseCurrency` shorthand `base` | always `baseCurrency` |

## Styling

**Prefer Bulma classes and helpers; add custom CSS to `styles.css` only for what Bulma cannot express, and keep it minimal.** Reach for the Bulma 1.x helpers first: flex and alignment (`is-flex`, `is-justify-content-center`, `is-align-items-center`), colour (`has-text-info`, `has-text-grey`, `has-background-info-light`, and `has-text-info-on-scheme` for text that must stay readable on the page background in both themes), typography, size and spacing, plus the Buefy props that map onto them (`b-icon`'s `type="is-info"` and `size`). Colour custom rules with Bulma's CSS variables (`--bulma-info-on-scheme`, `--bulma-border`) rather than new hard-coded hex values, so they follow the theme without a dark-mode override.

**No inline `style` for static values.** A `style="…"` attribute or a `:style` binding whose value never changes belongs in a class: a Bulma helper first (`is-flex`, `is-gap-1`, `m-0`, `is-relative`, `has-text-weight-bold`), otherwise a modifier class in `styles.css` (`.modal-card.is-wide`). Modal forms lay out with Bulma's Smart Grid: `fixed-grid has-2-cols` around a `grid is-gap-2`, with `cell is-col-span-2` on full-width fields and `cell is-col-span-2-mobile` on half-width ones so they stack on phones. The fixed grid's own `-mobile` column counts are container queries, so they would always fire inside a modal. A `:style` binding is only for values computed at runtime: accent colours from data and chart dimensions from props.

**Form layouts are optimized, in modals and pages alike.** Short related fields share a row (Data + Valor, Carteira de destino + Câmbio) and the grid fills evenly: no field alone on a full-width row when it could pair, and no half-width field left alone. A field that only sometimes applies stays visible but disabled (Câmbio on a same-currency transfer), so the layout never shifts. Field explanations never go under an input as `b-field` `message` help text, which makes grid rows uneven; put them in a `b-tooltip` on a small `information-outline` icon in the label, and keep the space under a field for validation errors only. A notice that applies to the whole page (demo mode) appears once at page level, not repeated per section. Before calling UI work done, look at the rendered form at a 1500px desktop width, including its disabled and empty states.

**`<style scoped>` is for CSS that is specific to a single component.** A rule goes in a component's scoped block only when that component is its sole user. Never put scoped styles in a route view, and never use them for anything application-wide: a rule needed by two or more components stays in `styles.css` (or becomes a shared component) so it is written once and not duplicated across scoped blocks. Buefy-rendered children inside a component are reached with `:deep()`. Theme tokens always stay in `theme.css`; Bulma overrides and print rules always stay in `styles.css`. A component keeps the SFC order `<script>`, `<template>`, `<style>`.

**The CSS conventions, enforced by `npm run lint:css` (`stylelint.config.js`, run in CI):**

- Bulma helpers first; custom CSS only for what Bulma cannot express.
- No inline `style` for static values; a static value is a class.
- No `!important` (`declaration-no-important`). Win on specificity or source order instead.
- No hex colour outside the theme tokens (`color-no-hex`). Every token lives in `src/assets/theme.css`, the one file the config exempts from that rule; everything else references a token or a Bulma variable.
- Never redefine a Bulma class name (`.content`, `.navbar`, `.card`, `.tag`); give a custom rule its own name.
- No global `.button` rule (see **Buefy/Bulma gotchas** below).
- No duplicate selectors, no descending specificity, no id selectors, and class names in kebab-case.

`src/assets/theme.css` holds the `:root`, `[data-accent]` and `[data-theme]` token blocks and is imported in `main.ts` right before `styles.css`, so the tokens come first in the cascade. A new token goes there, never into `styles.css`.

## Architecture

InvestLog is a manual (PT-BR) investment logbook: stocks and FIIs, crypto and funds, entered by
hand. Stock/FII `current_price` is auto-updated hourly server-side during B3 trading hours via
brapi.dev; funds remain fully manual with no live market feed. Either way the manual price-edit
flow keeps working as an override. Stack: Vue 3 `<script setup>` + TypeScript 6, Pinia 4,
Vue Router 5, Vite 8, Vitest 5, ESLint 10. Path alias `@` → `src/`.
Backend: Spring Boot 4 / Kotlin at `http://localhost:8080`,
proxied via `/private` by Vite dev server.

The UI was ported pixel-for-pixel from a Claude Design React/Babel prototype handoff. `src/assets/styles.css`
is that ported CSS spec (Tabler visual language) and holds every custom rule shared across
components, with the theme variables in `src/assets/theme.css`; a rule specific to one component
belongs in that component's scoped style (see **Styling** above). What Bulma already expresses does not belong in either place.

### API layer (`src/api/`)

All HTTP calls go through axios — `src/api/client.ts` creates the instance with
`baseURL: '/private/v1'` and an error interceptor that shows a Buefy toast on failure.

| File | Endpoints |
|------|-----------|
| `wallets.ts` | `GET/POST/PATCH/DELETE /wallets` |
| `holdings.ts` | `GET /holdings`, `GET /holdings/report`, `GET /holdings/report/pdf` (`downloadReportPdf`: a blob plus the file name from `Content-Disposition`, `null` on a `204`, cancellable through an `AbortSignal`), stock/crypto/fund CRUD + lots/contributions, `updateFundMaturityDate` (`PUT …/maturity-date`, `null` clears it), and each holding's history a page at a time (`GET …-holdings/{id}/ledger`) |
| `overview.ts` | `GET /overview`, `GET /overview/series` (one point per calendar month, with `result` and `marketValued`), `GET /overview/month` (the "Neste mês" card) |
| `walletDetail.ts` | `GET /wallets/{id}/detail` (the per-wallet dashboard payload) |
| `walletMoves.ts` | `POST /wallets/{id}/moves` (relocate holdings) |
| `walletLedger.ts` | `GET /wallets/{id}/ledger` (every event of a wallet, paginated) |
| `strategies.ts` | `GET`/`POST /strategies`, `PATCH`/`DELETE /strategies/{id}`, `PUT /strategies/{id}/classes`, `GET`/`POST /strategy-classes/{id}/holdings`, `PUT /strategy-classes/{id}/targets`, `GET /strategies/{id}/allocation` and `GET /strategies/{id}/contribution-plan?amount=` (#521); a holding's own class goes through `holdingsApi.updateHoldingClass` (`PUT …/class`) |
| `cash.ts` | `POST`/`DELETE /wallets/{id}/cash-transfers`, `POST`/`DELETE /wallets/{id}/cash-withdrawals`, `GET /cash-reconciliation`, `POST /wallets/{id}/cash-reconciliation` |
| `results.ts` | `GET /results` (paginated), `GET /results/summary` (realised totals), withdrawal `POST`/`DELETE` |
| `reinvestments.ts` | `POST /reinvestments` (exit one holding into another), `GET /reinvestments` (history) |
| `income.ts` | stock income (#687): `GET /income` (paginated), `GET /income/holdings`, `POST /income` (a list, all or nothing, with `lineErrors[].index` on a 400), and `POST`/`PUT`/`DELETE /wallets/{id}/stock-holdings/{id}/income`. The interceptor does not toast a 400 or 409 on a `post`/`put`, which the form shows inline through `refusalMessage`; a refused delete is toasted |
| `assetTypes.ts` | `GET/POST/PUT/DELETE /holding-types` (each type carries the `kinds` it applies to; `GET` takes an optional `kind`) and `/segments` |
| `rates.ts` | `GET /currency-rates`, `PUT /currency-rates/{code}` |
| `auth.ts` | `POST /auth/login`, `/register`, `/totp/enroll`, `/totp/verify`, `/google/link`, `/forgot-password`, `/recover-password`, `GET /auth/session`, `/auth/config`, `POST /auth/logout`, `GET`/`DELETE /auth/trusted-devices` |
| `usersAdmin.ts` | `GET /users`, `PATCH /users/{id}/approve`\|`block`\|`unblock`\|`role`\|`totp-reset`\|`password`, `DELETE /users/{id}` (admin-only) |
| `profile.ts` | `GET`/`PATCH /profile`, `PATCH /profile/password`, `GET`/`PUT /profile/notifications` (the notification preferences, plus whether email is configured) |
| `configurations.ts` | `GET /configurations`, `PATCH /configurations/{key}` (runtime feature toggles) |
| `mailSettings.ts` | `GET`/`PUT /mail-settings` (the SMTP settings; the password is write-only and the response only says `passwordSet`), `PATCH /mail-settings/enabled`, `POST /mail-settings/test` (admin-only) |
| `stockPriceSync.ts` / `cryptoPriceSync.ts` | `POST /stock-price-sync`, `POST /crypto-price-sync` (admin-only manual triggers) |

### Domain types (`src/types.ts`)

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
  shapes — see **Authentication & Authorization** below.

### State (`src/stores/`)

Split domain stores — each loads lazily (call `.load()` in `onMounted`, no double-fetch):

| Store | Loads from | Exposes |
|-------|------------|---------|
| `wallets` | `GET /wallets` | `wallets[]`, `walletById(id)`, `refresh()` |
| `holdingsList` | `GET /holdings` | `rows[]`, `page`, `totalElements`, `loadKind(kind, page, { size })` — `size` defaults to 20 and `refresh()` keeps it |
| `overview` | `GET /overview` + `/overview/series` + `/overview/month` | `summary`, `series`, `month`, `refresh()` |
| `walletDetail` | `GET /wallets/{id}/detail` | `detail`, `load(walletId)`, `refresh()`, `reset()` |
| `walletMoves` | `POST /wallets/{id}/moves` | `move(originWalletId, payload)` only, with no state of its own |
| `walletLedger` | `GET /wallets/{id}/ledger` | `rows[]` for one wallet, `totalElements`, `load(walletId, page)`, `refresh()`, `reset()` |
| `strategies` | `GET /strategies` | `strategies[]` (the default "Sem estratégia" last), `defaultStrategy`, `strategyById(id)`, `create`/`rename`/`remove`/`saveClasses`, and `assignHoldings`/`saveTargets`, which reload the list so the counts stay right |
| `results` | `GET /results?resultType=WITHDRAWAL`, `GET /results/summary` | `rows[]` (withdrawals only), `summary`, `load(page, size)`, `loadSummary()` |
| `reinvestments` | `GET/POST /reinvestments` | `rows[]`, `load(page, size)` — a small `size` serves a recent list, the default the full history — and `reinvest(payload)` |
| `income` | `GET /income` | `rows[]` (ten a page), `totalElements`, `load(page, size)`, `refresh()` (steps back a page when it comes back empty), `reset()` |
| `typesList` | `GET /holding-types` + `/segments` | `holdingTypes[]`, `segments[]`, `typesForKind(kind)` (the types whose `kinds` include a wallet kind), CRUD actions |
| `rates` | `GET /currency-rates` | `rates[]`, `baseCurrency`, `upsertRate(...)` |
| `appearance` | `localStorage` (dark, accent cache), `PATCH /profile` (accent) | `dark`, `accent`, `setAccent` (patches, reverts on failure), `syncWithAccount` (called by `TheNavbar` after the profile load; the account wins, except a one-time push of a pre-existing cached accent) |
| `auth` | `GET/POST /auth/*` | `session`, `isAdmin`, `login/register/enrollTotp/verifyTotp/logout/restoreSession` |
| `usersAdmin` | `GET/PATCH/DELETE /users/*` | `users[]`, `approve/block/unblock/changeRole/resetTotp/remove` |
| `configurations` | `GET/PATCH /configurations` | runtime feature toggles (price-sync switches) |
| `mailSettings` | `GET/PUT /mail-settings`, `PATCH /mail-settings/enabled` | `settings`, `loading`, `load()`, `save(request)`, `setEnabled(enabled)` |
| `currency` | `GET /currency-rates` | the display-currency selector's state |
| `trustedDevices` | `GET/DELETE /auth/trusted-devices` | `devices[]`, `load()`, `revoke(id)` |
| `notificationPreferences` | `GET/PUT /profile/notifications` | `preferences` (null until loaded), `loading`, `load()` (refetches every time), `save(request)` (the whole preferences, kept from the response) |

**Pessimistic updates**: every mutation awaits the API response before updating store state.
**Lazy loading**: each store is loaded by the view/component that needs it, in `onMounted`.
Parallel loads within a screen use `Promise.all([store1.load(), store2.load()])`.
**Reset on session end**: every store holding user data has a `reset()` action, and
`stores/resetUserStores.ts` calls all of them when the session ends (logout is an in-app navigation,
not a reload, so nothing else clears them). A new user-data store gets a `reset()` and a line there.

### Components (`src/components/`)

| Directory | Holds |
|---|---|
| `ui/` | Presentational primitives used across views — `AppModal`, `Card`/`CardBody`, `EmptyState`, `FrozenBadge`, `GainChip`, `HoldingSubtitle` (the line under a holding's name: the company name, or for a fund its maturity text, else "Fundo de investimento"), `TickerBadge`, `Avatar`, `SortTh`, `TablePagination` (the `.table-foot` pager every paginated table uses, zero-based `page`/`page-change`), `SegmentedControl` (the app's tray-and-tinted-option toggle, scoped CSS on `--surface-2` and `--primary-soft`), and the `DateInput`/`NumberInput` field wrappers (`NumberInput` is a text field that formats in pt-BR while typing: `mode="cents"`, the default for money, stock prices and percentages, fills two decimals from the right; `mode="decimal"`, for quantities, crypto prices and exchange rates, is typed left to right with up to 8 decimals; it takes a `prefix` or `suffix` addon, ignores `min`/`max`/`step`, so each screen validates its own limits, and its masking lives in `utils/numberInput.ts`) |
| `forms/` | Add/edit modals and their field groups — `AddInvestmentModal`/`AddInvestmentForm`, `CreateWalletModal`, the password modals with `PasswordRequirementHint`, `TrustedDevicesModal` |
| `investments/` | `InvestmentsFilterRail` (the `/investments` left-hand rail, #426: one `<fieldset>` each for Tipo de carteira radios (renamed from "Classe" in #519, so "Classe" only means a strategy class) with per-kind counts from `GET /overview`, Carteiras checkboxes with each wallet's `holdingCount`, Tipo de ativo checkboxes offered only once a wallet kind is selected, since a label like "Ações" can belong to several kinds, and listing only the type labels the user's own active holdings of that kind carry (#548: the view derives them from `GET /holdings/report?kind=`, honouring "Ocultar congelados", and reloads them after every holding change; types are global, so `typesForKind` would offer types only other accounts use), and the "Ocultar congelados" box; a "Limpar" button resets everything but the sort; all props in and events out), `HoldingsTable` with `HoldingsTableRow` (the holdings table shared by `/investments` and `/wallets/:id`) and its satellites — `HoldingDrawer` (the right-hand `b-sidebar` that opens a holding, keeps the modals and the event wiring, and renders the header figures, the stats grid, `HoldingActionsDropdown` behind "Mais ações" and `HoldingLedgerTable`, the movements list with its scoped `.ledger-*` CSS), `AddPositionModal`, `UpdatePriceModal`, `EditHoldingTagsModal`, `EditMaturityModal`, `WithdrawModal`, `MoveHoldingsModal` with `MoveHoldingList`, `ReinvestModal` with `ReinvestDestinationSelect`, `ExportReportModal` (the "Exportar relatório" popup: it requests the server-rendered PDF as soon as it opens, saves it through `utils/saveBlob.ts`, and shows the generating, done, empty and error states; Escape and the backdrop close it only outside the generating state), and the results dashboard's read-only `ReinvestmentsTable` and `WithdrawalsTable`; stock income (#690) is `IncomeModal` (records or edits one payment; with a `draft` it edits a line of the entry list and calls no API), `IncomeTable` (the Resultados table, emitting `edit` and `remove`) and the entry page's `IncomeEntryForm`, `IncomeDraftList` and `IncomeEntrySummary`. The form fields and their validation are `composables/useIncomeFields.ts`, and the draft shape is `utils/incomeDrafts.ts` |
| `charts/` | `AreaChart`, `PatrimonyChart` and `DonutChart`, the Chart.js wrappers (`AreaChart` places each point by its date: it takes ISO `dates`, plots them as day numbers on a `linear` x scale, so missing days keep their width, labels at most six evenly spaced days as dd/MM/yyyy, and interpolates monotonically so the line never leaves the recorded values; when the labels `fmtY` gives its five value ticks would repeat, the axis and the tooltip use `formatFullValue` instead, and a history that moves by less than 4 cents gets an axis padded by 5% of its value, at least 1; it draws an optional second series, `stackedData` in `stackedColor`, filled on top of the first with the y axis stacked only then; `PatrimonyChart` draws own money as an area and own money plus the result as a line whose fill against it is green above and red below, with a dashed, labelled marker at `markerIndex`, and grows to its parent's height); colors and options come from `useChartTheme`, never hard-coded. `AllocationDonut` wraps `DonutChart` for the wallet detail page's per-asset allocation, and `AllocationLegend` is the legend it shares with the overview's `OverviewHealthCard` and `EvolutionCard` (a compact layout, and a `detailed` one with share bars; an entry's optional `hint` wraps its label in a tooltip, and `nameIsMaturity` lets a detailed row wrap the fund's maturity text, on its own line below 680px, so it is never cut off) |
| `overview/` | `OverviewView`'s cards (#555, proposal B of the #553 design pass): `OverviewHealthCard` (patrimônio with its capital próprio / resultado split, then Resultado total and Resultado atual side by side, each explained behind a focusable "?" `b-tooltip` and linking to Resultados or Investimentos), `EvolutionCard` ("Patrimônio mês a mês" on `PatrimonyChart`, the marker at the first `marketValued` month), `ThisMonthCard` (the month's contributions, realized profit, current-result change and movers, each with a muted fallback when its data is missing ("Nenhum aporte", "Sem histórico", and both mover tiles kept in grey), an `EmptyState` when nothing happened, and a price-status strip, amber with "Atualizar" while positions lack a price, green otherwise), and the four equal-height "Onde está o dinheiro" cards: `TypeSummaryCard` (one per wallet kind, fed by `walletKindRows` in `utils/`, emitting `goto-type`, or `create-wallet` for a kind with no wallet) and `CashSummaryCard`. They share the global `.summary-card`, `.type-name`, `.type-value` and `.button.overview-link` rules |
| `users/` | `UserCard` — one `UsersView` card on `EntityCard` with its own "Ações" dropdown, store calls and `useConfirmDialog` confirmations; it emits `reset-password` so the view owns `PasswordResetModal` |
| `wallets/` | `WalletsView`'s `WalletCard` (on `EntityCard`, emitting `open` and `show-investments`) and the dashed `WalletAddCard` tile (emitting `create`); `WalletDetailView`'s `WalletDetailHeader` (identity, figures and the **Ações** dropdown emitting `rename`, `remove`, `move`, `reinvest` and `view-holdings`, above a strip of three `WalletHighlightCard`s with an `up`, `down` or `largest` rail), `WalletPerformanceCard` (the Desempenho chart and delta chips), `WalletDetailTabs` (the tabbed card, investments in its slot), `WalletLedgerTable` (the Movimentações tab, reading the `walletLedger` store), `TransferCashModal` and `WithdrawCashModal` (the two cash dialogs); `CashReconciliationView`'s `CashReconciliationCard` |
| `strategies/` | `StrategiesView`'s pieces (#519): `StrategyRail` (the `.filter-rail` markup with one radio per strategy), `StrategyClassesEditor` (the Classes e metas tab: name, class rows with their target and split summary, the sum tag and progress, "Salvar" only at exactly 100%), `ClassHoldingTargets` (the expanded class's per-holding targets, blanks showing the computed share), `DefaultStrategyPanel` (Sem estratégia, locked, with Não definida's holdings), `ClassHoldingIdentity` (the two name and wallet cells of a class holding), `CreateStrategyModal` and `DistributeHoldingsModal` (moves many holdings between classes on the shared `.move-list` markup). The Alocação tab (#521) is `AllocationSummary` (the Não definida notice and the three KPIs, above the tabs), `ClassAllocationTable` (each class's target, actual, drift tag and money to target) and `ClassAllocationDetail` (the expanded class below the tabs, "Por ativo" or the read-only "Por segmento" donut), all fed by one `GET /strategies/{id}/allocation` the view loads; `PlanHoldingsTable` lists the planner's Sugeridos and Ignorados. Drift and money labels live in `utils/allocationLabels.ts`. The holding-target arithmetic shared by the editor and the card lives in `utils/strategyTargets.ts` |
| `settings/` | The admin settings pieces — `SettingsSection` (the titled card frame with an optional `aside` slot and loading overlay), `CurrencyRateRow` (one rate with its own draft, emitting `commit` only for a rate above zero), `PriceSyncActions` (the manual price-sync buttons) and `TypesView`'s `AssetTypeTable` (with an "Aplica-se a" column of kind tags on the Tipos tab) and `HoldingTypeModal` (the create and edit dialog: a name and the Ações, Cripto and Fundos checkboxes, at least one required) |
| `auth/` | `AuthLayout`, the page shared by `LoginView`, `ForgotPasswordView` and `RecoverPasswordView` (`AuthAside` beside the `auth-card`, with the brand, title and subtitle above the slot), and `BackToLoginButton`; `LoginView`'s steps — `CredentialsStep`, `RegisterStep`, `TotpEnrollStep`, `TotpVerifyStep`, `GoogleLinkStep`, and the shared `TotpCodeInput`; all props in and events out, the flow lives in `useLoginFlow` |
| `layout/` | App shell — `TheTopNav` and `TheNavbar`, rendered once in `App.vue` |
| `icons/` | Inline SVG icon components (`LogoMark`) |

A new component belongs in the directory matching its role, not the view that first happens to need
it. Anything reusable and presentational goes in `ui/` rather than next to its first caller.

### Investments table (`HoldingsTable.vue`)

`InvestmentsView` (#426) lays `InvestmentsFilterRail` beside a card (`.investments-body` / `.investments-main` in `styles.css`, the rail stacking above below 900px) whose head holds the search, one Buefy `b-tag closable` chip per active filter (class, each wallet, each type, "Ocultar congelados") and the result count, above the table. Its `PageHeader` line summarises the positions, wallets and total value from the `overview` store, which the view refreshes on mount and after every holding change; "Exportar relatório" and "Adicionar investimento" sit in the header.

`InvestmentsView` and `WalletDetailView` both render `HoldingsTable`, a plain `.inv-table` fed by the `holdingsList` store's page (Spring `PagedModel`) with `TablePagination` below it; each view keeps its own data loading. Props switch the per-view differences: `show-wallet-column`, `sortable` (with `sort-key`/`sort-direction`; both views sort through `utils/investmentSort.ts`, the wallet page in a local ref that never reaches the URL) and `convert-to-display-currency` (investments converts every figure into the display currency through `useDisplayMoney`; the wallet page shows the wallet's own currency, matching its header). Rows lead with what is read at a glance (#425): the asset (ticker as a `<button>` that opens the drawer, name below), the wallet reference (with `show-wallet-column`) above the type tag, quantity, average price, current price, current value and result; funds show dashes for quantity and both prices. Each row ends with two icon buttons, "+" (registrar compra/aporte, disabled when frozen) and the pencil (atualizar preço/valor), which open `AddPositionModal`/`UpdatePriceModal` straight from the table without opening the drawer. Clicking the row or its ticker opens `HoldingDrawer` for that holding, one at a time, with the row highlighted (`is-current`). The table owns the open holding: the drawer closes on a page change, when it reports `deleted` or `relocated`, and when its holding drops out of `rows`, and stays open on `position-added`; on close, focus goes back to the row's ticker button. A view closes it on its own reloads (filters, tab, route change) through the exposed `closeDrawer()`. Tab changes call `holdingsListStore.loadKind(kind, 0)`.

**The drawer** is a fixed Buefy `b-sidebar` (`right`, `overlay`, `fullheight`, `mobile="fullwidth"`, 600px wide), which Buefy moves to `document.body`. Its own `outside` cancel is not used: Buefy treats every click outside the sidebar content as outside, including clicks in the modals and confirm dialogs the drawer opens, so the drawer closes only from a click whose target is `.sidebar-background`, from its close button, or from Escape, and Escape is off while one of its modals is open. Bulma modals (z-index 40) stack above the sidebar (38–39). The header comes from the row (ticker or fund name, type, wallet and, for stocks, the segment (every kind has both), all read-only tags; current value with `GainChip`; current price), so it shows at once; the actions, the stats grid (quantity, average price, invested, realised result, for stocks only the payments received as `incomeTotal`, first purchase; for funds, invested, first contribution, maturity ("—" without one) and both fee rates) and the movements list wait for `useHoldingDetail` to fetch the detail and the first page. The count beside "Movimentações", the first purchase and the realised result are the detail's own figures, never derived from the loaded pages. Every purchase or contribution in the movements list carries a pencil, for any user, that reopens `AddPositionModal` in edit mode (#427): its `entry` prop prefills date, quantity and price (or the amount), the title becomes "Editar compra"/"Editar aporte", "Salvar alterações" stays disabled until a value differs, a total box shows the new total and, once changed, the previous one, and a server 400 (a lot lowered below what was already sold) lands inline with the dialog left open. It saves through `holdingsApi.updateStockLot`/`updateCryptoLot`/`updateFundContribution` and the drawer refreshes as it does after adding. Dates are plain text; there is no inline date editor any more. Sales, redemptions and reinvestments are not editable. A payment (`INCOME`) reads "Provento", its type (`utils/incomeLabels.ts`), "imposto …" when it has tax and its net amount, with a pencil and a delete button for any user (#690): the pencil opens `IncomeModal` on the entry, and a delete refused by the server is toasted by the api client and changes nothing.

**The movements list is loaded in pages of 10** (#689), newest first as the server sends it. A holding with more than one page has one 44px line below the list: "Carregar mais", a spinner while a page loads, a `b-message` with "Tentar de novo" after a failure, or "Todas as movimentações foram carregadas". `HoldingLedgerTable` watches that line with an `IntersectionObserver` rooted on the drawer's `.sidebar-content`, observing afresh after every change to the list so a line still in view loads the next page, and never after a failure. A failed next page is not toasted (`api/client.ts`). After an entry is added, edited or removed, the detail and every loaded page are reloaded in one request, so the list keeps its length. jsdom has no `IntersectionObserver`: a test with a second page installs `src/test/intersectionObserver.ts`'s stub.

**A frozen holding** (#233) has no text tag. Its row carries `is-frozen` and swaps the ticker square for `FrozenBadge` (`ui/`), a template-only wrapper around `b-icon`: a snowflake coloured by Bulma's `has-text-info-on-scheme` (`--bulma-info-on-scheme`, which already lightens itself in the dark theme), sized to the 36px ticker slot and reusing the `ticker-badge` class for the shape. The ticker stays in the name column. The only custom CSS is one `.inv-row.is-frozen` block in `HoldingsTableRow`'s scoped style, written with that Bulma variable: a faint ice tint and a 3px ice strip as background layers on the `<tr>` (so the hover and open backgrounds still show through), the dashed border on the badge (Bulma has no dashed-border helper), and 65% opacity on the name text, wallet reference and numeric cells. The badge and the actions column stay opaque, so opacity is never put on the `<tr>`. The badge has `title` and `aria-label` "Congelado" and keeps `data-testid="frozen-tag"`; `HoldingDrawer` swaps its ticker square for the same badge and adds a dashed "Posição congelada" note. `WalletDetailView` uses the same row treatment.

**The drawer shows "Nova compra"/"Novo aporte" as its one button and keeps every occasional action behind "Mais ações"** (`HoldingActionsDropdown`, shared by this view and the wallet detail page), grouped under Movimentar (for stocks, frozen or not, "Registrar provento" first, which opens `IncomeModal` with the detail's `lastIncomeType`; then vender/resgatar, reinvestir, mover para outra carteira) and Editar (atualizar preço/valor, editar tags, editar vencimento for funds, congelar/descongelar #237) plus, for admins, remover investimento. "Editar tags" (#455) opens `EditHoldingTagsModal` for every kind: a Tipo select (the `typesForKind` list, preselected from the detail's `typeId`, with a "Sem tipo" option only for a crypto holding that has none yet, since the PATCH cannot clear a type) and a Segmento select with "Sem segmento" (#343); "Salvar" waits for a change and sends only what changed, the type through the holding PATCH (null fields there mean keep) and the segment through `PUT …/segment` (`holdingsApi.updateHoldingSegment(kind, …)`). A frozen holding (`frozen` on `HoldingRow` and the detail types) shows the snowflake badge in the table row and the drawer, and its buy/aporte button is disabled in both; the server answers a buy or a reinvestment into it with a 409 whose `detail` the api client's interceptor already toasts, and `ReinvestModal` does not list frozen holdings as destinations. "Reinvestir" and "Mover" open `ReinvestModal`/`MoveHoldingsModal` with the holding preselected in its own wallet, and the drawer emits `relocated` on success so the table closes it and the parent reloads.

### Routes and their views (`src/router/index.ts`)

`/overview`, `/overview/resultados` (`ResultsDashboardView.vue`), `/overview/resultados/proventos` (`IncomeEntryView.vue`, see **Stock income** below), `/wallets`, `/wallets/conciliar` (`CashReconciliationView.vue`, declared before `/wallets/:id` so it is not read as an id), `/wallets/:id` (`WalletDetailView.vue`), `/investments`, `/strategies` (`StrategiesView.vue`, #519, which opens on the strategy in `?strategy=`) and `/strategies/:id/plan` (`ContributionPlannerView.vue`, #521: the contribution planner, recomputed 300 ms after the amount changes and never recorded) are the main app; `/notifications` (`NotificationsView.vue`, #543) is reached from the avatar menu's "Notificações" item, shown for every auth provider, highlights no top-nav item, and saves each change at once with the whole preferences object, pessimistically (a failed switch is remounted so it shows the saved value again, and the "Ganho mínimo" field saves on blur or Enter and shows a 400 inline); `/settings` redirects to `/settings/price-currencies` (`PriceCurrenciesView.vue`) and
covers `/settings/types`, `/settings/users` and `/settings/email` (`EmailSettingsView.vue`, #537: the "Enviar e-mails" switch saves on its own and stays disabled until the SMTP settings are `configured`; the SMTP form saves with Salvar and shows a 400 below the grid; the test send shows its 422 SMTP message under the recipient row; the api client does not toast those two errors) — the whole `/settings/*` subtree is admin-only.
`/login` and `/pending-approval` are the two public routes.

### Wallet detail page (`WalletDetailView.vue`)

`/wallets/:id`, reached by clicking a wallet card. This **replaced** `WalletsView`'s old jump to the filtered investments list — there is deliberately only one click target on a wallet card now, because the page shows the same holdings plus everything else.

It reads two stores: `walletDetail` for the header, chart, deltas, performers and concentration, and the existing `holdingsList` scoped with `{ walletId, size: 10 }` for the investments table, which pages 10 rows at a time. Both load in one `Promise.all`, and a `watch` on the route param reloads them when navigating between wallets without unmounting.

The chart and the delta chips render only when `series` is non-empty; otherwise an `EmptyState` explains that history starts accumulating from the first snapshot job run. The concentration warning appears when `largestHoldingShare` exceeds 50.

Sections run header card (identity, figures, **Ações** dropdown and, below them, a three-cell strip with the best performer, worst performer and largest position) → Desempenho → **Distribuição** → one tabbed card (`b-tabs`) holding **Investimentos** and **Movimentações**. Every `Card` on the page carries `mb-0`: Bulma gives `.card` a bottom margin, and the `.page` flex gap alone must set the spacing between blocks.

**Distribuição** (#240) is `AllocationDonut`, fed by `holdingsApi.findAllForReport({ walletId })` — the unpaginated, ticker-merged report endpoint, not the paged `holdingsList` store. The math lives in `utils/allocation.ts` (`computeAllocation`): a Valor atual / Investido `SegmentedControl` recomputes shares from the same rows with no refetch, holdings with a null `currentValue` are left out of Valor atual and counted in an on-screen note, and every holding under `OTHERS_SHARE_CUTOFF` (3%) collapses into a single "Outros" entry that is always last in the legend. Segment colours come from a ten-colour categorical palette, the `--chart-1`…`--chart-10` variables in `theme.css` (brighter values under `[data-theme="dark"]`), handed out by `chartColor(index)` in largest-first order so neighbouring slices always differ; `Outros` is `--text-muted`. The colours travel as `var(--…)` strings, so `DonutChart` re-resolves them when the theme changes, and the ring leaves a 2px gap between slices (its `spacing` prop). The ring sits beside the legend; each legend row shows the ticker, the company name, a Bulma `progress` bar scaled to the largest share, the share and the value, and the footer states the combined share of the three largest positions (`topThreeShare`, only when there are more than three holdings). The card renders its own title row so the toggle can sit beside it. A second `SegmentedControl` switches the grouping among the options in the `groupings` prop, which the view reads from `WALLET_KIND_GROUPINGS` (`utils/allocation.ts`): every kind, stocks, crypto and funds, gets "Por ativo", "Por tipo" and "Por segmento" (#460), and a list of one option would get no control. `computeAllocation`'s `type` and `segment` groupings sum the rows per `typeLabel` or `segmentLabel` (#343), holdings without one fall into a "Sem tipo" or "Sem segmento" slice coloured like "Outros", and the top-three note is dropped because it speaks of positions.

The header's wallet actions live in one **Ações** dropdown: "Ver investimentos", "Mover", "Reinvestir" and, for admins, "Remover"; "Mover" and "Reinvestir" there open their modals with this wallet as the source and no holding preselected. Per-holding actions are in the holding drawer (see the investments table above).

It also carries #211's `MoveHoldingsModal` with this wallet as a fixed origin. The **Movimentações** tab (#462) is `WalletLedgerTable`, the wallet's whole ledger from the `walletLedger` store, ten rows a page, newest first: purchases (Compra), contributions (Aporte), withdrawals (Resgate), reinvestments (Reinvestimento, with "→ destination") and moves in and out (Entrada / Saída, with the other wallet or "Carteira removida", and "Tudo" for a whole move), in the wallet's own currency, the withdrawals and reinvestments with their profit as a `GainChip`. It lists the events of completed holdings too, which have left the investments table and have no drawer, so a fully withdrawn position keeps its history here. It reloads through `loadAll` with everything else: the drawer's `position-added` (a purchase, an edit, a partial withdrawal or undoing one, since `useHoldingDetail.refresh()` calls `onChanged`), `deleted` (a full withdrawal) and `relocated` (a move or a reinvestment) all end there. Moves still realise no result, so the results dashboard never shows them.

### Wallet cash (#510)

The server replays each wallet's cash (`cash` on `WalletResponse` and `WalletDetail`, see `server/CLAUDE.md`); the client only shows it and records the two ways it leaves a wallet. While a wallet has cash, the detail header shows a **Caixa** figure and two more **Ações** items, "Transferir caixa" and "Sacar para o banco", and `HoldingsTable` pins a `CashTableRow` above the holdings (its `cash` prop, outside sorting, pagination and the drawer) with the same two actions. `TransferCashModal` sends cash to any other wallet, with Carteira de destino and Câmbio on one row and Data and Valor enviado on the next. "Câmbio" is always shown: disabled at 1 in the same currency, and editable across currencies, prefilled by `utils/crossRate.ts` from the `rates` store as destination units per origin unit; `WithdrawCashModal` puts Data and Valor sacado on one row above an optional bank name. Both show a grey summary box and reload through `onPositionsChanged`. In Movimentações, `TRANSFER_IN`, `TRANSFER_OUT` and `CASH_WITHDRAWAL` rows read "Caixa" as the investment, a withdrawal's detail is "→ caixa", a purchase or contribution says how much came from cash and how much was new money, an `INCOME` row reads "Provento" with its type and any tax withheld, every row carries the **Saldo em caixa** after it, and cash rows have a delete button that confirms, deletes through `api/cash.ts` and refreshes the ledger, detail and wallets stores. A wallet card with cash gets a "$$ disponível" tag and never the amount.

Exits recorded before cash existed left cash nobody has placed. `WalletsView` shows a warning banner while any wallet has `cashReconciled === false` and cash above zero, leading to `/wallets/conciliar`. There one `CashReconciliationCard` per wallet lists the exits and income payments that formed the cash (`CashSource.type`/`incomeType`), offers the server's suggestion ("Usar sugestão" fills the first line), and splits the cash into lines of "Outra carteira", "Banco" or "Continua em caixa", dated by default on the first exit. "Registrar" records each transfer or bank withdrawal, then marks the wallet reconciled, whatever stays as genuine cash; the view reloads, advances its progress bar and ends in a success message listing what was registered.

### Results dashboard (`ResultsDashboardView.vue`)

"Dashboards" in `TheTopNav` (sack icon) is a dropdown holding "Visão geral", the existing overview at `/overview` that is still the landing page, and "Resultados" at `/overview/resultados`. The dashboard has a "Registrar proventos" button in its header and five KPI cards from `GET /results/summary` (withdrawn, with the exit count and net amount; income received; realised profit, income included; fees; taxes, income tax included), all in the user's display currency. Below them: a "Proventos" card (`IncomeTable`, ten a page, from the `income` store, with edit through `IncomeModal` and delete behind a confirmation, each reloading the summary, the list, wallets and overview), a paginated table of reinvestments (ten per page, newest first) from the `reinvestments` store, rendered through `ReinvestmentsTable`, then a "Resgates" card with the withdrawals alone (ten per page, newest first) from the `results` store, rendered through `WithdrawalsTable`: each row shows quantity and the unit price at the time (`grossAmount / quantity`, a dash for funds), gross, costs, net, cost basis and the profit with its percentage of the cost basis, all in the wallet's own currency. A user with no exits and no income sees one `EmptyState` instead of zeroed cards; otherwise a table card with nothing to list has its own empty state. Wallet moves never appear here, since they realise nothing. The overview's "Neste mês" card says how much of the month's realised profit is income (`MonthSummary.income`).

### Stock income (`IncomeEntryView.vue`)

"Registrar proventos" (#690) builds a list of payments and records them in one `POST /income`. Adding a line keeps the stock, date and type and clears the amounts; the list shows the newest first but is sent in the order typed, and a 400's `lineErrors[].index` marks the refused lines, with nothing recorded. `IncomeEntrySummary` is sticky (beside the list on desktop, a bottom bar on phones). Leaving with lines in the list asks first, except when the session is ending.

### Reinvesting (`ReinvestModal.vue`)

"Reinvestir" (#205) sells part or all of one holding and lands the net amount in another, as one server call. It is opened from the wallet detail header (no holding preselected, so it shows a source picker over that wallet's holdings) or from any holding drawer's "Mais ações" dropdown, with `walletId` set to the holding's wallet and `preselectedHoldingId` to the holding. Destinations come from an unscoped `GET /holdings` filtered to the source's currency and excluding the source, grouped by wallet — `GET /holdings` already leaves out `COMPLETED` holdings. A stock or crypto source asks for quantity and a unit price pre-filled with the source's `currentPrice`; a fund source asks for an amount. A "Tudo" checkbox beside that field (#408, also in `WithdrawModal`) fills it with the whole position (`quantity`, or the fund's `currentValue`) and disables it; it is itself disabled when that amount is unknown, and changing the source unchecks it. A stock or crypto destination with no `currentPrice` is explained inline and blocks submit, since the server buys at that price. Server 400s land inline and the modal stays open. In `HoldingDrawer` a reinvestment shows as a "Reinvestimento" movement with no undo button, because the server refuses to undo one.

### Moving holdings (`MoveHoldingsModal.vue`)

Opened from the wallets view's "Mover" button with no origin, or from the wallet detail page with `originWalletId` (which hides the origin picker) and optionally `preselectedHoldingId`. The destination picker only lists wallets matching the origin's kind and currency, and the movable list comes from `GET /holdings?walletId=`, which already excludes `COMPLETED` holdings. Funds show no quantity field; for stocks and crypto an empty quantity means the whole position. "Mover tudo" sends every listed holding in one call. A 400 lands inline via `problemDetailMessage` and the modal stays open with the selection intact.

### App-shell modals (`src/composables/useModals.ts`)

`AddInvestmentModal` and `CreateWalletModal` are rendered once in `App.vue`, outside the
router views, and controlled via `provide`/`inject`. Any view calls `useModals()` to get
`{ openAddInvestment, openCreateWallet }`. `openAddInvestment(kind?, walletId?)` preselects both in
the modal; `InvestmentsView` passes its active type and, when exactly one wallet is filtered, that wallet (#415, #426).

### Static presentation maps (`src/utils/walletTypes.ts`)

`WALLET_TYPES: Record<WalletKind, WalletTypeMeta>` — accent colors, labels, icons per kind.
`badgeColor(ticker, kind)` — consistent hash-derived badge color per ticker.

The rest of `src/utils/`: `apiErrors.ts` (`fieldValidationMessage` pulls the field message out of a
400 `ProblemDetail` so modals can show it inline; `refusalMessage` also reads a 409's `detail`), `passwordRules.ts` (the length bounds and
requirement checks `PasswordRequirementHint` renders), `escapeHtml.ts` (every user-controlled value interpolated into a `dialog.confirm` message must go through it, because Buefy renders that message with `innerHTML`), `userStatus.ts` (`statusTagType`, the tag colour per `UserStatus`), `holdingLabels.ts` (`holdingTypeLabel`, the type tag text of a holding: its asset type, else "Ação", "Cripto" or "Fundo" for its kind),
`saveBlob.ts` (saves a `Blob` through a temporary `<a download>`, used by `ExportReportModal`), `sortHoldingsByDisplayName.ts` (`holdingDisplayName`, ticker or else name, and the
pt-BR case-insensitive, numeric-aware A→Z order every holding picker uses), `investmentSort.ts` (the investments table sort keys, `DEFAULT_SORT` of Resultado highest first, the `nextSort` toggle and the `sortParam` `"<key>,<direction>"` string, shared by `useInvestmentFilters` and `WalletDetailView`), `appVersion.ts` (`APP_VERSION` from `VITE_APP_VERSION`, `'dev'` when
unset), `holdingLedger.ts` (`toLedgerRow`, one history entry as the drawer lists it, signing an exit's quantity, and `LEDGER_PAGE_SIZE`), `incomeLabels.ts` (the pt-BR name of each payment type),
`typedDate.ts` (`parseTypedDate`, what `DateInput` accepts typed: `dd/mm/yyyy` or eight digits),
`isoDate.ts` (`toIsoDate`, the `yyyy-MM-dd` a form sends, taken from the date's local day; never use `toISOString()`, which gives the UTC day; `fromIsoDate` reads it back as that local day, and `toDayNumber`/`fromDayNumber` count calendar days independently of the time zone, for the chart axis),
`maturity.ts` (a fund's maturity: `maturityText` with the day count inside `NEAR_MATURITY_DAYS`, `maturityToneClass` amber then red, `maturityDateText`/`nameWithMaturity` for pickers, and the tie-break `sortHoldingsByDisplayName` uses; every place that shows a maturity date goes through it, and the server supplies `daysToMaturity`),
`demoCredentials.ts` (the seeded demo login, used by `useLoginFlow` and `EmailSettingsView`).

### Theming

`App.vue` sets `data-theme` (`light`/`dark`) and `data-accent` (`blue`/`indigo`/`teal`/`yellow`)
on `.app-root`. Accent color is the only user-configurable appearance setting; it is saved on the account, with `localStorage` as the pre-login cache.

Accent and light/dark live in the navbar user-menu dropdown (`TheNavbar.vue`), never on the
Configurações pages or in a floating panel. Layout density is fixed and not user-configurable. The
add-investment flow is always a modal (`AddInvestmentModal`); there is no dedicated add-investment
page or route. The design prototype's "Tweaks" panel was a Claude Design tool artifact, not product
UI, so it is not built.

### Authentication & Authorization

`router/index.ts`'s `beforeEach` guard drives the whole flow off `auth.session`: no session on a
non-public route → `/login`; session with `status !== 'APPROVED'` → `/pending-approval`; non-admin
on `/settings` → `/overview`. `PUBLIC_ROUTE_NAMES` (`router/publicRoutes.ts`) is the allow-list for routes reachable without
(or despite) an approved session — extend it rather than adding one-off exceptions in the guard
body. `App.vue` renders the shell only for an approved session on a non-public route. Login and
logout navigate in-app: logout replaces the route with `/login` while `auth.endingSession` lets it
past the guard, and only then clears the session and calls `resetUserStores()`, so a protected page
never renders without its shell. Both `<RouterView>`s fade their page (`.page-*` in `styles.css`,
keyed by `route.path` so query-only changes don't fade). `LoginView.vue` is a single 5-step state machine (`credentials`/`register`/`enroll`/`totp`/`link`)
driven by one `step` ref in `useLoginFlow`, rendering one `components/auth/` step at a time, not five
separate views. The Google button starts from the `credentials`
step, but `link` **is** a real step: the server redirects there with `?error=email_in_use&linkToken=…`
when the Google account's email already belongs to a local account, and the step collects that
account's password to attach the two.

Password recovery (#670) is two public views on the same `AuthLayout`. `/forgot-password` waits for
`GET /auth/config` before showing anything but its title: with `passwordRecoveryEnabled` false it has
no form and points to an administrator, and the login hides "Esqueci a senha". Its answer is the same
for every address. `/recover-password#token=…&email=…` carries the token after the `#`, which browsers
never send, so it stays out of nginx's access log. Two links differ only in that hash, so opening
another one in the same tab neither reloads the page nor remounts the view: it watches the hash, and
ignores it once the route is no longer its own, because the leaving page re-renders during the route
fade. A missing parameter or an `invalid_token` answer replaces the form with the invalid-link state.
Success creates no session and ends on
`/login?reason=password-recovered`, through `auth.expireSession` when this browser still had one,
since the guard would otherwise send it away from the login.

**`v-if="auth.isAdmin"` and the router's role/status redirects are presentational only — they are
not the security boundary.** The server enforces every gate independently (an active
administrator on every admin endpoint, an approved account everywhere else, both re-checked live via
`CurrentUserProvider` — see `server/CLAUDE.md`). Hiding a button or redirecting a route improves the
UX for a legitimate user; it does nothing against a client that calls the API directly. Don't reason
about client-side gating as if it were access control.

`TrustedDevicesModal.vue` (backed by the `trustedDevices` store) lists the devices allowed to skip
TOTP and revokes them. The cookie the server sets is `HttpOnly` and scoped to `/private/v1/auth`, so
the client can never read or clear it directly — revoking is always a server call, never a local
cookie delete.

`PendingApprovalView.vue` only branches its message on whether a session exists at all
(unauthenticated vs. pending) — a `BLOCKED` user never reaches this screen, since `AuthService.login`
rejects the login attempt outright with a generic error before any session is established. Known,
accepted gap for a session that goes stale mid-use: `GET /auth/session` echoes the status cached at
login, so a user blocked mid-session won't see any UI change until their next real API call 403s or
they refresh — the server-side revocation (next action, not next login) is the actual security
guarantee; this view is UX, not enforcement.

`UsersView.vue` (route `/settings/users`, admin-only like the rest of `/settings/*`) is the local-user management screen,
an `.entity-grid` of `UserCard`s. The acting
admin's own card offers no actions at all while `APPROVED`: `hasActions` is false for a
self card with that status, and every action except approve (shown only on `PENDING` cards) sits
under `!isSelf`, so role-change, block, TOTP-reset, password-reset and delete are
unreachable on your own account. `Block` is only offered on currently-`APPROVED` rows and
`Unblock` only on currently-`BLOCKED` rows — blocking is for revoking
existing access, not for handling new signups (those stay on approve/delete).

### Buefy/Bulma gotchas

- **Never write a global `.button { }` rule in `styles.css`.** Bulma 1.x button types
  (`is-success`, `is-danger`, etc.) set `--bulma-button-h/s/l` HSL variables that modifiers like
  `is-outlined` consume to compute colors. A global override with static values fights this
  cascade and breaks every typed/modifier button in the app. Scope button styling tightly instead
  (`.modal-card-head .button`, `.button.is-static`, `.button.is-ghost`).
- **Use `type="is-ghost"`, not `is-text`,** for transparent/icon-only buttons (subtle inline
  triggers, link-like actions). For per-row destructive icon actions (e.g. delete in a table row),
  use `type="is-danger" outlined`.

### Composables

- `useFormat` — pure pt-BR formatting helpers (money, signed money, percent, quantity, date). A full date always reads `dd/MM/yyyy` and no component formats one on its own: `fmt.date` takes an ISO date, `fmt.calendarDate` a `Date`, and `fmt.dateTime` an ISO instant (`dd/MM/yyyy às HH:mm`). `fmt.dateShort` (`dez/26`) is only for labels that name a month. `DateInput` turns off Buefy's native phone input, which would follow the browser's language. Its `inputmode="none"` keeps the on-screen keyboard from covering the calendar.
- `useAddInvestmentForm` — reactive form state/validation/submit for the add-investment modal;
  uses `walletsStore` + `typesListStore`; submits directly to the API. One `typeId` and one `segmentId` serve every kind: the type is picked from `typesForKind(kind)` (required for stocks and funds, optional for crypto and preselected there only when exactly one crypto type exists) and the segment is optional.
- `useReinvestForm` / `useMoveHoldingsForm` — form state, derived amounts, validation, `load()` and
  `submit()` for `ReinvestModal` and `MoveHoldingsModal`; a server 400 lands in `error` inline.
- `useInvestmentFilters` — `/investments`' filter, wallet, type, search and sort state kept in sync with the URL query (`filter`, `walletId`, `type`, `search`, `hideFrozen`, `sort`, `page`), where `walletId` and `type` are lists written as repeated keys (#426) and sent to `GET /holdings` the same way (`paramsSerializer: { indexes: null }` in `api/holdings.ts`, since Spring does not bind `walletId[]`). Changing class keeps the search and the wallets of the new class and drops the types; `clearFilters()` resets everything but the sort; it hydrates from the route, writes every change back with `router.replace`, recognises its own echo by a query fingerprint so only a real navigation re-hydrates, debounces search by 300 ms, and hands each load to the view's `onReload` (plus `onFiltersChange`, where the view closes the holding drawer). `reportParams()` is the same filters minus sort and page, as the `GET /holdings/report/pdf` params for `ExportReportModal`.
- `useWalletActions` — the wallet detail page's rename prompt and remove confirmation; removing goes back to `/wallets`.
- `useAssetTypeActions` — `TypesView`'s copy and its two tabs (Tipos, Segmentos) plus the actions of the active one: a segment is created and renamed through a prompt, a type through `HoldingTypeModal` (the composable holds the modal's open state), and both are removed through the confirmation, routed to the matching `typesList` store action.
- `useChartTheme` — chart colors/options derived from the active theme and accent.
- `useModals` — app-shell modal injection.
- `useLoginFlow` — `LoginView`'s whole state: the `step` ref, credentials, the Google `?error=`/`linkToken` handling, the `?reason=` notice (`LOGIN_NOTICES`: a session that ended, or a recovered password) and the demo-credentials fill.
- `useConfirmDialog` — the one way to open a Buefy confirm. Its `message` is typed `SafeHtml`, which only the `safeHtml` tagged template produces (it runs every interpolated value through `escapeHtml`), so an unescaped user value cannot reach the dialog's `innerHTML`. An optional `onCancel` runs on every way of cancelling.
- `useHoldingDetail` — `HoldingDrawer`'s detail, history pages (`loadMore`, never two at once; `refresh` reloads every loaded page and drops a page still in flight) and actions (fetch, freeze, remove the holding, remove a purchase, contribution or payment, undo a withdrawal; a payment also calls `onCashChanged`, on which the drawer refreshes the `wallets` store), routed through one `HOLDING_KIND_OPERATIONS` table keyed by `STOCKS`/`CRYPTO`/`FUNDS`; the drawer calls its `load()` in `onMounted`.
- `useDisplayMoney` — `formatConverted` and `toDisplayCurrency` for amounts shown in the user's display currency, plus `displayAmount`/`formatDisplayAmount`, which convert only when a component's `convert-to-display-currency` flag asks them to (the holdings row and drawer).
- `useInactivityLogout` — started once in `App.vue`; while a session exists it checks every 30 s, and on `visibilitychange` back to visible, whether `SESSION_IDLE_TIMEOUT_MINUTES` (30, the server's default servlet session timeout — change both together) have passed since the last API response (`api/serverActivity.ts`, stamped by the `api/client.ts` interceptor on every response), and calls `auth.expireSession('inactivity')`. A 401 on a live session calls `expireSession('expired')`. Both end on `/login?reason=…`, where `LoginView` shows a notice until the next submit.
