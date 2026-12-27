package br.com.investlog.server.strategygoals.repositories

import br.com.investlog.server.jooq.finances.enums.HoldingStatus
import br.com.investlog.server.jooq.finances.enums.WalletKind
import br.com.investlog.server.jooq.finances.tables.references.CRYPTO_HOLDINGS
import br.com.investlog.server.jooq.finances.tables.references.FUND_HOLDINGS
import br.com.investlog.server.jooq.finances.tables.references.HOLDINGS_VALUED
import br.com.investlog.server.jooq.finances.tables.references.HOLDING_STRATEGY_CLASSES
import br.com.investlog.server.jooq.finances.tables.references.RESULTS
import br.com.investlog.server.jooq.finances.tables.references.STOCK_HOLDINGS
import br.com.investlog.server.jooq.finances.tables.references.STOCK_INCOME
import br.com.investlog.server.jooq.finances.tables.references.STRATEGIES
import br.com.investlog.server.jooq.finances.tables.references.STRATEGY_CLASSES
import org.jooq.DSLContext
import org.jooq.impl.DSL
import org.springframework.stereotype.Repository
import java.math.BigDecimal
import java.time.LocalDate

@Repository
class StrategyHoldingRepository(private val dsl: DSLContext) {

    private data class Exits(val quantity: BigDecimal?, val cost: BigDecimal, val proceeds: BigDecimal)

    private val bookedValue = DSL.`when`(HOLDINGS_VALUED.STATUS.eq(HoldingStatus.COMPLETED), BigDecimal.ZERO)
        .otherwise(DSL.coalesce(HOLDINGS_VALUED.CURRENT_VALUE_ANCHOR, HOLDINGS_VALUED.COST_BASIS_ANCHOR))

    private val classOfValuedHolding = HOLDING_STRATEGY_CLASSES.KIND.eq(HOLDINGS_VALUED.KIND)
        .and(HOLDING_STRATEGY_CLASSES.HOLDING_ID.eq(HOLDINGS_VALUED.HOLDING_ID))
        .and(HOLDING_STRATEGY_CLASSES.USER_ID.eq(HOLDINGS_VALUED.USER_ID))

    fun findStrategyIncome(userId: Long, strategyId: Long, from: LocalDate, to: LocalDate): List<DatedAmount> {
        val amount = STOCK_INCOME.NET_AMOUNT.mul(HOLDINGS_VALUED.RATE)

        return dsl.select(STOCK_INCOME.INCOME_DATE, amount)
            .from(STOCK_INCOME)
            .join(HOLDINGS_VALUED)
            .on(HOLDINGS_VALUED.KIND.eq(WalletKind.STOCKS).and(HOLDINGS_VALUED.HOLDING_ID.eq(STOCK_INCOME.STOCK_HOLDING_ID)))
            .join(HOLDING_STRATEGY_CLASSES).on(classOfValuedHolding)
            .join(STRATEGY_CLASSES).on(STRATEGY_CLASSES.ID.eq(HOLDING_STRATEGY_CLASSES.STRATEGY_CLASS_ID))
            .where(HOLDINGS_VALUED.USER_ID.eq(userId))
            .and(STRATEGY_CLASSES.STRATEGY_ID.eq(strategyId))
            .and(STOCK_INCOME.INCOME_DATE.between(from, to))
            .fetch { record -> DatedAmount(record.get(STOCK_INCOME.INCOME_DATE)!!, record.get(amount)!!) }
    }

    fun findStrategyValues(userId: Long): Map<Long, BigDecimal> {
        val value = DSL.sum(bookedValue)

        return dsl.select(STRATEGY_CLASSES.STRATEGY_ID, value)
            .from(HOLDINGS_VALUED)
            .join(HOLDING_STRATEGY_CLASSES).on(classOfValuedHolding)
            .join(STRATEGY_CLASSES).on(STRATEGY_CLASSES.ID.eq(HOLDING_STRATEGY_CLASSES.STRATEGY_CLASS_ID))
            .join(STRATEGIES)
            .on(STRATEGIES.ID.eq(STRATEGY_CLASSES.STRATEGY_ID))
            .and(STRATEGIES.USER_ID.eq(HOLDINGS_VALUED.USER_ID))
            .where(HOLDINGS_VALUED.USER_ID.eq(userId))
            .groupBy(STRATEGY_CLASSES.STRATEGY_ID)
            .fetch()
            .associate { record -> record.get(STRATEGY_CLASSES.STRATEGY_ID)!! to record.get(value)!! }
    }

    fun findEveryHolding(): List<CapturedHolding> {
        val exits = findExits()
        val income = findNetIncome()
        val createdAt = DSL.coalesce(STOCK_HOLDINGS.CREATED_AT, CRYPTO_HOLDINGS.CREATED_AT, FUND_HOLDINGS.CREATED_AT)

        return dsl.select(
            HOLDINGS_VALUED.HOLDING_ID,
            HOLDINGS_VALUED.EXTERNAL_ID,
            HOLDINGS_VALUED.KIND,
            HOLDINGS_VALUED.USER_ID,
            HOLDINGS_VALUED.QUANTITY,
            HOLDINGS_VALUED.CURRENT_PRICE,
            HOLDINGS_VALUED.COST_BASIS,
            HOLDINGS_VALUED.RATE,
            bookedValue,
            HOLDINGS_VALUED.CURRENT_VALUE_ANCHOR,
            STRATEGIES.ID,
            STRATEGIES.IS_DEFAULT,
            createdAt,
        )
            .from(HOLDINGS_VALUED)
            .join(HOLDING_STRATEGY_CLASSES).on(classOfValuedHolding)
            .join(STRATEGY_CLASSES).on(STRATEGY_CLASSES.ID.eq(HOLDING_STRATEGY_CLASSES.STRATEGY_CLASS_ID))
            .join(STRATEGIES)
            .on(STRATEGIES.ID.eq(STRATEGY_CLASSES.STRATEGY_ID))
            .and(STRATEGIES.USER_ID.eq(HOLDINGS_VALUED.USER_ID))
            .leftJoin(STOCK_HOLDINGS)
            .on(HOLDINGS_VALUED.KIND.eq(WalletKind.STOCKS).and(STOCK_HOLDINGS.ID.eq(HOLDINGS_VALUED.HOLDING_ID)))
            .leftJoin(CRYPTO_HOLDINGS)
            .on(HOLDINGS_VALUED.KIND.eq(WalletKind.CRYPTO).and(CRYPTO_HOLDINGS.ID.eq(HOLDINGS_VALUED.HOLDING_ID)))
            .leftJoin(FUND_HOLDINGS)
            .on(HOLDINGS_VALUED.KIND.eq(WalletKind.FUNDS).and(FUND_HOLDINGS.ID.eq(HOLDINGS_VALUED.HOLDING_ID)))
            .fetch { record ->
                val kind = record.get(HOLDINGS_VALUED.KIND)!!
                val holding = kind to record.get(HOLDINGS_VALUED.HOLDING_ID)!!
                val exited = exits[holding]
                val marketValue = record.get(HOLDINGS_VALUED.CURRENT_VALUE_ANCHOR)
                val quantity = record.get(HOLDINGS_VALUED.QUANTITY)

                CapturedHolding(
                    key = HoldingKey(kind, record.get(HOLDINGS_VALUED.EXTERNAL_ID)!!),
                    userId = record.get(HOLDINGS_VALUED.USER_ID)!!,
                    strategyId = record.get(STRATEGIES.ID)!!.takeUnless { record.get(STRATEGIES.IS_DEFAULT)!! },
                    createdAt = record.get(createdAt)!!,
                    value = record.get(bookedValue)!!,
                    valuedAtCost = marketValue == null,
                    quantity = quantity,
                    costBasis = record.get(HOLDINGS_VALUED.COST_BASIS)!!,
                    exitedQuantity = quantity?.let { exited?.quantity ?: BigDecimal.ZERO },
                    exitedCost = exited?.cost ?: BigDecimal.ZERO,
                    exitProceeds = exited?.proceeds ?: BigDecimal.ZERO,
                    netIncome = income[holding] ?: BigDecimal.ZERO,
                    currentPrice = record.get(HOLDINGS_VALUED.CURRENT_PRICE),
                    rate = record.get(HOLDINGS_VALUED.RATE)!!,
                )
            }
    }

    private fun findExits(): Map<Pair<WalletKind, Long>, Exits> {
        val quantity = DSL.sum(RESULTS.QUANTITY)
        val cost = DSL.sum(RESULTS.COST_BASIS)
        val proceeds = DSL.sum(RESULTS.NET_AMOUNT)

        return dsl.select(RESULTS.STOCK_HOLDING_ID, RESULTS.CRYPTO_HOLDING_ID, RESULTS.FUND_HOLDING_ID, quantity, cost, proceeds)
            .from(RESULTS)
            .groupBy(RESULTS.STOCK_HOLDING_ID, RESULTS.CRYPTO_HOLDING_ID, RESULTS.FUND_HOLDING_ID)
            .fetch()
            .associate { record ->
                val holding = record.get(RESULTS.STOCK_HOLDING_ID)?.let { holdingId -> WalletKind.STOCKS to holdingId }
                    ?: record.get(RESULTS.CRYPTO_HOLDING_ID)?.let { holdingId -> WalletKind.CRYPTO to holdingId }
                    ?: (WalletKind.FUNDS to record.get(RESULTS.FUND_HOLDING_ID)!!)

                holding to Exits(record.get(quantity), record.get(cost)!!, record.get(proceeds)!!)
            }
    }

    private fun findNetIncome(): Map<Pair<WalletKind, Long>, BigDecimal> {
        val netAmount = DSL.sum(STOCK_INCOME.NET_AMOUNT)

        return dsl.select(STOCK_INCOME.STOCK_HOLDING_ID, netAmount)
            .from(STOCK_INCOME)
            .groupBy(STOCK_INCOME.STOCK_HOLDING_ID)
            .fetch()
            .associate { record ->
                (WalletKind.STOCKS to record.get(STOCK_INCOME.STOCK_HOLDING_ID)!!) to record.get(netAmount)!!
            }
    }
}
