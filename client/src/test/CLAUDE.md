# Test setup and coverage

`src/test/setup.ts` runs before every file (`test.setupFiles`) and does the bootstrapping no test should repeat: it installs Buefy into `@vue/test-utils`' global config, and clears `document.body` after each test because Buefy's `append-to-body` components teleport outside the wrapper. It also installs a `window.matchMedia` stub (jsdom has none) that starts on a wide screen before every test; `setPhoneViewport(true)` from `test/viewport.ts` switches to the phone layout.

## Builders

Never write a `HoldingRow`, `WalletResponse` or `PagedResponse` literal in a test: build it with `holdingRow(overrides)` (`holdingRowFixture.ts`), `walletResponse(overrides)` (`walletResponseFixture.ts`) or `pagedResponse(content, pageOverrides)` (`pagedResponseFixture.ts`), so a new required field changes one file.

## Selectors

Select by role, label or text, otherwise by `data-testid`; never by position in the DOM or by a class that only styles. `queries.ts` has `buttonByText` and `fieldByLabel`. Read state from `classes()` on an element selected that way.

## Coverage ratchet

The only way to make a coverage regression pass CI is to lower a threshold, and a PR never does that. Set each floor to what the suite actually reaches, not to a round target: Vue templates are dense with defensive `?.` and `?? 0` fallbacks that v8 counts as branches and no realistic test drives both sides of, so branches is the metric to watch when a new view lands.
