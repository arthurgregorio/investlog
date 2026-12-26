# Strategy history and goals

`GET`/`PUT`/`DELETE /strategies/{strategyId}/goal` keep at most one goal per strategy in `finances.strategy_goals`; the default strategy answers 400. A goal with a start date stores an anchor date and start value (BRL), set when it is created or its start date changes: the live value when it starts today or nothing is recorded, otherwise the last record up to the start date, or the first one. Rules per type live in `GoalRules`.

`strategygoals` (issue #483). `StrategySnapshotService` runs from `WalletSnapshotScheduler` after the wallet capture, behind `wallet_snapshot_enabled`, in its own `REPEATABLE_READ` transaction. It writes one `finances.strategy_daily_snapshots` row per non-default strategy (BRL value, money in, money out and a time-weighted `return_index`) and replaces `finances.strategy_positions`, what each holding looked like at that capture. Neither table is ever cleaned by retention.

`StrategyFlowCalculator` tells money moved apart from return, in order: wallet moves since the last capture carry a share of the stored position, then strategy changes and deletions move its value, then each holding's lots, contributions, exits and payments are compared with its position. A fund contribution whose current value is updated later shows a dip that cancels when the value is updated; that limit is accepted and kept as a test.
