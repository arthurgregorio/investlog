# State

Split domain stores — each loads lazily. Their load state comes from `useLazyResource` or `usePagedResource` (`composables/CLAUDE.md`), so no store writes loading code of its own:

| Store | Loads from | Exposes |
|-------|------------|---------|
| `wallets` | `GET /wallets` | `wallets[]`, `walletById(id)`, `refresh()` |
| `holdingsList` | `GET /holdings` | `rows[]`, `page`, `totalElements`, `loadKind(kind, page, { size })` — `size` defaults to 20 and `refresh()` keeps it |
| `overview` | `GET /overview` + `/overview/series` + `/overview/month` | `summary`, `series`, `month`; `loadSummary()`/`revalidateSummary()` ask for the summary alone, which is all the top menu and `/investments` show |
| `walletDetail` | `GET /wallets/{id}/detail` | `detail`, `load(walletId)`, `refresh()`, `reset()` |
| `walletMoves` | `POST /wallets/{id}/moves` | `move(originWalletId, payload)` only, with no state of its own |
| `walletLedger` | `GET /wallets/{id}/ledger` | `rows[]` for one wallet, `totalElements`, `load(walletId, page)`, `refresh()`, `reset()` |
| `strategies` | `GET /strategies` | `strategies[]` (the default "Sem estratégia" last), `defaultStrategy`, `strategyById(id)`, `create`/`rename`/`remove`/`saveClasses`, and `assignHoldings`/`saveTargets`, which reload the list so the counts stay right |
| `goals` | `GET /goals`, `GET /strategies/{id}/goal` | `list` (every strategy's goal, `loadList`), `current` (of `strategyId`, `load`), `save` and `remove`, which reload the list and, only while that strategy is still open, its goal; a failed reload does not fail the write, and a late answer is dropped |
| `results` | `GET /results?resultType=WITHDRAWAL`, `GET /results/summary` | `rows[]` (withdrawals only), `summary`, `load(page, size)`, `loadSummary()` |
| `fixedIncome` | `GET /fixed-income` | `summary` (null until loaded), `load()`, `revalidate()`; in both `invalidatePortfolio()` and `invalidateConvertedAmounts()` |
| `reinvestments` | `GET/POST /reinvestments` | `rows[]`, `load(page, size)` — a small `size` serves a recent list, the default the full history — and `reinvest(payload)` |
| `income` | `GET /income` | `rows[]` (ten a page), `totalElements`, `load(page, size)`, `refresh()` (serves the last page when the current one no longer exists, as every paged store does), `reset()` |
| `typesList` | `GET /holding-types` + `/segments` | `holdingTypes[]`, `segments[]`, `typesForKind(kind)` (the types whose `kinds` include a wallet kind), CRUD actions |
| `rates` | `GET /currency-rates` | `rates[]`, `upsertRate(...)` |
| `appearance` | `localStorage` (dark, accent cache), `PATCH /profile` (accent) | `dark`, `accent`, `setAccent` (patches, reverts on failure), `syncWithAccount` (called by `TheNavbar` after the profile load; the account wins, except a one-time push of a pre-existing cached accent) |
| `auth` | `GET/POST /auth/*` | `session`, `isAdmin`, `login/register/enrollTotp/verifyTotp/logout/restoreSession` |
| `usersAdmin` | `GET/PATCH/DELETE /users/*` | `users[]`, `approve/block/unblock/changeRole/resetTotp/remove` |
| `configurations` | `GET/PATCH /configurations` | runtime feature toggles (price-sync switches) |
| `mailSettings` | `GET/PUT /mail-settings`, `PATCH /mail-settings/enabled` | `settings`, `loading`, `load()`, `save(request)`, `setEnabled(enabled)` |
| `currency` | the profile store | the display-currency selector's state |
| `profile` | `GET /profile` | `profile`, the one copy of it that the navbar and `currency` read |
| `typeLabels` | `GET /holdings/report` | `labelsOf(kind, hideFrozen)` for `/investments`' type filter, loaded once per filter; stale after any change to the portfolio (`invalidatePortfolio()`) and after a type is renamed or removed |
| `trustedDevices` | `GET/DELETE /auth/trusted-devices` | `devices[]`, `load()`, `revoke(id)` |
| `notificationPreferences` | `GET/PUT /profile/notifications` | `preferences` (null until loaded), `loading`, `load()` (refetches every time), `save(request)` (the whole preferences, kept from the response) |

**After a change**: whatever changes holdings, wallets, results, income or strategy assignments calls `invalidatePortfolio()` (`stores/invalidatePortfolio.ts`) and nothing else. It marks every derived store not loaded and runs the reload each mounted screen registered with `reloadWhenPortfolioChanges`, which loads only what is stale. `invalidateConvertedAmounts()` does the same for a display-currency or rate change. A new store derived from holdings goes in that file, and a new screen showing one registers its reload.

**Reset on session end**: every store holding user data has a `reset()` action, and
`stores/resetUserStores.ts` calls all of them when the session ends (logout is an in-app navigation,
not a reload, so nothing else clears them). A new user-data store gets a `reset()` and a line there.
