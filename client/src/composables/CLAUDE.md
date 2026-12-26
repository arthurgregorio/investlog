# Composables

- `useAddInvestmentForm` — reactive form state/validation/submit for the add-investment modal;
  uses `walletsStore` + `typesListStore`; submits directly to the API. One `typeId` and one `segmentId` serve every kind: the type is picked from `typesForKind(kind)` (required for stocks and funds, optional for crypto and preselected there only when exactly one crypto type exists) and the segment is optional.
- `useReinvestForm` / `useMoveHoldingsForm` — form state, derived amounts, validation, `load()` and
  `submit()` for `ReinvestModal` and `MoveHoldingsModal`; every failure lands in `error` inline.
- `useInvestmentFilters` — `/investments`' filter, wallet, type, search and sort state kept in sync with the URL query (`filter`, `walletId`, `type`, `search`, `hideFrozen`, `sort`, `page`), where `walletId` and `type` are lists written as repeated keys (#426) and sent to `GET /holdings` the same way (`paramsSerializer: { indexes: null }` in `api/holdings.ts`, since Spring does not bind `walletId[]`). Changing class keeps the search and the wallets of the new class and drops the types; `clearFilters()` resets everything but the sort; it hydrates from the route, writes every change back with `router.replace`, recognises its own echo by a query fingerprint so only a real navigation re-hydrates, debounces search by 300 ms, and hands each load to the view's `onReload` (plus `onFiltersChange`, where the view closes the holding drawer). `reportParams()` is the same filters minus sort and page, as the `GET /holdings/report/pdf` params for `ExportReportModal`.
- `useWalletActions` — the wallet detail page's rename prompt and remove confirmation; removing goes back to `/wallets`.
- `useAssetTypeActions` — `TypesView`'s copy and its two tabs (Tipos, Segmentos) plus the actions of the active one: a segment is created and renamed through a prompt, a type through `HoldingTypeModal` (the composable holds the modal's open state), and both are removed through the confirmation, routed to the matching `typesList` store action.
- `useChartTheme` — chart colors/options derived from the active theme and accent.
- `useModals` — app-shell modal injection.
- `useLoginFlow` — `LoginView`'s whole state: the `step` ref, credentials, the Google `?error=`/`linkToken` handling, the `?reason=` notice (`LOGIN_NOTICES`: a session that ended, or a recovered password) and the demo-credentials fill.
- `useHoldingDetail` — `HoldingDrawer`'s detail, history pages (`loadMore`, never two at once; `refresh` reloads every loaded page and drops a page still in flight) and actions (fetch, freeze, remove the holding, remove a purchase, contribution or payment, undo a withdrawal; a payment also calls `onCashChanged`, on which the drawer refreshes the `wallets` store), routed through one `HOLDING_KIND_OPERATIONS` table keyed by `STOCKS`/`CRYPTO`/`FUNDS`; the drawer calls its `load()` in `onMounted`.
- `useDisplayMoney` — `formatConverted` and `toDisplayCurrency` for amounts shown in the user's display currency, plus `displayAmount`/`formatDisplayAmount`, which convert only when a component's `convert-to-display-currency` flag asks them to (the holdings row and drawer).
- `useInactivityLogout` — started once in `App.vue`; while a session exists it checks every 30 s, and on `visibilitychange` back to visible, whether `SESSION_IDLE_TIMEOUT_MINUTES` (30, the server's default servlet session timeout — change both together) have passed since the last API response (`api/serverActivity.ts`, stamped by the `api/client.ts` interceptor on every response), and calls `auth.expireSession('inactivity')`. A 401 on a live session calls `expireSession('expired')`. Both end on `/login?reason=…`, where `LoginView` shows a notice until the next submit.

## App-shell modals (`useModals.ts`)

`AddInvestmentModal` and `CreateWalletModal` are rendered once in `App.vue`, outside the
router views, and controlled via `provide`/`inject`. Any view calls `useModals()` to get
`{ openAddInvestment, openCreateWallet }`. `openAddInvestment(kind?, walletId?)` preselects both in
the modal; `InvestmentsView` passes its active type and, when exactly one wallet is filtered, that wallet (#415, #426).
