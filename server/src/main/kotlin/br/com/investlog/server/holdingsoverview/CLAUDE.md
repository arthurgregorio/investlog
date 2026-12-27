# Holdings overview

`holdingsoverview` — `GET /private/v1/holdings` with optional `kind` filter and Spring
`Pageable` for server-side pagination. Returns `HoldingRowResponse` rows from the
`holdings_overview` VIEW, which carries the owner (`user_id`), the wallet's `wallet_external_id`, `wallet_name` and `wallet_currency`, and the `gain` and `gain_pct` columns, so the repository joins nothing and computes nothing. `gain_pct` is `ROUND(ratio, 10) * 100` — the ratio is rounded to ten places *before* scaling, which is how the Kotlin it replaced behaved and what keeps the payload digits unchanged.

Fund rows carry `issuer`, `liquidity`, `fgcCoverage`, `valueUpdatedOn` and `daysSinceValueUpdate`, all `null` for stocks and crypto. `holdings_report_rows` merges by `issuer` and has none of the other four, so `GET /holdings/report` fills only the issuer. `GET /holdings/issuers` lists the distinct issuers of the current user's funds, any status, for the client's suggestions.

**Every sort of `GET /holdings` ends in the external id.** Sort values repeat across holdings (every row of a wallet under `sort=wallet`), and without a unique last field PostgreSQL may return the same row on two pages and skip another.
