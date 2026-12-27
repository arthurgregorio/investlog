package br.com.investlog.server.cryptoholdings.repositories

import br.com.investlog.server.jooq.finances.enums.WalletKind
import br.com.investlog.server.jooq.finances.tables.records.CryptoLotsRecord
import br.com.investlog.server.jooq.finances.tables.references.CRYPTO_LOTS
import br.com.investlog.server.shared.utils.resultHoldingColumnOf
import br.com.investlog.server.stockholdings.repositories.LotRepository
import org.jooq.DSLContext
import org.springframework.stereotype.Repository

@Repository
class CryptoLotRepository(dsl: DSLContext) : LotRepository<CryptoLotsRecord>(
    dsl,
    Columns(
        resultHoldingId = resultHoldingColumnOf(WalletKind.CRYPTO),
        externalId = CRYPTO_LOTS.EXTERNAL_ID,
        holdingId = CRYPTO_LOTS.CRYPTO_HOLDING_ID,
        lotDate = CRYPTO_LOTS.LOT_DATE,
        quantity = CRYPTO_LOTS.QUANTITY,
        price = CRYPTO_LOTS.PRICE,
        purchaseAmount = CRYPTO_LOTS.PURCHASE_AMOUNT,
    ),
)
