# Overview

`overview` — `GET /private/v1/overview` (portfolio summary: `baseCurrency`, totals, per-kind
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

Every read of `capital_timeline` or `wallet_cash` replays each of the user's wallets, so one load of the three endpoints replays a wallet five times and no more (issue #737): the summary reads both once, the series reads the timeline once (its last point is `ownMoney`) and the cash once, and the month reads only the timeline, since `totalGain` leaves cash out. `findCashTotals` reads `wallet_cash` inside a materialized CTE on purpose: inlined, each reference to `cash` would replay the wallet again.
