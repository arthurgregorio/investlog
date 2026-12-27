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
npm run lint       # eslint . (CI adds --max-warnings 0, so warnings fail there)
npm run lint:fix   # eslint . --fix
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
and `npm run lint:fix`, one file at a time; the touched-files-only rule above applies to it too.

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

`src/test/setup.ts` already installs Buefy, so don't pass `Buefy` in a mount's `global.plugins`
(`src/test/CLAUDE.md`).

Pinia has one rule that decides itself:

| The test | Uses |
|----------|------|
| mounts a component | `createTestingPinia()` from `@pinia/testing`, passed in `global.plugins` |
| exercises a store or composable directly | `setActivePinia(createPinia())` |

`createTestingPinia()` stubs every action by default, which is what a component test wants — the
actions become spies to assert on and no API call escapes. Pass `{ stubActions: false }` only when
the component's behaviour under test *is* the real action running (`TrustedDevicesModal.test.ts`,
`LoginView.test.ts` and `StrategyClassesEditor.test.ts` are the cases).

Assert on rendered output, emitted events and user interactions — never on `wrapper.vm` or private
methods, which couple the test to the implementation and break on refactor. No snapshot-only tests:
a snapshot nobody reads passes while the feature is broken.

Coverage is measured with `npm run test:coverage` (v8 provider, report in `client/coverage/`) and
**enforced**: `coverage.thresholds` in `vite.config.ts` sets a floor for statements, lines,
functions and branches, and CI's client `Test` step runs `npm run test:coverage`, so a PR that
drops any of the four below its floor fails the build. The floor today is **98% statements, 99%
lines, 98% functions and 97% branches** (the suite reaches 98.72 / 99.28 / 98.13 / 97.38), and every
file under `src/views/` is above 80% statements.

**The ratchet:** a PR may raise these numbers but never lower them. A PR that adds tests sets each
threshold to the whole-percent value (rounded down) its own `npm run test:coverage` run reports; a
PR that changes nothing about coverage leaves the numbers alone.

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

**Prefer Bulma classes and helpers; add custom CSS to `styles.css` only for what Bulma cannot express, and keep it minimal.** Reach for the Bulma 1.x helpers first: flex and alignment (`is-flex`, `is-justify-content-center`, `is-align-items-center`), colour (`has-text-info`, `has-text-muted` (the app's own muted text, never `has-text-grey`, which does not follow the theme), `has-background-info-light`, and `has-text-info-on-scheme` for text that must stay readable on the page background in both themes), typography, size and spacing, plus the Buefy props that map onto them (`b-icon`'s `type="is-info"` and `size`). Colour custom rules with Bulma's CSS variables (`--bulma-info-on-scheme`, `--bulma-border`) rather than new hard-coded hex values, so they follow the theme without a dark-mode override.

**No inline `style` for static values.** A `style="…"` attribute or a `:style` binding whose value never changes belongs in a class: a Bulma helper first (`is-flex`, `is-gap-1`, `m-0`, `is-relative`, `has-text-weight-bold`), otherwise a modifier class in `styles.css` (`.modal-card.is-wide`). Modal forms lay out with Bulma's Smart Grid: `fixed-grid has-2-cols` around a `grid is-gap-2`, with `cell is-col-span-2` on full-width fields and `cell is-col-span-2-mobile` on half-width ones so they stack on phones. The fixed grid's own `-mobile` column counts are container queries, so they would always fire inside a modal. A `:style` binding is only for values computed at runtime: accent colours from data and chart dimensions from props.

**Form layouts are optimized, in modals and pages alike.** Short related fields share a row (Data + Valor, Carteira de destino + Câmbio) and the grid fills evenly: no field alone on a full-width row when it could pair, and no half-width field left alone. A field that only sometimes applies stays visible but disabled (Câmbio on a same-currency transfer), so the layout never shifts. Field explanations never go under an input as `b-field` `message` help text, which makes grid rows uneven; put them in a `b-tooltip` on a small `information-outline` icon in the label, and keep the space under a field for validation errors only. A notice that applies to the whole page (demo mode) appears once at page level, not repeated per section. Before calling UI work done, look at the rendered form at a 1500px desktop width, including its disabled and empty states.

**`<style scoped>` is for CSS that is specific to a single component.** A rule goes in a component's scoped block only when that component is its sole user. Never put scoped styles in a route view, and never use them for anything application-wide: a rule needed by two or more components stays in `styles.css` (or becomes a shared component) so it is written once and not duplicated across scoped blocks. Buefy-rendered children inside a component are reached with `:deep()`. Theme tokens always stay in `theme.css`; Bulma overrides and print rules always stay in `styles.css`. A component keeps the SFC order `<script>`, `<template>`, `<style>`.

**The CSS conventions, enforced by `npm run lint:css` (`stylelint.config.js`, run in CI):**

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

The UI was ported pixel-for-pixel from a Claude Design React/Babel prototype handoff.
`src/assets/styles.css` is that ported CSS spec (Tabler visual language); see **Styling** above.

## Directories

Each directory's detail lives in the `CLAUDE.md` named in its row, under `src/`, and loads only when
Claude reads or edits a file there.

| Directory (under `src/`) | Holds |
|---|---|
| `api/` | The axios client, one file per endpoint group, and the domain types of `src/types.ts` → `api/CLAUDE.md` |
| `stores/` | Split domain Pinia stores → `stores/CLAUDE.md` |
| `composables/` | Form state, formatting, chart theme, confirm dialog and app-shell modals → `composables/CLAUDE.md` |
| `utils/` | Presentation maps and pure helpers → `utils/CLAUDE.md` |
| `views/` | Route views → `views/CLAUDE.md` |
| `components/ui/` | Presentational primitives used across views (`AppModal`, `Card`, `EmptyState`, `TablePagination`, `SegmentedControl`, `DateInput`, `NumberInput`, …) → `components/ui/CLAUDE.md` |
| `components/forms/` | Add/edit modals and their field groups — `AddInvestmentModal`/`AddInvestmentForm`, `CreateWalletModal`, the password modals with `NewPasswordFields` and `PasswordRequirementHint`, `TrustedDevicesModal` |
| `components/investments/` | The holdings table, its filter rail, the holding drawer and every position modal → `components/investments/CLAUDE.md` |
| `components/charts/` | The Chart.js wrappers, the allocation donut and its legend → `components/charts/CLAUDE.md` |
| `components/overview/` | `OverviewView`'s cards → `components/overview/CLAUDE.md` |
| `components/fixed-income/` | The pieces of `FixedIncomeView` → `components/fixed-income/CLAUDE.md` |
| `components/users/` | `UserCard` — one `UsersView` card on `EntityCard` with its own "Ações" dropdown, store calls and `useConfirmDialog` confirmations; it emits `reset-password` so the view owns `PasswordResetModal` |
| `components/wallets/` | Wallet cards, the wallet detail page pieces and the cash dialogs → `components/wallets/CLAUDE.md` |
| `components/strategies/` | The strategy editor, the allocation tab and the planner table → `components/strategies/CLAUDE.md` |
| `components/settings/` | The admin settings pieces → `components/settings/CLAUDE.md` |
| `components/auth/` | `AuthLayout` and the steps of login and password recovery → `components/auth/CLAUDE.md` |
| `components/layout/` | The app shell and its theming attributes → `components/layout/CLAUDE.md` |
| `components/icons/` | Inline SVG icon components (`LogoMark`) |

A new component belongs in the directory matching its role, not the view that first happens to need
it. Anything reusable and presentational goes in `ui/` rather than next to its first caller.

## Rules every feature follows

All HTTP calls go through axios — `src/api/client.ts` creates the instance with
`baseURL: '/private/v1'` and an error interceptor that shows a Buefy toast on failure.

- **Pessimistic updates**: every mutation awaits the API response before updating store state.
- **Lazy loading**: each store is loaded by the view/component that needs it, in `onMounted`.
  Parallel loads within a screen use `Promise.all([store1.load(), store2.load()])`.
- `useFormat` — pure pt-BR formatting helpers (money, signed money, percent, quantity, date). A full date always reads `dd/MM/yyyy` and no component formats one on its own: `fmt.date` takes an ISO date, `fmt.calendarDate` a `Date`, and `fmt.dateTime` an ISO instant (`dd/MM/yyyy às HH:mm`). `fmt.dateShort` (`dez/26`) is only for labels that name a month. `DateInput` turns off Buefy's native phone input, which would follow the browser's language. Its `inputmode="none"` keeps the on-screen keyboard from covering the calendar.
- `useConfirmDialog` — the one way to open a Buefy confirm. Its `message` is typed `SafeHtml`, which only the `safeHtml` tagged template produces (it runs every interpolated value through `escapeHtml`), so an unescaped user value cannot reach the dialog's `innerHTML`. An optional `onCancel` runs on every way of cancelling.
- A form sends its date through `toIsoDate` (`utils/isoDate.ts`); never use `toISOString()`, which
  gives the UTC day.
- Every place that shows a maturity date goes through `utils/maturity.ts`, and the server supplies
  `daysToMaturity`.
- Accent and light/dark live in the navbar user-menu dropdown (`TheNavbar.vue`), never on the
  Configurações pages or in a floating panel. The add-investment flow is always a modal
  (`AddInvestmentModal`); there is no dedicated add-investment page or route.

## Routes and their views (`src/router/index.ts`)

`/overview`, `/overview/renda-fixa` (`FixedIncomeView.vue`, #805, the third entry of the "Dashboards" menu), `/overview/resultados` (`ResultsDashboardView.vue`), `/overview/resultados/proventos` (`IncomeEntryView.vue`, see `views/CLAUDE.md`), `/wallets`, `/wallets/conciliar` (`CashReconciliationView.vue`, declared before `/wallets/:id` so it is not read as an id), `/wallets/:id` (`WalletDetailView.vue`), `/investments`, `/strategies` (`StrategiesView.vue`, #519, which opens on the strategy in `?strategy=`, and on its goal with `&tab=goal`) and `/strategies/:id/plan` (`ContributionPlannerView.vue`, #521: the contribution planner, recomputed 300 ms after the amount changes and never recorded) are the main app; `/notifications` (`NotificationsView.vue`, #543) is reached from the avatar menu's "Notificações" item, shown for every auth provider, highlights no top-nav item, and saves each change at once with the whole preferences object, pessimistically (a failed switch is remounted so it shows the saved value again, and the number fields save on blur or Enter and show a 400 inline; `#concentration` scrolls to "Concentração por emissor"); `/settings` redirects to `/settings/price-currencies` (`PriceCurrenciesView.vue`) and
covers `/settings/types`, `/settings/users` and `/settings/email` (`EmailSettingsView.vue`, #537: the "Enviar e-mails" switch saves on its own and stays disabled until the SMTP settings are `configured`; the SMTP form saves with Salvar and shows a 400 below the grid; the test send shows its 422 SMTP message under the recipient row; the api client does not toast those two errors) — the whole `/settings/*` subtree is admin-only.
`/login` and `/pending-approval` are the two public routes. Any other address renders `NotFoundView.vue` through the catch-all route.

`PUBLIC_ROUTE_NAMES` (`router/publicRoutes.ts`) is the allow-list for routes reachable without (or
despite) an approved session — extend it rather than adding one-off exceptions in the guard body.

## Access control

**`v-if="auth.isAdmin"` and the router's role/status redirects are presentational only — they are
not the security boundary.** The server enforces every gate independently (an active
administrator on every admin endpoint, an approved account everywhere else, both re-checked live via
`CurrentUserProvider` — see `server/CLAUDE.md`). Hiding a button or redirecting a route improves the
UX for a legitimate user; it does nothing against a client that calls the API directly. Don't reason
about client-side gating as if it were access control.

## Buefy/Bulma gotchas

- **Every `b-field` label is paired with its input**: `:label-for` on the field and the same id on the control, built from one `const fieldId = useId()` per component. Buefy puts `id` on the wrapper of `b-input` and `b-select`, so those also need `:compat-fallthrough="false"`; `NumberInput` handles that itself and `DateInput` takes `input-id`. A radio or checkbox group has no single input, so it takes `role` and `aria-label` instead. An icon-only button and a checkbox without visible text need a name (`aria-label`, or an `is-sr-only` span inside the checkbox).

- **Never write a global `.button { }` rule in `styles.css`.** Bulma 1.x button types
  (`is-success`, `is-danger`, etc.) set `--bulma-button-h/s/l` HSL variables that modifiers like
  `is-outlined` consume to compute colors. A global override with static values fights this
  cascade and breaks every typed/modifier button in the app. Scope button styling tightly instead
  (`.modal-card-head .button`, `.button.is-static`, `.button.is-ghost`).
- **Use `type="is-ghost"`, not `is-text`,** for transparent/icon-only buttons (subtle inline
  triggers, link-like actions). For per-row destructive icon actions (e.g. delete in a table row),
  use `type="is-danger" outlined`.
