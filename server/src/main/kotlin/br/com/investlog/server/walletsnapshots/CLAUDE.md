# Wallet snapshots

`walletsnapshots`' `WalletSnapshotScheduler` (23:45 daily, `America/Sao_Paulo`) writes the `wallet_daily_snapshots` and `holding_daily_snapshots` rows the reports in `notifications/CLAUDE.md`, the wallet detail deltas and the Overview read. The same run then records each strategy, in its own transaction → `strategygoals/CLAUDE.md`.
