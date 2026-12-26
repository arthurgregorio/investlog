# Holdings

`stockholdings`, `cryptoholdings`, `fundholdings` — the three holding kinds, each nested under
`/private/v1/wallets/{walletId}/{stock|crypto|fund}-holdings` with the same CRUD shape plus a
child collection: `lots` for stocks and crypto, `contributions` for funds. They are separate
packages rather than one generic holdings package because the three kinds differ in their child
entity and in which fields are price-synced.
