package br.com.investlog.server.stockpricesync.repositories

import br.com.investlog.server.jooq.finances.enums.HoldingStatus
import br.com.investlog.server.jooq.finances.tables.references.STOCK_HOLDINGS
import org.jooq.DSLContext
import org.jooq.impl.DSL
import org.springframework.stereotype.Repository
import java.math.BigDecimal
import java.time.OffsetDateTime

@Repository
class StockPriceSyncRepository(
    private val dsl: DSLContext
) {

    fun findActiveHoldings(): List<StockQuoteTarget> =
        dsl.select(STOCK_HOLDINGS.ID, STOCK_HOLDINGS.TICKER, STOCK_HOLDINGS.CURRENT_PRICE)
            .from(STOCK_HOLDINGS)
            .where(STOCK_HOLDINGS.STATUS.eq(HoldingStatus.ACTIVE))
            .orderBy(STOCK_HOLDINGS.TICKER, STOCK_HOLDINGS.ID)
            .fetch { record ->
                StockQuoteTarget(
                    holdingId = record.get(STOCK_HOLDINGS.ID)!!,
                    ticker = record.get(STOCK_HOLDINGS.TICKER)!!,
                    previousPrice = record.get(STOCK_HOLDINGS.CURRENT_PRICE),
                )
            }

    fun updatePrices(updates: List<StockPriceUpdate>): Int {
        if (updates.isEmpty()) return 0

        val rows = updates.map { update ->
            DSL.row(
                DSL.value(update.target.holdingId),
                DSL.value(update.target.ticker),
                DSL.cast(update.target.previousPrice, STOCK_HOLDINGS.CURRENT_PRICE.dataType),
                DSL.cast(update.price, STOCK_HOLDINGS.CURRENT_PRICE.dataType),
            )
        }
        val quotes = DSL.values(*rows.toTypedArray()).`as`("quotes", "holding_id", "ticker", "previous_price", "price")

        return dsl.update(STOCK_HOLDINGS)
            .set(STOCK_HOLDINGS.CURRENT_PRICE, quotes.field("price", BigDecimal::class.java))
            .set(STOCK_HOLDINGS.UPDATED_AT, OffsetDateTime.now())
            .from(quotes)
            .where(STOCK_HOLDINGS.ID.eq(quotes.field("holding_id", Long::class.javaObjectType)))
            .and(STOCK_HOLDINGS.STATUS.eq(HoldingStatus.ACTIVE))
            .and(STOCK_HOLDINGS.TICKER.eq(quotes.field("ticker", String::class.java)))
            .and(STOCK_HOLDINGS.CURRENT_PRICE.isNotDistinctFrom(quotes.field("previous_price", BigDecimal::class.java)))
            .execute()
    }
}
