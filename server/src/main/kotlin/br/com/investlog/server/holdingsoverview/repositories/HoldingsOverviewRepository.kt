package br.com.investlog.server.holdingsoverview.repositories

import br.com.investlog.server.fundholdings.rest.payloads.FgcCoverage
import br.com.investlog.server.fundholdings.rest.payloads.FundLiquidity
import br.com.investlog.server.fundholdings.services.MaturityCalendar
import br.com.investlog.server.holdingsoverview.rest.payloads.HoldingRowResponse
import br.com.investlog.server.jooq.finances.enums.HoldingStatus
import br.com.investlog.server.jooq.finances.tables.references.FUND_HOLDINGS
import br.com.investlog.server.jooq.finances.tables.references.HOLDINGS_OVERVIEW
import br.com.investlog.server.jooq.finances.tables.references.HOLDINGS_REPORT_ROWS
import br.com.investlog.server.jooq.finances.tables.references.HOLDING_STRATEGY_CLASSES
import br.com.investlog.server.jooq.finances.tables.references.STRATEGIES
import br.com.investlog.server.jooq.finances.tables.references.STRATEGY_CLASSES
import br.com.investlog.server.jooq.finances.tables.references.WALLETS
import br.com.investlog.server.shared.utils.pagedModelOf
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.SortField
import org.jooq.impl.DSL
import org.springframework.data.domain.Pageable
import org.springframework.data.web.PagedModel
import org.springframework.stereotype.Repository
import java.math.BigDecimal
import java.util.UUID
import br.com.investlog.server.jooq.finances.enums.WalletKind as JooqWalletKind

@Repository
class HoldingsOverviewRepository(
    private val dsl: DSLContext,
    private val maturityCalendar: MaturityCalendar,
) {

    fun findAll(
        userId: Long,
        kind: JooqWalletKind?,
        typeLabels: List<String>?,
        walletIds: List<UUID>?,
        search: String?,
        hideFrozen: Boolean,
        pageable: Pageable,
    ): PagedModel<HoldingRowResponse> {
        val overview = HOLDINGS_OVERVIEW.`as`("overview")
        val holdingClasses = HOLDING_STRATEGY_CLASSES.`as`("holding_classes")
        val strategyClasses = STRATEGY_CLASSES.`as`("strategy_classes")
        val strategies = STRATEGIES.`as`("strategies")

        val baseCondition = overview.USER_ID.eq(userId).and(overview.STATUS.eq(HoldingStatus.ACTIVE))
        val kindCondition = if (kind != null) overview.KIND.eq(kind) else DSL.noCondition()
        val typeLabelCondition = if (!typeLabels.isNullOrEmpty()) overview.TYPE_LABEL.`in`(typeLabels) else DSL.noCondition()
        val walletIdCondition = if (!walletIds.isNullOrEmpty()) overview.WALLET_EXTERNAL_ID.`in`(walletIds) else DSL.noCondition()
        val frozenCondition = if (hideFrozen) overview.FROZEN.isFalse() else DSL.noCondition()
        val searchCondition = if (!search.isNullOrBlank()) {
            overview.NAME.likeIgnoreCase("%$search%").or(overview.TICKER.likeIgnoreCase("%$search%"))
        } else {
            DSL.noCondition()
        }

        val sortFields: List<SortField<*>> = pageable.sort.toList().flatMap { order ->
            val field: Field<*>? = when (order.property) {
                "wallet" -> overview.WALLET_NAME
                "price" -> overview.CURRENT_PRICE
                "invested" -> overview.COST_BASIS
                "current" -> overview.CURRENT_VALUE
                "gain" -> overview.GAIN
                "gainPct" -> overview.GAIN_PCT
                "asset" -> DSL.lower(DSL.coalesce(overview.TICKER, overview.NAME))
                else -> null
            }
            val sortField = field?.let { if (order.isAscending) it.asc().nullsLast() else it.desc().nullsLast() }
            val tieBreaker = if (order.property == "asset") overview.MATURITY_DATE.asc().nullsLast() else null
            listOfNotNull(sortField, tieBreaker)
        }.ifEmpty { listOf(overview.COST_BASIS.desc().nullsLast()) }

        val content = dsl.select(
            overview.EXTERNAL_ID,
            overview.KIND,
            overview.NAME,
            overview.TICKER,
            overview.TYPE_LABEL,
            overview.WALLET_EXTERNAL_ID,
            overview.WALLET_NAME,
            overview.WALLET_CURRENCY,
            overview.QUANTITY,
            overview.COST_BASIS,
            overview.CURRENT_PRICE,
            overview.CURRENT_VALUE,
            overview.FROZEN,
            overview.GAIN,
            overview.GAIN_PCT,
            overview.SEGMENT_LABEL,
            overview.MATURITY_DATE,
            overview.ISSUER,
            overview.LIQUIDITY,
            overview.FGC_COVERAGE,
            overview.CURRENT_VALUE_UPDATED_ON,
            strategies.EXTERNAL_ID,
            strategies.NAME,
            strategyClasses.EXTERNAL_ID,
            strategyClasses.NAME,
        )
            .from(overview)
            .join(holdingClasses).on(holdingClasses.KIND.eq(overview.KIND)).and(holdingClasses.HOLDING_ID.eq(overview.HOLDING_ID))
            .join(strategyClasses).on(strategyClasses.ID.eq(holdingClasses.STRATEGY_CLASS_ID))
            .join(strategies).on(strategies.ID.eq(strategyClasses.STRATEGY_ID))
            .where(baseCondition).and(kindCondition).and(typeLabelCondition).and(walletIdCondition).and(frozenCondition).and(searchCondition)
            .orderBy(sortFields + overview.EXTERNAL_ID.asc())
            .limit(pageable.pageSize)
            .offset(pageable.offset.toInt())
            .fetch { record ->
                HoldingRowResponse(
                    id = record.get(overview.EXTERNAL_ID)!!,
                    kind = record.get(overview.KIND)!!.literal,
                    name = record.get(overview.NAME)!!,
                    ticker = record.get(overview.TICKER),
                    typeLabel = record.get(overview.TYPE_LABEL),
                    segmentLabel = record.get(overview.SEGMENT_LABEL),
                    walletId = record.get(overview.WALLET_EXTERNAL_ID)!!,
                    walletName = record.get(overview.WALLET_NAME)!!,
                    walletCurrency = record.get(overview.WALLET_CURRENCY)!!,
                    quantity = record.get(overview.QUANTITY),
                    costBasis = record.get(overview.COST_BASIS) ?: BigDecimal.ZERO,
                    currentPrice = record.get(overview.CURRENT_PRICE),
                    frozen = record.get(overview.FROZEN)!!,
                    currentValue = record.get(overview.CURRENT_VALUE),
                    gain = record.get(overview.GAIN),
                    gainPct = record.get(overview.GAIN_PCT),
                    maturityDate = record.get(overview.MATURITY_DATE),
                    daysToMaturity = maturityCalendar.daysTo(record.get(overview.MATURITY_DATE)),
                    issuer = record.get(overview.ISSUER),
                    liquidity = FundLiquidity.of(record.get(overview.LIQUIDITY)),
                    fgcCoverage = FgcCoverage.of(record.get(overview.FGC_COVERAGE)),
                    valueUpdatedOn = record.get(overview.CURRENT_VALUE_UPDATED_ON),
                    daysSinceValueUpdate = record.get(overview.CURRENT_VALUE_UPDATED_ON)?.let(maturityCalendar::daysSince),
                    strategyId = record.get(strategies.EXTERNAL_ID),
                    strategyName = record.get(strategies.NAME),
                    strategyClassId = record.get(strategyClasses.EXTERNAL_ID),
                    strategyClassName = record.get(strategyClasses.NAME),
                )
            }

        val total = dsl.fetchCount(
            dsl.select(DSL.one())
                .from(overview)
                .where(baseCondition).and(kindCondition).and(typeLabelCondition).and(walletIdCondition).and(frozenCondition).and(searchCondition)
        )

        return pagedModelOf(content, pageable, total.toLong())
    }

    fun findAllForReport(
        userId: Long,
        kind: JooqWalletKind?,
        typeLabels: List<String>?,
        walletIds: List<UUID>?,
        search: String?,
        hideFrozen: Boolean,
    ): List<HoldingRowResponse> {
        val reportRows = HOLDINGS_REPORT_ROWS.`as`("report_rows")

        val baseCondition = reportRows.USER_ID.eq(userId)
        val kindCondition = if (kind != null) reportRows.KIND.eq(kind) else DSL.noCondition()
        val typeLabelCondition = if (!typeLabels.isNullOrEmpty()) reportRows.TYPE_LABEL.`in`(typeLabels) else DSL.noCondition()
        val walletIdCondition = if (!walletIds.isNullOrEmpty()) reportRows.WALLET_EXTERNAL_ID.`in`(walletIds) else DSL.noCondition()
        val frozenCondition = if (hideFrozen) reportRows.FROZEN.isFalse() else DSL.noCondition()
        val searchCondition = if (!search.isNullOrBlank()) {
            reportRows.NAME.likeIgnoreCase("%$search%").or(reportRows.TICKER.likeIgnoreCase("%$search%"))
        } else {
            DSL.noCondition()
        }

        return dsl.select(
            reportRows.EXTERNAL_ID,
            reportRows.KIND,
            reportRows.NAME,
            reportRows.TICKER,
            reportRows.TYPE_LABEL,
            reportRows.WALLET_EXTERNAL_ID,
            reportRows.WALLET_NAME,
            reportRows.WALLET_CURRENCY,
            reportRows.QUANTITY,
            reportRows.COST_BASIS,
            reportRows.CURRENT_PRICE,
            reportRows.CURRENT_VALUE,
            reportRows.FROZEN,
            reportRows.GAIN,
            reportRows.GAIN_PCT,
            reportRows.SEGMENT_LABEL,
            reportRows.MATURITY_DATE,
            reportRows.ISSUER,
        )
            .from(reportRows)
            .where(baseCondition).and(kindCondition).and(typeLabelCondition).and(walletIdCondition).and(frozenCondition).and(searchCondition)
            .orderBy(reportRows.WALLET_NAME, reportRows.COST_BASIS.desc().nullsLast())
            .fetch { record ->
                HoldingRowResponse(
                    id = record.get(reportRows.EXTERNAL_ID)!!,
                    kind = record.get(reportRows.KIND)!!.literal,
                    name = record.get(reportRows.NAME)!!,
                    ticker = record.get(reportRows.TICKER),
                    typeLabel = record.get(reportRows.TYPE_LABEL),
                    segmentLabel = record.get(reportRows.SEGMENT_LABEL),
                    walletId = record.get(reportRows.WALLET_EXTERNAL_ID)!!,
                    walletName = record.get(reportRows.WALLET_NAME)!!,
                    walletCurrency = record.get(reportRows.WALLET_CURRENCY)!!,
                    quantity = record.get(reportRows.QUANTITY),
                    costBasis = record.get(reportRows.COST_BASIS) ?: BigDecimal.ZERO,
                    currentPrice = record.get(reportRows.CURRENT_PRICE),
                    frozen = record.get(reportRows.FROZEN)!!,
                    currentValue = record.get(reportRows.CURRENT_VALUE),
                    gain = record.get(reportRows.GAIN),
                    gainPct = record.get(reportRows.GAIN_PCT),
                    maturityDate = record.get(reportRows.MATURITY_DATE),
                    daysToMaturity = maturityCalendar.daysTo(record.get(reportRows.MATURITY_DATE)),
                    issuer = record.get(reportRows.ISSUER),
                )
            }
    }

    fun findIssuers(userId: Long): List<String> {
        val fundHoldings = FUND_HOLDINGS.`as`("fund_holdings")
        val wallets = WALLETS.`as`("wallets")

        return dsl.selectDistinct(fundHoldings.ISSUER)
            .from(fundHoldings)
            .join(wallets).on(wallets.ID.eq(fundHoldings.WALLET_ID))
            .where(wallets.USER_ID.eq(userId))
            .and(fundHoldings.ISSUER.isNotNull)
            .orderBy(fundHoldings.ISSUER)
            .fetch { record -> record.get(fundHoldings.ISSUER)!! }
    }
}
