package br.com.investlog.server.cryptopricesync.repositories

import br.com.investlog.server.jooq.finances.enums.HoldingStatus
import br.com.investlog.server.jooq.finances.enums.WalletKind
import br.com.investlog.server.jooq.finances.tables.references.CRYPTO_HOLDINGS
import br.com.investlog.server.jooq.finances.tables.references.WALLETS
import org.jooq.DSLContext
import org.jooq.impl.DSL
import org.springframework.stereotype.Repository
import java.math.BigDecimal
import java.time.OffsetDateTime

@Repository
class CryptoPriceSyncRepository(
    private val dsl: DSLContext
) {

    fun findActiveHoldings(): List<CryptoQuoteTarget> =
        dsl.select(CRYPTO_HOLDINGS.ID, CRYPTO_HOLDINGS.TICKER, WALLETS.CURRENCY, CRYPTO_HOLDINGS.CURRENT_PRICE)
            .from(CRYPTO_HOLDINGS)
            .join(WALLETS).on(WALLETS.ID.eq(CRYPTO_HOLDINGS.WALLET_ID))
            .where(CRYPTO_HOLDINGS.STATUS.eq(HoldingStatus.ACTIVE))
            .and(WALLETS.KIND.eq(WalletKind.CRYPTO))
            .orderBy(CRYPTO_HOLDINGS.TICKER, WALLETS.CURRENCY, CRYPTO_HOLDINGS.ID)
            .fetch { record ->
                CryptoQuoteTarget(
                    holdingId = record.get(CRYPTO_HOLDINGS.ID)!!,
                    ticker = record.get(CRYPTO_HOLDINGS.TICKER)!!,
                    currency = record.get(WALLETS.CURRENCY)!!,
                    previousPrice = record.get(CRYPTO_HOLDINGS.CURRENT_PRICE),
                )
            }

    fun updatePrices(updates: List<CryptoPriceUpdate>): Int {
        if (updates.isEmpty()) return 0

        val rows = updates.map { update ->
            DSL.row(
                DSL.value(update.target.holdingId),
                DSL.value(update.target.ticker),
                DSL.value(update.target.currency),
                DSL.cast(update.target.previousPrice, CRYPTO_HOLDINGS.CURRENT_PRICE.dataType),
                DSL.cast(update.price, CRYPTO_HOLDINGS.CURRENT_PRICE.dataType),
            )
        }
        val quotes = DSL.values(*rows.toTypedArray()).`as`("quotes", "holding_id", "ticker", "currency", "previous_price", "price")

        return dsl.update(CRYPTO_HOLDINGS)
            .set(CRYPTO_HOLDINGS.CURRENT_PRICE, quotes.field("price", BigDecimal::class.java))
            .set(CRYPTO_HOLDINGS.UPDATED_AT, OffsetDateTime.now())
            .from(quotes)
            .where(CRYPTO_HOLDINGS.ID.eq(quotes.field("holding_id", Long::class.javaObjectType)))
            .and(CRYPTO_HOLDINGS.STATUS.eq(HoldingStatus.ACTIVE))
            .and(CRYPTO_HOLDINGS.TICKER.eq(quotes.field("ticker", String::class.java)))
            .and(CRYPTO_HOLDINGS.CURRENT_PRICE.isNotDistinctFrom(quotes.field("previous_price", BigDecimal::class.java)))
            .andExists(
                DSL.selectOne()
                    .from(WALLETS)
                    .where(WALLETS.ID.eq(CRYPTO_HOLDINGS.WALLET_ID))
                    .and(WALLETS.CURRENCY.eq(quotes.field("currency", String::class.java)))
            )
            .execute()
    }
}
