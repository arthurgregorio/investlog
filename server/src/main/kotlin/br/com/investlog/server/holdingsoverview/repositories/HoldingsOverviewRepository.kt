package br.com.investlog.server.holdingsoverview.repositories

import br.com.investlog.server.fundholdings.rest.payloads.FgcCoverage
import br.com.investlog.server.fundholdings.rest.payloads.FundLiquidity
import org.jooq.Table
import org.jooq.Record
import org.jooq.Condition
import br.com.investlog.server.fundholdings.services.MaturityCalendar
import br.com.investlog.server.holdingsoverview.rest.payloads.HoldingRowResponse
import br.com.investlog.server.jooq.finances.enums.HoldingStatus
import br.com.investlog.server.jooq.finances.tables.references.FUND_HOLDINGS
import br.com.investlog.server.jooq.finances.tables.references.HOLDINGS_OVERVIEW
import br.com.investlog.server.jooq.finances.tables.references.HOLDINGS_REPORT_ROWS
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
        val strategyClasses = STRATEGY_CLASSES.`as`("strategy_classes")
        val strategies = STRATEGIES.`as`("strategies")

        val rows = HoldingRows(overview)
        val condition = rows.matching(userId, kind, typeLabels, walletIds, search, hideFrozen)
            .and(overview.STATUS.eq(HoldingStatus.ACTIVE))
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
        }.ifEmpty { listOf(overview.COST_BASIS.desc().nullsLast()) } + overview.EXTERNAL_ID.asc()

        val content = dsl.select(
            rows.fields + listOf(strategies.EXTERNAL_ID, strategies.NAME, strategyClasses.EXTERNAL_ID, strategyClasses.NAME)
        )
            .from(overview)
            .join(strategyClasses).on(strategyClasses.ID.eq(overview.STRATEGY_CLASS_ID))
            .join(strategies).on(strategies.ID.eq(strategyClasses.STRATEGY_ID))
            .where(condition)
            .orderBy(sortFields + overview.EXTERNAL_ID.asc())
            .limit(pageable.pageSize)
            .offset(pageable.offset.toInt())
            .fetch { record ->
                rows.toResponse(record).copy(
                    strategyId = record.get(strategies.EXTERNAL_ID),
                    strategyName = record.get(strategies.NAME),
                    strategyClassId = record.get(strategyClasses.EXTERNAL_ID),
                    strategyClassName = record.get(strategyClasses.NAME),
                )
            }

        val total = dsl.fetchCount(
            dsl.select(DSL.one())
                .from(overview)
                .where(condition)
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
        val rows = HoldingRows(reportRows)

        return dsl.select(rows.fields)
            .from(reportRows)
            .where(rows.matching(userId, kind, typeLabels, walletIds, search, hideFrozen))
            .orderBy(reportRows.WALLET_NAME, reportRows.COST_BASIS.desc().nullsLast())
            .fetch { record -> rows.toResponse(record) }
    }

    private inner class HoldingRows(private val source: Table<*>) {

        private val externalId = column(HOLDINGS_OVERVIEW.EXTERNAL_ID)
        private val userId = column(HOLDINGS_OVERVIEW.USER_ID)
        private val kind = column(HOLDINGS_OVERVIEW.KIND)
        private val name = column(HOLDINGS_OVERVIEW.NAME)
        private val ticker = column(HOLDINGS_OVERVIEW.TICKER)
        private val typeLabel = column(HOLDINGS_OVERVIEW.TYPE_LABEL)
        private val walletExternalId = column(HOLDINGS_OVERVIEW.WALLET_EXTERNAL_ID)
        private val walletName = column(HOLDINGS_OVERVIEW.WALLET_NAME)
        private val walletCurrency = column(HOLDINGS_OVERVIEW.WALLET_CURRENCY)
        private val quantity = column(HOLDINGS_OVERVIEW.QUANTITY)
        private val costBasis = column(HOLDINGS_OVERVIEW.COST_BASIS)
        private val currentPrice = column(HOLDINGS_OVERVIEW.CURRENT_PRICE)
        private val currentValue = column(HOLDINGS_OVERVIEW.CURRENT_VALUE)
        private val frozen = column(HOLDINGS_OVERVIEW.FROZEN)
        private val gain = column(HOLDINGS_OVERVIEW.GAIN)
        private val gainPct = column(HOLDINGS_OVERVIEW.GAIN_PCT)
        private val segmentLabel = column(HOLDINGS_OVERVIEW.SEGMENT_LABEL)
        private val maturityDate = column(HOLDINGS_OVERVIEW.MATURITY_DATE)
        private val issuer = column(HOLDINGS_OVERVIEW.ISSUER)
        private val liquidity = source.field(HOLDINGS_OVERVIEW.LIQUIDITY)
        private val fgcCoverage = source.field(HOLDINGS_OVERVIEW.FGC_COVERAGE)
        private val valueUpdatedOn = source.field(HOLDINGS_OVERVIEW.CURRENT_VALUE_UPDATED_ON)

        val fields: List<Field<*>> = listOf(
            externalId, kind, name, ticker, typeLabel, walletExternalId, walletName, walletCurrency, quantity,
            costBasis, currentPrice, currentValue, frozen, gain, gainPct, segmentLabel, maturityDate, issuer,
        ) + listOfNotNull(liquidity, fgcCoverage, valueUpdatedOn)

        fun matching(
            ownerId: Long,
            kindFilter: JooqWalletKind?,
            typeLabels: List<String>?,
            walletIds: List<UUID>?,
            search: String?,
            hideFrozen: Boolean,
        ): Condition = DSL.and(
            listOfNotNull(
                userId.eq(ownerId),
                kindFilter?.let { kind.eq(it) },
                typeLabels?.takeIf { it.isNotEmpty() }?.let { typeLabel.`in`(it) },
                walletIds?.takeIf { it.isNotEmpty() }?.let { walletExternalId.`in`(it) },
                frozen.isFalse().takeIf { hideFrozen },
                search?.takeIf { it.isNotBlank() }?.let { name.likeIgnoreCase("%$it%").or(ticker.likeIgnoreCase("%$it%")) },
            )
        )

        fun toResponse(record: Record) = HoldingRowResponse(
            id = record.get(externalId)!!,
            kind = record.get(kind)!!.literal,
            name = record.get(name)!!,
            ticker = record.get(ticker),
            typeLabel = record.get(typeLabel),
            segmentLabel = record.get(segmentLabel),
            walletId = record.get(walletExternalId)!!,
            walletName = record.get(walletName)!!,
            walletCurrency = record.get(walletCurrency)!!,
            quantity = record.get(quantity),
            costBasis = record.get(costBasis) ?: BigDecimal.ZERO,
            currentPrice = record.get(currentPrice),
            frozen = record.get(frozen)!!,
            currentValue = record.get(currentValue),
            gain = record.get(gain),
            gainPct = record.get(gainPct),
            maturityDate = record.get(maturityDate),
            daysToMaturity = maturityCalendar.daysTo(record.get(maturityDate)),
            issuer = record.get(issuer),
            liquidity = FundLiquidity.of(liquidity?.let { record.get(it) }),
            fgcCoverage = FgcCoverage.of(fgcCoverage?.let { record.get(it) }),
            valueUpdatedOn = valueUpdatedOn?.let { record.get(it) },
            daysSinceValueUpdate = valueUpdatedOn?.let { record.get(it) }?.let(maturityCalendar::daysSince),
        )

        private fun <T> column(field: Field<T>): Field<T> = source.field(field)!!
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
