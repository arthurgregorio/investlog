# Currency rates

`currencyrates` — `GET`/`PUT /private/v1/currency-rates`, addressed by `currencyCode` (not
`external_id`); `PUT` upserts the rate, in the base currency. The base is always BRL
(`BASE_CURRENCY`): its rate is 1 and `PUT /currency-rates/BRL` answers 400. Owns `CurrencyCode` (`currencyrates/rest/payloads/CurrencyCode.kt`) — the
typed enum used as the path variable here and imported cross-package by `profile` for
`preferredCurrency`.
