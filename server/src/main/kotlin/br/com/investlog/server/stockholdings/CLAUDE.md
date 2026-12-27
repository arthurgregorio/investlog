# Holdings

`stockholdings`, `cryptoholdings`, `fundholdings` — the three holding kinds, each nested under
`/private/v1/wallets/{walletId}/{stock|crypto|fund}-holdings` with the same CRUD shape (no list per wallet: `GET /holdings` lists them) plus a
child collection: `lots` for stocks and crypto, `contributions` for funds. They are separate
packages rather than one generic holdings package because the three kinds differ in their child
entity and in which fields are price-synced.

`PUT /{holdingId}/details` replaces everything that describes a holding in one transaction: `name`, `typeId`, `segmentId`, `strategyClassId`, plus `maturityDate`, both fee rates, `issuer`, `liquidity` and `fgcCoverage` for funds, so `null` clears an optional field. An `issuer` is trimmed like a name, blank becomes `NULL` and it is limited to 100 characters.

A fund's `current_value_updated_on` is set on create and by a `PATCH` that carries `currentValue`, even with the same number, using `MaturityCalendar.today()`. Contributions, withdrawals, reinvestments, wallet moves and edits change `current_value` without moving it, and any new writer must leave it alone. `PATCH` keeps only `currentPrice` (`currentValue` for funds) and `frozen`, where `null` means "keep". A ticker never changes. Names are trimmed by `TrimmedStringDeserializer` and limited to 100 characters on create and on edit; a blank stock or crypto name on create falls back to the ticker.
