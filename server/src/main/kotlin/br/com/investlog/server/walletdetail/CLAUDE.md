# Wallet detail

`walletdetail` serves `GET /private/v1/wallets/{externalId}/detail`, the single payload behind the per-wallet dashboard (issue #212). It assembles five sections that would otherwise be five client round-trips: header figures, the snapshot series with day/week/month deltas, best and worst performer, the largest holding's share, and an activity summary.

This one earns its `@Service`. `WalletDetailService` runs three repository queries and derives everything else in Kotlin, so it is not the controller-to-repository passthrough the convention tells you to skip.

**The wallet's investment list is deliberately absent.** The client reuses `GET /private/v1/holdings?walletId=`, which is already paginated and already backs the investments table; duplicating it here would mean a second, unpaginated code path for the same rows.

**Deltas are snapshot-to-snapshot, not snapshot-to-live.** `changeOver` compares the latest snapshot against the most recent one at or before `latest - N days`, and returns null when no such snapshot exists. A wallet gets an empty series and three null deltas until `walletsnapshots` has been collecting for long enough, which is why #174 shipped first.

**`findTransactionSummary` unions stock lots, crypto lots and fund contributions and aggregates them in SQL.** The three child tables name the date differently, so the union aliases it to `transaction_date`; only the count and the earliest date leave the database, so the query returns one row however many lots a wallet has.
