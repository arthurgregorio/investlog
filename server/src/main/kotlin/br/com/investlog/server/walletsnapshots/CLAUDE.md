# Wallet snapshots

`walletsnapshots`' `WalletSnapshotScheduler` (23:45 daily, `America/Sao_Paulo`) writes the `wallet_daily_snapshots` and `holding_daily_snapshots` rows the reports in `notifications/CLAUDE.md`, the wallet detail deltas and the Overview read. The same run then records each strategy, in its own transaction → `strategygoals/CLAUDE.md`.

**Holding snapshots live and die with their holding.** `holding_id` has no foreign key, so every path that deletes a holding also calls `deleteHoldingSnapshots`, and a whole move calls `reassignHoldingSnapshots`, because deleting a wallet cascades through `wallet_id` and must not take the history of a holding that moved away.

`SnapshotRetentionScheduler` (03:00 on the 1st, `America/Sao_Paulo`) is the only job that deletes them (issue #785), following the `snapshot_retention` setting (`configurations/CLAUDE.md`). The cutoff is the first day of the current month minus the chosen months. Holding snapshots before it are all deleted; of the wallet snapshots before it, the latest of each wallet in each calendar month is kept, because `GET /overview/series` reads it. It does nothing with `FOREVER` or in demo mode, ignores `wallet_snapshot_enabled`, and deletes from no other table. Changing the setting runs nothing until the next 1st.
