# State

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
| `goals` | `GET /goals`, `GET /strategies/{id}/goal` | `list` (every strategy's goal, `loadList`), `current` (of `strategyId`, `load`), `save` and `remove`, which reload the list and, only while that strategy is still open, its goal; a failed reload does not fail the write, and a late answer is dropped |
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

**Reset on session end**: every store holding user data has a `reset()` action, and
`stores/resetUserStores.ts` calls all of them when the session ends (logout is an in-app navigation,
not a reload, so nothing else clears them). A new user-data store gets a `reset()` and a line there.
