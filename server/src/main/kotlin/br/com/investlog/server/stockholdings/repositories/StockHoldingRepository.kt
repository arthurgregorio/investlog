package br.com.investlog.server.stockholdings.repositories

import br.com.investlog.server.holdingledger.repositories.HoldingFigureFields
import br.com.investlog.server.holdingledger.repositories.StockIncomeFields
import br.com.investlog.server.jooq.finances.enums.WalletKind
import br.com.investlog.server.jooq.finances.tables.references.HOLDING_TYPES
import br.com.investlog.server.jooq.finances.tables.references.SEGMENTS
import br.com.investlog.server.jooq.finances.tables.references.STRATEGIES
import br.com.investlog.server.jooq.finances.tables.references.STRATEGY_CLASSES
import br.com.investlog.server.jooq.finances.tables.references.STOCK_HOLDINGS
import br.com.investlog.server.jooq.finances.tables.references.STOCK_LOTS
import br.com.investlog.server.jooq.finances.tables.references.WALLETS
import br.com.investlog.server.stockholdings.rest.payloads.LotCreateRequest
import br.com.investlog.server.stockholdings.rest.payloads.StockHoldingResponse
import br.com.investlog.server.walletsnapshots.repositories.deleteHoldingSnapshots
import org.jooq.DSLContext
import org.jooq.impl.DSL
import org.springframework.stereotype.Repository
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

@Repository
class StockHoldingRepository(
    private val dsl: DSLContext
) {

    fun create(
        walletInternalId: Long,
        typeInternalId: Long,
        segmentInternalId: Long?,
        strategyClassInternalId: Long?,
        ticker: String,
        name: String,
        currentPrice: BigDecimal?,
        lot: LotCreateRequest,
    ): StockHoldingResponse {
        val holdingId = dsl.insertInto(STOCK_HOLDINGS)
            .set(STOCK_HOLDINGS.WALLET_ID, walletInternalId)
            .set(STOCK_HOLDINGS.HOLDING_TYPE_ID, typeInternalId)
            .set(STOCK_HOLDINGS.SEGMENT_ID, segmentInternalId)
            .set(STOCK_HOLDINGS.STRATEGY_CLASS_ID, strategyClassInternalId)
            .set(STOCK_HOLDINGS.TICKER, ticker.uppercase())
            .set(STOCK_HOLDINGS.NAME, name)
            .set(STOCK_HOLDINGS.CURRENT_PRICE, currentPrice)
            .returning(STOCK_HOLDINGS.ID)
            .fetchSingle(STOCK_HOLDINGS.ID)!!

        dsl.insertInto(STOCK_LOTS)
            .set(STOCK_LOTS.STOCK_HOLDING_ID, holdingId)
            .set(STOCK_LOTS.LOT_DATE, lot.lotDate)
            .set(STOCK_LOTS.QUANTITY, lot.quantity)
            .set(STOCK_LOTS.PRICE, lot.price)
            .execute()

        return findByInternalId(holdingId, walletInternalId)!!
    }

    fun findByExternalId(walletInternalId: Long, externalId: UUID): StockHoldingResponse? {
        val internalId = findInternalId(walletInternalId, externalId) ?: return null
        return findByInternalId(internalId, walletInternalId)
    }

    fun findInternalId(walletInternalId: Long, externalId: UUID): Long? =
        dsl.select(STOCK_HOLDINGS.ID)
            .from(STOCK_HOLDINGS)
            .where(STOCK_HOLDINGS.WALLET_ID.eq(walletInternalId))
            .and(STOCK_HOLDINGS.EXTERNAL_ID.eq(externalId))
            .fetchOne(STOCK_HOLDINGS.ID)

    fun isFrozen(internalId: Long): Boolean =
        dsl.select(STOCK_HOLDINGS.FROZEN)
            .from(STOCK_HOLDINGS)
            .where(STOCK_HOLDINGS.ID.eq(internalId))
            .fetchSingle(STOCK_HOLDINGS.FROZEN)!!

    fun updateDetails(
        holdingInternalId: Long,
        typeInternalId: Long,
        segmentInternalId: Long?,
        name: String,
    ) {
        dsl.update(STOCK_HOLDINGS)
            .set(STOCK_HOLDINGS.HOLDING_TYPE_ID, typeInternalId)
            .set(STOCK_HOLDINGS.SEGMENT_ID, segmentInternalId)
            .set(STOCK_HOLDINGS.NAME, name)
            .set(STOCK_HOLDINGS.UPDATED_AT, OffsetDateTime.now())
            .where(STOCK_HOLDINGS.ID.eq(holdingInternalId))
            .execute()
    }

    fun update(
        walletInternalId: Long,
        externalId: UUID,
        currentPrice: BigDecimal?,
        frozen: Boolean?,
    ): StockHoldingResponse? {
        val existing = dsl.selectFrom(STOCK_HOLDINGS)
            .where(STOCK_HOLDINGS.WALLET_ID.eq(walletInternalId))
            .and(STOCK_HOLDINGS.EXTERNAL_ID.eq(externalId))
            .fetchOne() ?: return null

        dsl.update(STOCK_HOLDINGS)
            .set(STOCK_HOLDINGS.CURRENT_PRICE, currentPrice ?: existing.currentPrice)
            .set(STOCK_HOLDINGS.FROZEN, frozen ?: existing.frozen!!)
            .set(STOCK_HOLDINGS.UPDATED_AT, OffsetDateTime.now())
            .where(STOCK_HOLDINGS.ID.eq(existing.id))
            .execute()

        return findByInternalId(existing.id!!, walletInternalId)
    }

    fun deleteByExternalId(walletInternalId: Long, externalId: UUID): Int {
        val holdingId = dsl.deleteFrom(STOCK_HOLDINGS)
            .where(STOCK_HOLDINGS.WALLET_ID.eq(walletInternalId))
            .and(STOCK_HOLDINGS.EXTERNAL_ID.eq(externalId))
            .returning(STOCK_HOLDINGS.ID)
            .fetchOne(STOCK_HOLDINGS.ID) ?: return 0
        dsl.deleteHoldingSnapshots(WalletKind.STOCKS, listOf(holdingId))
        return 1
    }

    private fun findByInternalId(internalId: Long, walletInternalId: Long): StockHoldingResponse? {
        val wallets = WALLETS.`as`("wallets")
        val holdingTypes = HOLDING_TYPES.`as`("holding_types")
        val segments = SEGMENTS.`as`("segments")
        val stockHoldings = STOCK_HOLDINGS.`as`("stock_holdings")
        val strategyClasses = STRATEGY_CLASSES.`as`("strategy_classes")
        val strategies = STRATEGIES.`as`("strategies")

        val figures = HoldingFigureFields(WalletKind.STOCKS, stockHoldings.ID)
        val income = StockIncomeFields(stockHoldings.ID)

        return dsl.select(
            stockHoldings.EXTERNAL_ID,
            wallets.EXTERNAL_ID,
            holdingTypes.EXTERNAL_ID,
            holdingTypes.NAME,
            segments.EXTERNAL_ID,
            segments.NAME,
            stockHoldings.TICKER,
            stockHoldings.NAME,
            stockHoldings.CURRENT_PRICE,
            stockHoldings.FROZEN,
            strategies.EXTERNAL_ID,
            strategies.NAME,
            strategyClasses.EXTERNAL_ID,
            strategyClasses.NAME,
            figures.movementCount,
            figures.firstPurchaseDate,
            figures.realizedProfit,
            income.total,
            income.lastType
        )
            .from(stockHoldings)
            .join(wallets).on(wallets.ID.eq(stockHoldings.WALLET_ID))
            .join(holdingTypes).on(holdingTypes.ID.eq(stockHoldings.HOLDING_TYPE_ID))
            .leftJoin(segments).on(segments.ID.eq(stockHoldings.SEGMENT_ID))
            .join(strategyClasses).on(strategyClasses.ID.eq(stockHoldings.STRATEGY_CLASS_ID))
            .join(strategies).on(strategies.ID.eq(strategyClasses.STRATEGY_ID))
            .where(stockHoldings.ID.eq(internalId))
            .and(stockHoldings.WALLET_ID.eq(walletInternalId))
            .fetchOne { record ->
                StockHoldingResponse(
                    id = record.get(stockHoldings.EXTERNAL_ID)!!,
                    walletId = record.get(wallets.EXTERNAL_ID)!!,
                    typeId = record.get(holdingTypes.EXTERNAL_ID)!!,
                    typeName = record.get(holdingTypes.NAME)!!,
                    segmentId = record.get(segments.EXTERNAL_ID),
                    segmentName = record.get(segments.NAME),
                    ticker = record.get(stockHoldings.TICKER)!!,
                    name = record.get(stockHoldings.NAME)!!,
                    currentPrice = record.get(stockHoldings.CURRENT_PRICE),
                    frozen = record.get(stockHoldings.FROZEN)!!,
                    strategyId = record.get(strategies.EXTERNAL_ID)!!,
                    strategyName = record.get(strategies.NAME)!!,
                    strategyClassId = record.get(strategyClasses.EXTERNAL_ID)!!,
                    strategyClassName = record.get(strategyClasses.NAME)!!,
                    movementCount = record.get(figures.movementCount)!!,
                    firstPurchaseDate = record.get(figures.firstPurchaseDate),
                    realizedProfit = record.get(figures.realizedProfit),
                    incomeTotal = record.get(income.total),
                    lastIncomeType = record.get(income.lastType),
                )
            }
    }
}
