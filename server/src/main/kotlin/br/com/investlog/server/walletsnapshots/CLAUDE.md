# Wallet snapshots

`walletsnapshots`' `WalletSnapshotScheduler` (23:45 daily, `America/Sao_Paulo`) writes the `wallet_daily_snapshots` and `holding_daily_snapshots` rows the reports in `notifications/CLAUDE.md`, the wallet detail deltas and the Overview read.

**Holding snapshots live and die with their holding.** `holding_id` has no foreign key, so every path that deletes a holding also calls `deleteHoldingSnapshots`, and a whole move calls `reassignHoldingSnapshots`, because deleting a wallet cascades through `wallet_id` and must not take the history of a holding that moved away.
