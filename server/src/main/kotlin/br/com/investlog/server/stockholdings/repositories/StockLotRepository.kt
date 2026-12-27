package br.com.investlog.server.stockholdings.repositories

import br.com.investlog.server.jooq.finances.enums.WalletKind
import br.com.investlog.server.jooq.finances.tables.records.StockLotsRecord
import br.com.investlog.server.jooq.finances.tables.references.STOCK_LOTS
import org.jooq.DSLContext
import org.springframework.stereotype.Repository

@Repository
class StockLotRepository(dsl: DSLContext) : LotRepository<StockLotsRecord>(
    dsl,
    Columns(
        kind = WalletKind.STOCKS,
        externalId = STOCK_LOTS.EXTERNAL_ID,
        holdingId = STOCK_LOTS.STOCK_HOLDING_ID,
        lotDate = STOCK_LOTS.LOT_DATE,
        quantity = STOCK_LOTS.QUANTITY,
        price = STOCK_LOTS.PRICE,
        purchaseAmount = STOCK_LOTS.PURCHASE_AMOUNT,
    ),
)
