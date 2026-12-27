# Route views

Each view is built from the components of one feature folder, described in its own `CLAUDE.md`: `components/auth/` for `LoginView`, `ForgotPasswordView` and `RecoverPasswordView`; `components/investments/` for `InvestmentsView`, `IncomeEntryView` and `ResultsDashboardView`; `components/wallets/` for `WalletsView`, `WalletDetailView` and `CashReconciliationView`; `components/overview/` for `OverviewView`; `components/fixed-income/` for `FixedIncomeView`; `components/strategies/` for `StrategiesView` and `ContributionPlannerView`; `components/settings/` for `TypesView`, `PriceCurrenciesView`, `EmailSettingsView` and `NotificationsView`.

## Results dashboard (`ResultsDashboardView.vue`)

"Dashboards" in `TheTopNav` (sack icon) is a dropdown holding "Visão geral", the existing overview at `/overview` that is still the landing page, "Resultados" at `/overview/resultados` and "Renda fixa" at `/overview/renda-fixa`. The dashboard has a "Registrar proventos" button in its header and five KPI cards from `GET /results/summary` (withdrawn, with the exit count and net amount; income received; realised profit, income included; fees; taxes, income tax included), all in the user's display currency. Below them: a "Proventos" card (`IncomeTable`, ten a page, from the `income` store, with edit through `IncomeModal` and delete behind a confirmation, each reloading the summary, the list, wallets and overview), a paginated table of reinvestments (ten per page, newest first) from the `reinvestments` store, rendered through `ReinvestmentsTable`, then a "Resgates" card with the withdrawals alone (ten per page, newest first) from the `results` store, rendered through `WithdrawalsTable`: each row shows quantity and the unit price at the time (`grossAmount / quantity`, a dash for funds), gross, costs, net, cost basis and the profit with its percentage of the cost basis, all in the wallet's own currency. A user with no exits and no income sees one `EmptyState` instead of zeroed cards; otherwise a table card with nothing to list has its own empty state. Wallet moves never appear here, since they realise nothing. The overview's "Neste mês" card says how much of the month's realised profit is income (`MonthSummary.income`).

## Renda fixa (`FixedIncomeView.vue`)

Dashboards › Renda fixa (#805) reads the `fixedIncome` store: who owes the user money and when it comes back. Its pieces and empty states are in `components/fixed-income/CLAUDE.md`.

## Stock income (`IncomeEntryView.vue`)

"Registrar proventos" (#690) builds a list of payments and records them in one `POST /income`. Adding a line keeps the stock, date and type and clears the amounts; the list shows the newest first but is sent in the order typed, and a 400's `lineErrors[].index` marks the refused lines, with nothing recorded. `IncomeEntrySummary` is sticky (beside the list on desktop, a bottom bar on phones). Leaving with lines in the list asks first, except when the session is ending.

## `PendingApprovalView`

`PendingApprovalView.vue` only branches its message on whether a session exists at all
(unauthenticated vs. pending) — a `BLOCKED` user never reaches this screen, since `AuthService.login`
rejects the login attempt outright with a generic error before any session is established. Known,
accepted gap for a session that goes stale mid-use: `GET /auth/session` echoes the status cached at
login, so a user blocked mid-session won't see any UI change until their next real API call 403s or
they refresh — the server-side revocation (next action, not next login) is the actual security
guarantee; this view is UX, not enforcement.

## `UsersView`

`UsersView.vue` (route `/settings/users`, admin-only like the rest of `/settings/*`) is the local-user management screen,
an `.entity-grid` of `UserCard`s. The acting
admin's own card offers no actions at all while `APPROVED`: `hasActions` is false for a
self card with that status, and every action except approve (shown only on `PENDING` cards) sits
under `!isSelf`, so role-change, block, TOTP-reset, password-reset and delete are
unreachable on your own account. `Block` is only offered on currently-`APPROVED` rows and
`Unblock` only on currently-`BLOCKED` rows — blocking is for revoking
existing access, not for handling new signups (those stay on approve/delete).
