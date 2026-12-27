package br.com.investlog.server.overview.repositories

import br.com.investlog.server.jooq.finances.enums.HoldingStatus
import br.com.investlog.server.jooq.finances.enums.WalletKind
import br.com.investlog.server.jooq.finances.tables.references.CAPITAL_TIMELINE
import br.com.investlog.server.jooq.finances.tables.references.CURRENCY_RATES
import br.com.investlog.server.jooq.finances.tables.references.HOLDINGS_OVERVIEW
import br.com.investlog.server.jooq.finances.tables.references.HOLDINGS_VALUED
import br.com.investlog.server.jooq.finances.tables.references.HOLDING_DAILY_SNAPSHOTS
import br.com.investlog.server.jooq.finances.tables.references.STOCK_HOLDINGS
import br.com.investlog.server.jooq.finances.tables.references.STOCK_INCOME
import br.com.investlog.server.jooq.finances.tables.references.WALLETS
import br.com.investlog.server.jooq.finances.tables.references.WALLET_CASH
import br.com.investlog.server.jooq.finances.tables.references.WALLET_DAILY_SNAPSHOTS
import br.com.investlog.server.overview.rest.payloads.KindSummaryResponse
import br.com.investlog.server.overview.rest.payloads.PortfolioSummaryResponse
import org.jooq.Condition
import org.jooq.DatePart
import org.jooq.SortField
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.impl.DSL
import org.jooq.impl.SQLDataType
import org.springframework.stereotype.Repository
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth

@Repository
class OverviewRepository(private val dsl: DSLContext) {

    fun findSummary(userId: Long, displayCurrency: String): PortfolioSummaryResponse {
        val positions = findPositions(userId, displayCurrency)
        val cash = findCashTotals(userId, displayCurrency)
        val totalCurrentValue = positions.value.plusCash(cash.total)
        val capital = findCapitalTotals(userId, displayCurrency)
        val lifetimeResult = totalCurrentValue - capital.ownMoney

        return PortfolioSummaryResponse(
            displayCurrency = displayCurrency,
            totalCostBasis = positions.costBasis,
            totalCurrentValue = totalCurrentValue,
            totalCash = cash.total,
            totalGain = positions.gain,
            totalGainPct = gainPct(positions.gain, positions.costBasis),
            positionsValue = positions.value,
            ownMoney = capital.ownMoney,
            realizedProfit = capital.reinvestedProfit,
            lifetimeResult = lifetimeResult,
            lifetimeResultPct = gainPct(lifetimeResult, capital.ownMoney),
            unpricedHoldingCount = positions.unpricedHoldingCount,
            cashWalletCount = cash.walletCount,
            kindSummaries = positions.kindSummaries,
        )
    }

    fun findCurrentValue(userId: Long, displayCurrency: String): BigDecimal =
        findPositions(userId, displayCurrency).value.plusCash(findCashTotals(userId, displayCurrency).total)

    fun findTotalGain(userId: Long, displayCurrency: String): BigDecimal =
        findPositions(userId, displayCurrency).gain

    fun findCapitalSeries(userId: Long, displayCurrency: String): List<CapitalMonth> {
        val timeline = CAPITAL_TIMELINE.`as`("timeline")
        val appliedRate = timeline.RATE.div(displayCurrencyRate(displayCurrency))

        val cumulativeOwnMoney = DSL.sum(DSL.sum(timeline.OWN_MONEY_AMOUNT.mul(appliedRate)))
            .over().orderBy(timeline.MONTH)
        val cumulativeReinvestedProfit = DSL.sum(DSL.sum(timeline.REINVESTED_PROFIT_AMOUNT.mul(appliedRate)))
            .over().orderBy(timeline.MONTH)

        return dsl.select(
            DSL.field("TO_CHAR({0}, 'YYYY-MM')", SQLDataType.VARCHAR, timeline.MONTH).`as`("month"),
            cumulativeOwnMoney.`as`("own_money"),
            cumulativeReinvestedProfit.`as`("reinvested_profit"),
        )
            .from(timeline)
            .where(timeline.USER_ID.eq(userId))
            .groupBy(timeline.MONTH)
            .orderBy(timeline.MONTH)
            .fetch { record ->
                CapitalMonth(
                    month = YearMonth.parse(record.get("month", String::class.java)!!),
                    ownMoney = record.get("own_money", BigDecimal::class.java)!!.withoutZeroScale(),
                    reinvestedProfit = record.get("reinvested_profit", BigDecimal::class.java)!!.withoutZeroScale(),
                )
            }
    }

    fun findIncomeTotal(userId: Long, displayCurrency: String, from: LocalDate, to: LocalDate): BigDecimal {
        val appliedRate = DSL.coalesce(CURRENCY_RATES.RATE, BigDecimal.ONE).div(displayCurrencyRate(displayCurrency))

        return dsl.select(DSL.coalesce(DSL.sum(STOCK_INCOME.NET_AMOUNT.mul(appliedRate)), BigDecimal.ZERO))
            .from(STOCK_INCOME)
            .join(STOCK_HOLDINGS).on(STOCK_HOLDINGS.ID.eq(STOCK_INCOME.STOCK_HOLDING_ID))
            .join(WALLETS).on(WALLETS.ID.eq(STOCK_HOLDINGS.WALLET_ID))
            .leftJoin(CURRENCY_RATES).on(CURRENCY_RATES.CURRENCY_CODE.eq(WALLETS.CURRENCY))
            .where(WALLETS.USER_ID.eq(userId))
            .and(STOCK_INCOME.INCOME_DATE.between(from, to))
            .fetchSingle()
            .value1()!!
            .withoutZeroScale()
    }

    fun findMonthEndSnapshotGains(userId: Long, displayCurrency: String): List<WalletSnapshotGain> {
        val month = DSL.trunc(WALLET_DAILY_SNAPSHOTS.SNAPSHOT_DATE, DatePart.MONTH)

        return findSnapshotGains(
            userId = userId,
            displayCurrency = displayCurrency,
            onePer = listOf(WALLET_DAILY_SNAPSHOTS.WALLET_ID, month),
            preference = listOf(WALLET_DAILY_SNAPSHOTS.SNAPSHOT_DATE.desc()),
        )
    }

    fun findBaselineSnapshotGains(userId: Long, displayCurrency: String, monthStart: LocalDate): List<WalletSnapshotGain> {
        val beforeMonth = WALLET_DAILY_SNAPSHOTS.SNAPSHOT_DATE.lt(monthStart)

        return findSnapshotGains(
            userId = userId,
            displayCurrency = displayCurrency,
            onePer = listOf(WALLET_DAILY_SNAPSHOTS.WALLET_ID),
            preference = listOf(
                DSL.field(beforeMonth).desc(),
                DSL.`when`(beforeMonth, WALLET_DAILY_SNAPSHOTS.SNAPSHOT_DATE).desc().nullsLast(),
                WALLET_DAILY_SNAPSHOTS.SNAPSHOT_DATE.asc(),
            ),
            condition = WALLET_DAILY_SNAPSHOTS.SNAPSHOT_DATE.lt(monthStart.plusMonths(1)),
        )
    }

    private fun findSnapshotGains(
        userId: Long,
        displayCurrency: String,
        onePer: List<Field<*>>,
        preference: List<SortField<*>>,
        condition: Condition = DSL.noCondition(),
    ): List<WalletSnapshotGain> {
        val appliedRate = DSL.coalesce(CURRENCY_RATES.RATE, BigDecimal.ONE).div(displayCurrencyRate(displayCurrency))
        val gain = WALLET_DAILY_SNAPSHOTS.GAIN.mul(appliedRate)

        return dsl.select(WALLET_DAILY_SNAPSHOTS.WALLET_ID, WALLET_DAILY_SNAPSHOTS.SNAPSHOT_DATE, gain)
            .distinctOn(onePer)
            .from(WALLET_DAILY_SNAPSHOTS)
            .join(WALLETS).on(WALLETS.ID.eq(WALLET_DAILY_SNAPSHOTS.WALLET_ID))
            .leftJoin(CURRENCY_RATES).on(CURRENCY_RATES.CURRENCY_CODE.eq(WALLETS.CURRENCY))
            .where(WALLETS.USER_ID.eq(userId))
            .and(condition)
            .orderBy(onePer.map { field -> field.asc() } + preference)
            .fetch { record ->
                WalletSnapshotGain(
                    walletId = record.get(WALLET_DAILY_SNAPSHOTS.WALLET_ID)!!,
                    snapshotDate = record.get(WALLET_DAILY_SNAPSHOTS.SNAPSHOT_DATE)!!,
                    gain = record.get(gain)!!,
                )
            }
    }

    fun findMoverCandidates(userId: Long, monthStart: LocalDate): List<MoverCandidate> {
        val overview = HOLDINGS_VALUED.`as`("overview")
        val baselinePrice = baselinePrice(overview.KIND, overview.HOLDING_ID, monthStart)

        return dsl.select(overview.KIND, overview.TICKER, overview.NAME, overview.CURRENT_PRICE, baselinePrice)
            .from(overview)
            .where(overview.USER_ID.eq(userId))
            .and(overview.STATUS.eq(HoldingStatus.ACTIVE))
            .and(overview.KIND.`in`(WalletKind.STOCKS, WalletKind.CRYPTO))
            .and(overview.CURRENT_PRICE.isNotNull)
            .fetch { record ->
                MoverCandidate(
                    kind = record.get(overview.KIND)!!.literal,
                    ticker = record.get(overview.TICKER),
                    name = record.get(overview.NAME),
                    currentPrice = record.get(overview.CURRENT_PRICE)!!,
                    baselinePrice = record.get(baselinePrice),
                )
            }
    }

    fun findMoverCandidatesOn(userId: Long, monthStart: LocalDate, endDate: LocalDate): List<MoverCandidate> {
        val endSnapshots = HOLDING_DAILY_SNAPSHOTS.`as`("end_snapshots")
        val holdings = HOLDINGS_OVERVIEW.`as`("holdings")
        val baselinePrice = baselinePrice(endSnapshots.KIND, endSnapshots.HOLDING_ID, monthStart)

        return dsl.select(endSnapshots.KIND, holdings.TICKER, holdings.NAME, endSnapshots.CURRENT_PRICE, baselinePrice)
            .from(endSnapshots)
            .join(WALLETS).on(WALLETS.ID.eq(endSnapshots.WALLET_ID))
            .join(holdings).on(holdings.KIND.eq(endSnapshots.KIND)).and(holdings.HOLDING_ID.eq(endSnapshots.HOLDING_ID))
            .where(WALLETS.USER_ID.eq(userId))
            .and(holdings.USER_ID.eq(userId))
            .and(endSnapshots.SNAPSHOT_DATE.eq(endDate))
            .and(endSnapshots.KIND.`in`(WalletKind.STOCKS, WalletKind.CRYPTO))
            .and(endSnapshots.CURRENT_PRICE.isNotNull)
            .fetch { record ->
                MoverCandidate(
                    kind = record.get(endSnapshots.KIND)!!.literal,
                    ticker = record.get(holdings.TICKER),
                    name = record.get(holdings.NAME),
                    currentPrice = record.get(endSnapshots.CURRENT_PRICE)!!,
                    baselinePrice = record.get(baselinePrice),
                )
            }
    }

    private fun baselinePrice(kind: Field<WalletKind?>, holdingId: Field<Long?>, monthStart: LocalDate) = DSL.coalesce(
        snapshotPrice(kind, holdingId, HOLDING_DAILY_SNAPSHOTS.SNAPSHOT_DATE.lt(monthStart), latestFirst = true),
        snapshotPrice(kind, holdingId, HOLDING_DAILY_SNAPSHOTS.SNAPSHOT_DATE.ge(monthStart), latestFirst = false),
    )

    private fun snapshotPrice(
        kind: Field<WalletKind?>,
        holdingId: Field<Long?>,
        dateCondition: Condition,
        latestFirst: Boolean,
    ) = DSL.field(
        DSL.select(HOLDING_DAILY_SNAPSHOTS.CURRENT_PRICE)
            .from(HOLDING_DAILY_SNAPSHOTS)
            .where(HOLDING_DAILY_SNAPSHOTS.KIND.eq(kind))
            .and(HOLDING_DAILY_SNAPSHOTS.HOLDING_ID.eq(holdingId))
            .and(HOLDING_DAILY_SNAPSHOTS.CURRENT_PRICE.isNotNull)
            .and(dateCondition)
            .orderBy(
                if (latestFirst) HOLDING_DAILY_SNAPSHOTS.SNAPSHOT_DATE.desc() else HOLDING_DAILY_SNAPSHOTS.SNAPSHOT_DATE.asc()
            )
            .limit(1)
    )

    private fun findCapitalTotals(userId: Long, displayCurrency: String): CapitalTotals {
        val timeline = CAPITAL_TIMELINE.`as`("timeline")
        val appliedRate = timeline.RATE.div(displayCurrencyRate(displayCurrency))
        val ownMoney = DSL.coalesce(DSL.sum(timeline.OWN_MONEY_AMOUNT.mul(appliedRate)), BigDecimal.ZERO)
        val reinvestedProfit = DSL.coalesce(DSL.sum(timeline.REINVESTED_PROFIT_AMOUNT.mul(appliedRate)), BigDecimal.ZERO)

        return dsl.select(ownMoney, reinvestedProfit)
            .from(timeline)
            .where(timeline.USER_ID.eq(userId))
            .fetchSingle { record ->
                CapitalTotals(
                    ownMoney = record.get(ownMoney)!!.withoutZeroScale(),
                    reinvestedProfit = record.get(reinvestedProfit)!!.withoutZeroScale(),
                )
            }
    }

    private fun findPositions(userId: Long, displayCurrency: String): Positions {
        val overview = HOLDINGS_VALUED.`as`("overview")
        val appliedRate = overview.RATE.div(displayCurrencyRate(displayCurrency))
        val unpricedCount = DSL.count().filterWhere(overview.CURRENT_VALUE.isNull).`as`("unpriced_count")

        val kinds = dsl.select(
            overview.KIND,
            DSL.count().`as`("holding_count"),
            DSL.countDistinct(overview.WALLET_ID).`as`("wallet_count"),
            DSL.coalesce(DSL.sum(overview.COST_BASIS.mul(appliedRate)), BigDecimal.ZERO).`as`("total_cost_basis"),
            DSL.coalesce(DSL.sum(overview.CURRENT_VALUE.mul(appliedRate)), BigDecimal.ZERO).`as`("total_current_value"),
            unpricedCount,
        )
            .from(overview)
            .where(overview.USER_ID.eq(userId))
            .and(overview.STATUS.eq(HoldingStatus.ACTIVE))
            .groupBy(overview.KIND)
            .fetch { record ->
                val totalCostBasis = record.get("total_cost_basis", BigDecimal::class.java) ?: BigDecimal.ZERO
                val totalCurrentValue = record.get("total_current_value", BigDecimal::class.java) ?: BigDecimal.ZERO
                val totalGain = totalCurrentValue - totalCostBasis

                KindSummaryResponse(
                    kind = record.get(overview.KIND)!!.literal,
                    holdingCount = record.get("holding_count", Int::class.java) ?: 0,
                    walletCount = record.get("wallet_count", Int::class.java) ?: 0,
                    totalCostBasis = totalCostBasis,
                    totalCurrentValue = totalCurrentValue,
                    totalGain = totalGain,
                    totalGainPct = gainPct(totalGain, totalCostBasis),
                ) to record.get(unpricedCount)
            }

        return Positions(
            kindSummaries = kinds.map { (summary, _) -> summary },
            unpricedHoldingCount = kinds.sumOf { (_, unpriced) -> unpriced },
        )
    }

    private fun findCashTotals(userId: Long, displayCurrency: String): CashTotals {
        val cash = WALLET_CASH.CASH.`as`("cash")
        val rate = DSL.coalesce(CURRENCY_RATES.RATE, BigDecimal.ONE).`as`("rate")
        val balances = DSL.name("balances").asMaterialized(
            DSL.select(cash, rate)
                .from(WALLET_CASH)
                .join(WALLETS).on(WALLETS.ID.eq(WALLET_CASH.WALLET_ID))
                .leftJoin(CURRENCY_RATES).on(CURRENCY_RATES.CURRENCY_CODE.eq(WALLETS.CURRENCY))
                .where(WALLETS.USER_ID.eq(userId))
        )
        val balance = balances.field(cash)!!
        val appliedRate = balances.field(rate)!!.div(displayCurrencyRate(displayCurrency))
        val total = DSL.coalesce(DSL.sum(balance.mul(appliedRate)), BigDecimal.ZERO)
        val walletCount = DSL.count().filterWhere(balance.gt(BigDecimal.ZERO))

        return dsl.with(balances)
            .select(total, walletCount)
            .from(balances)
            .fetchSingle { record -> CashTotals(record.value1()!!.withoutZeroScale(), record.value2()) }
    }

    private fun BigDecimal.plusCash(cash: BigDecimal): BigDecimal = if (cash.signum() == 0) this else this + cash

    private fun BigDecimal.withoutZeroScale(): BigDecimal = if (signum() == 0) BigDecimal.ZERO else this

    private fun displayCurrencyRate(displayCurrency: String) = DSL.coalesce(
        DSL.field(
            DSL.select(CURRENCY_RATES.RATE)
                .from(CURRENCY_RATES)
                .where(CURRENCY_RATES.CURRENCY_CODE.eq(displayCurrency))
        ),
        BigDecimal.ONE,
    )

    private fun gainPct(gain: BigDecimal, costBasis: BigDecimal): BigDecimal? =
        if (costBasis.signum() != 0) gain.divide(costBasis, 10, RoundingMode.HALF_UP).multiply(BigDecimal("100"))
        else null

    private data class Positions(val kindSummaries: List<KindSummaryResponse>, val unpricedHoldingCount: Int) {
        val costBasis = kindSummaries.fold(BigDecimal.ZERO) { total, summary -> total + summary.totalCostBasis }
        val value = kindSummaries.fold(BigDecimal.ZERO) { total, summary -> total + summary.totalCurrentValue }
        val gain = value - costBasis
    }

    private data class CashTotals(val total: BigDecimal, val walletCount: Int)

    private data class CapitalTotals(val ownMoney: BigDecimal, val reinvestedProfit: BigDecimal)
}
