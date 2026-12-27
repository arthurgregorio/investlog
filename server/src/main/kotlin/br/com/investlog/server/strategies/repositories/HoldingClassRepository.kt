package br.com.investlog.server.strategies.repositories

import br.com.investlog.server.fundholdings.services.MaturityCalendar
import br.com.investlog.server.jooq.finances.enums.HoldingStatus
import br.com.investlog.server.jooq.finances.enums.WalletKind
import br.com.investlog.server.jooq.finances.tables.references.CRYPTO_HOLDINGS
import br.com.investlog.server.jooq.finances.tables.references.FUND_HOLDINGS
import br.com.investlog.server.jooq.finances.tables.references.HOLDINGS_OVERVIEW
import br.com.investlog.server.jooq.finances.tables.references.HOLDING_STRATEGY_CLASSES
import br.com.investlog.server.jooq.finances.tables.references.STOCK_HOLDINGS
import br.com.investlog.server.strategies.rest.payloads.ClassHoldingResponse
import org.jooq.DSLContext
import org.jooq.Table
import org.jooq.TableField
import org.jooq.impl.DSL
import org.springframework.stereotype.Repository
import java.math.BigDecimal
import java.util.UUID

@Repository
class HoldingClassRepository(
    private val dsl: DSLContext,
    private val maturityCalendar: MaturityCalendar,
) {

    private data class HoldingTable(
        val table: Table<*>,
        val id: TableField<*, Long?>,
        val strategyClassId: TableField<*, Long?>,
        val classTargetPercentage: TableField<*, BigDecimal?>,
    )

    private val tables = mapOf(
        WalletKind.STOCKS to HoldingTable(STOCK_HOLDINGS, STOCK_HOLDINGS.ID, STOCK_HOLDINGS.STRATEGY_CLASS_ID, STOCK_HOLDINGS.CLASS_TARGET_PERCENTAGE),
        WalletKind.CRYPTO to HoldingTable(CRYPTO_HOLDINGS, CRYPTO_HOLDINGS.ID, CRYPTO_HOLDINGS.STRATEGY_CLASS_ID, CRYPTO_HOLDINGS.CLASS_TARGET_PERCENTAGE),
        WalletKind.FUNDS to HoldingTable(FUND_HOLDINGS, FUND_HOLDINGS.ID, FUND_HOLDINGS.STRATEGY_CLASS_ID, FUND_HOLDINGS.CLASS_TARGET_PERCENTAGE),
    )

    fun findActiveTargets(userId: Long, strategyClassIds: Collection<Long>): List<HoldingTargetRow> {
        val overview = HOLDINGS_OVERVIEW.`as`("overview")
        return dsl.select(
            overview.KIND,
            overview.HOLDING_ID,
            overview.EXTERNAL_ID,
            overview.STRATEGY_CLASS_ID,
            overview.CLASS_TARGET_PERCENTAGE,
        )
            .from(overview)
            .where(overview.USER_ID.eq(userId))
            .and(overview.STRATEGY_CLASS_ID.`in`(strategyClassIds))
            .and(overview.STATUS.eq(HoldingStatus.ACTIVE))
            .orderBy(overview.HOLDING_ID.asc())
            .fetch { record ->
                HoldingTargetRow(
                    kind = record.get(overview.KIND)!!,
                    holdingId = record.get(overview.HOLDING_ID)!!,
                    holdingExternalId = record.get(overview.EXTERNAL_ID)!!,
                    strategyClassId = record.get(overview.STRATEGY_CLASS_ID)!!,
                    targetPercentage = record.get(overview.CLASS_TARGET_PERCENTAGE),
                )
            }
    }

    fun findClassHoldings(
        userId: Long,
        strategyClassId: Long,
        effectiveTargets: (List<BigDecimal?>) -> List<BigDecimal>,
    ): List<ClassHoldingResponse> {
        val overview = HOLDINGS_OVERVIEW.`as`("overview")
        val rows = dsl.select(
            overview.KIND,
            overview.EXTERNAL_ID,
            overview.WALLET_EXTERNAL_ID,
            overview.WALLET_NAME,
            overview.TICKER,
            overview.NAME,
            overview.TYPE_LABEL,
            overview.SEGMENT_LABEL,
            overview.MATURITY_DATE,
            overview.FROZEN,
            overview.CLASS_TARGET_PERCENTAGE,
        )
            .from(overview)
            .where(overview.USER_ID.eq(userId))
            .and(overview.STRATEGY_CLASS_ID.eq(strategyClassId))
            .and(overview.STATUS.eq(HoldingStatus.ACTIVE))
            .orderBy(DSL.lower(DSL.coalesce(overview.TICKER, overview.NAME)).asc(), overview.EXTERNAL_ID.asc())
            .fetch()

        val effective = effectiveTargets(rows.map { record -> record.get(overview.CLASS_TARGET_PERCENTAGE) })
        return rows.mapIndexed { index, record ->
            ClassHoldingResponse(
                kind = record.get(overview.KIND)!!.literal,
                id = record.get(overview.EXTERNAL_ID)!!,
                walletId = record.get(overview.WALLET_EXTERNAL_ID)!!,
                walletName = record.get(overview.WALLET_NAME)!!,
                ticker = record.get(overview.TICKER),
                name = record.get(overview.NAME)!!,
                typeLabel = record.get(overview.TYPE_LABEL),
                segmentLabel = record.get(overview.SEGMENT_LABEL),
                maturityDate = record.get(overview.MATURITY_DATE),
                daysToMaturity = maturityCalendar.daysTo(record.get(overview.MATURITY_DATE)),
                frozen = record.get(overview.FROZEN)!!,
                targetPercentage = record.get(overview.CLASS_TARGET_PERCENTAGE),
                effectiveTargetPercentage = effective[index],
            )
        }
    }

    fun findInternalIds(userId: Long, references: List<Pair<WalletKind, UUID>>): Map<Pair<WalletKind, UUID>, Long> =
        dsl.select(
            HOLDING_STRATEGY_CLASSES.KIND,
            HOLDING_STRATEGY_CLASSES.HOLDING_EXTERNAL_ID,
            HOLDING_STRATEGY_CLASSES.HOLDING_ID,
        )
            .from(HOLDING_STRATEGY_CLASSES)
            .where(HOLDING_STRATEGY_CLASSES.USER_ID.eq(userId))
            .and(
                DSL.row(HOLDING_STRATEGY_CLASSES.KIND, HOLDING_STRATEGY_CLASSES.HOLDING_EXTERNAL_ID)
                    .`in`(references.map { (kind, externalId) -> DSL.row(kind, externalId) })
            )
            .fetch()
            .associate { record ->
                (record.get(HOLDING_STRATEGY_CLASSES.KIND)!! to record.get(HOLDING_STRATEGY_CLASSES.HOLDING_EXTERNAL_ID)!!) to
                    record.get(HOLDING_STRATEGY_CLASSES.HOLDING_ID)!!
            }

    fun assign(kind: WalletKind, holdingIds: Collection<Long>, strategyClassId: Long) {
        val holdingTable = tables.getValue(kind)
        dsl.update(holdingTable.table)
            .set(holdingTable.strategyClassId, strategyClassId)
            .set(holdingTable.classTargetPercentage, null as BigDecimal?)
            .where(holdingTable.id.`in`(holdingIds))
            .execute()
    }

    fun setTargets(targets: List<Pair<HoldingTargetRow, BigDecimal?>>) {
        if (targets.isEmpty()) return
        dsl.batch(
            targets.map { (holding, targetPercentage) ->
                val holdingTable = tables.getValue(holding.kind)
                dsl.update(holdingTable.table)
                    .set(holdingTable.classTargetPercentage, targetPercentage)
                    .where(holdingTable.id.eq(holding.holdingId))
            }
        ).execute()
    }

    fun moveAll(fromStrategyClassIds: Collection<Long>, toStrategyClassId: Long) {
        if (fromStrategyClassIds.isEmpty()) return
        tables.values.forEach { holdingTable ->
            dsl.update(holdingTable.table)
                .set(holdingTable.strategyClassId, toStrategyClassId)
                .set(holdingTable.classTargetPercentage, null as BigDecimal?)
                .where(holdingTable.strategyClassId.`in`(fromStrategyClassIds))
                .execute()
        }
    }

}
