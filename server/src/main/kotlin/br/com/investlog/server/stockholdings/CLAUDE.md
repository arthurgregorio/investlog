# Holdings

`stockholdings`, `cryptoholdings`, `fundholdings` — the three holding kinds, each nested under
`/private/v1/wallets/{walletId}/{stock|crypto|fund}-holdings` with the same CRUD shape plus a
child collection: `lots` for stocks and crypto, `contributions` for funds. They are separate
packages rather than one generic holdings package because the three kinds differ in their child
entity and in which fields are price-synced.

`PUT /{holdingId}/details` replaces everything that describes a holding in one transaction: `name`, `typeId`, `segmentId`, `strategyClassId`, plus `maturityDate` and both fee rates for funds, so `null` clears an optional field. `PATCH` keeps only `currentPrice` (`currentValue` for funds) and `frozen`, where `null` means "keep". A ticker never changes. Names are trimmed by `TrimmedStringDeserializer` and limited to 100 characters on create and on edit; a blank stock or crypto name on create falls back to the ticker.
