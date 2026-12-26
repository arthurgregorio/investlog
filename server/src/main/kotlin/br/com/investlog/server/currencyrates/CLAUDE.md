# Currency rates

`currencyrates` — `GET`/`PUT /private/v1/currency-rates`, addressed by `currencyCode` (not
`external_id`); `PUT` upserts and, when `isBase: true`, clears the previous base row in the
same transaction. Owns `CurrencyCode` (`currencyrates/rest/payloads/CurrencyCode.kt`) — the
typed enum used as the path variable here and imported cross-package by `profile` for
`preferredCurrency`.
