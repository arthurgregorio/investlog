# Configurations

`configurations` — `GET /private/v1/configurations`, `PATCH /private/v1/configurations/{key}`.
Runtime feature toggles keyed by `ConfigurationKey`; this is what gates the price-sync jobs.

Each key declares its `acceptedValues`, and `update` answers 400 to anything else: `true`/`false` for the toggles, the names of `SnapshotRetention` (`TWO_MONTHS`, `SIX_MONTHS`, `ONE_YEAR`, `FOREVER`) for `snapshot_retention`, which `walletsnapshots/CLAUDE.md` describes. `snapshotRetention()` reads an unknown stored value as `FOREVER`, so a bad row never deletes anything.
