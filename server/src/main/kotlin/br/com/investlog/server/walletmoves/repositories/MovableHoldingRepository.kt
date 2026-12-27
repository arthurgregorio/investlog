package br.com.investlog.server.walletmoves.repositories

import br.com.investlog.server.jooq.finances.enums.HoldingStatus
import br.com.investlog.server.jooq.finances.enums.LotOrigin
import br.com.investlog.server.jooq.finances.enums.WalletKind
import br.com.investlog.server.jooq.finances.tables.references.CRYPTO_HOLDINGS
import br.com.investlog.server.jooq.finances.tables.references.CRYPTO_LOTS
import br.com.investlog.server.jooq.finances.tables.references.FUND_CONTRIBUTIONS
import br.com.investlog.server.jooq.finances.tables.references.FUND_HOLDINGS
import br.com.investlog.server.jooq.finances.tables.references.HOLDINGS_OVERVIEW
import br.com.investlog.server.jooq.finances.tables.references.REINVESTMENTS
import br.com.investlog.server.jooq.finances.tables.references.RESULTS
import br.com.investlog.server.jooq.finances.tables.references.STOCK_HOLDINGS
import br.com.investlog.server.jooq.finances.tables.references.STOCK_INCOME
import br.com.investlog.server.jooq.finances.tables.references.STOCK_LOTS
import br.com.investlog.server.walletsnapshots.repositories.deleteHoldingSnapshots
import br.com.investlog.server.walletsnapshots.repositories.reassignHoldingSnapshots
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.Table
import org.jooq.impl.DSL
import org.springframework.stereotype.Repository
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

@Repository
class MovableHoldingRepository(private val dsl: DSLContext) {

    private class HoldingColumns(
        val table: Table<*>,
        val id: Field<Long?>,
        val externalId: Field<UUID?>,
        val walletId: Field<Long?>,
        val status: Field<HoldingStatus?>,
        val typeId: Field<Long?>,
        val segmentId: Field<Long?>,
        val updatedAt: Field<OffsetDateTime?>,
    )

    private class LotColumns(
        val table: Table<*>,
        val id: Field<Long?>,
        val holdingId: Field<Long?>,
        val lotDate: Field<LocalDate?>,
        val quantity: Field<BigDecimal?>,
        val price: Field<BigDecimal?>,
        val origin: Field<LotOrigin?>,
    )

    fun findHoldings(walletInternalId: Long, kind: WalletKind, externalIds: Collection<UUID>): Map<UUID, MovableHolding> {
        val overview = HOLDINGS_OVERVIEW.`as`("overview")
        val columns = holdingColumnsOf(kind)
        val hasResults = DSL.field(
            DSL.exists(DSL.selectOne().from(RESULTS).where(resultHoldingColumnOf(kind).eq(overview.HOLDING_ID)))
        ).`as`("has_results")
        val hasIncome = DSL.field(
            if (kind == WalletKind.STOCKS) {
                DSL.exists(DSL.selectOne().from(STOCK_INCOME).where(STOCK_INCOME.STOCK_HOLDING_ID.eq(overview.HOLDING_ID)))
            } else {
                DSL.falseCondition()
            }
        ).`as`("has_income")

        return dsl.select(
            overview.HOLDING_ID,
            overview.EXTERNAL_ID,
            overview.STATUS,
            overview.NAME,
            overview.TICKER,
            overview.CURRENT_PRICE,
            overview.CURRENT_VALUE,
            overview.QUANTITY,
            overview.COST_BASIS,
            overview.MATURITY_DATE,
            overview.ISSUER,
            columns.typeId,
            columns.segmentId,
            hasResults,
            hasIncome,
        )
            .from(overview)
            .join(columns.table).on(columns.id.eq(overview.HOLDING_ID))
            .where(overview.WALLET_ID.eq(walletInternalId))
            .and(overview.KIND.eq(kind))
            .and(overview.EXTERNAL_ID.`in`(externalIds))
            .fetch { record ->
                MovableHolding(
                    id = record.get(overview.HOLDING_ID)!!,
                    externalId = record.get(overview.EXTERNAL_ID)!!,
                    kind = kind,
                    status = record.get(overview.STATUS)!!,
                    name = record.get(overview.NAME)!!,
                    ticker = record.get(overview.TICKER),
                    typeId = record.get(columns.typeId),
                    segmentId = record.get(columns.segmentId),
                    maturityDate = record.get(overview.MATURITY_DATE),
                    issuer = record.get(overview.ISSUER),
                    currentPrice = record.get(overview.CURRENT_PRICE),
                    currentValue = record.get(overview.CURRENT_VALUE),
                    quantity = record.get(overview.QUANTITY),
                    costBasis = record.get(overview.COST_BASIS) ?: BigDecimal.ZERO,
                    hasResults = record.get(hasResults)!!,
                    hasIncome = record.get(hasIncome)!!,
                )
            }
            .associateBy { holding -> holding.externalId }
    }

    fun findActiveHoldingsByAsset(
        walletInternalId: Long,
        kind: WalletKind,
        holdings: Collection<MovableHolding>,
    ): Map<AssetKey, HoldingReference> {
        val columns = holdingColumnsOf(kind)
        val identifiers = holdings.map { holding -> holding.asset.identifier }

        val identifier: Field<String?> = when (kind) {
            WalletKind.STOCKS -> STOCK_HOLDINGS.TICKER
            WalletKind.CRYPTO -> CRYPTO_HOLDINGS.TICKER
            WalletKind.FUNDS -> FUND_HOLDINGS.NAME
        }
        val sameIdentifier = if (kind == WalletKind.FUNDS) {
            identifier.`in`(identifiers)
        } else {
            DSL.upper(identifier).`in`(identifiers)
        }
        val maturityDate: Field<LocalDate?> =
            if (kind == WalletKind.FUNDS) FUND_HOLDINGS.MATURITY_DATE else DSL.inline(null, FUND_HOLDINGS.MATURITY_DATE)
        val issuer: Field<String?> =
            if (kind == WalletKind.FUNDS) FUND_HOLDINGS.ISSUER else DSL.inline(null, FUND_HOLDINGS.ISSUER)

        return dsl.select(columns.id, columns.externalId, identifier, columns.typeId, maturityDate, issuer)
            .from(columns.table)
            .where(columns.walletId.eq(walletInternalId))
            .and(columns.status.eq(HoldingStatus.ACTIVE))
            .and(sameIdentifier)
            .orderBy(columns.id)
            .fetch { record ->
                val asset = AssetKey.of(
                    kind,
                    record.get(identifier)!!,
                    record.get(columns.typeId),
                    record.get(maturityDate),
                    record.get(issuer),
                )
                asset to HoldingReference(record.get(columns.id)!!, record.get(columns.externalId)!!)
            }
            .distinctBy { (asset, _) -> asset }
            .toMap()
    }

    fun reassign(kind: WalletKind, holdingIds: Collection<Long>, walletInternalId: Long) {
        if (holdingIds.isEmpty()) return
        val columns = holdingColumnsOf(kind)

        dsl.update(columns.table)
            .set(columns.walletId, walletInternalId)
            .set(columns.updatedAt, OffsetDateTime.now())
            .where(columns.id.`in`(holdingIds))
            .execute()
        dsl.reassignHoldingSnapshots(kind, holdingIds, walletInternalId)
    }

    fun createCopies(holdings: List<MovableHolding>, walletInternalId: Long): Map<AssetKey, HoldingReference> {
        if (holdings.isEmpty()) return emptyMap()

        return when (val kind = holdings.first().kind) {
            WalletKind.STOCKS -> holdings.fold(
                dsl.insertInto(
                    STOCK_HOLDINGS,
                    STOCK_HOLDINGS.WALLET_ID,
                    STOCK_HOLDINGS.HOLDING_TYPE_ID,
                    STOCK_HOLDINGS.SEGMENT_ID,
                    STOCK_HOLDINGS.TICKER,
                    STOCK_HOLDINGS.NAME,
                    STOCK_HOLDINGS.CURRENT_PRICE,
                )
            ) { insert, holding ->
                insert.values(walletInternalId, holding.typeId, holding.segmentId, holding.ticker, holding.name, holding.currentPrice)
            }
                .returning(STOCK_HOLDINGS.ID, STOCK_HOLDINGS.EXTERNAL_ID, STOCK_HOLDINGS.TICKER)
                .fetch()
                .associate { record -> AssetKey.of(kind, record.ticker!!) to HoldingReference(record.id!!, record.externalId!!) }

            WalletKind.CRYPTO -> holdings.fold(
                dsl.insertInto(
                    CRYPTO_HOLDINGS,
                    CRYPTO_HOLDINGS.WALLET_ID,
                    CRYPTO_HOLDINGS.HOLDING_TYPE_ID,
                    CRYPTO_HOLDINGS.SEGMENT_ID,
                    CRYPTO_HOLDINGS.TICKER,
                    CRYPTO_HOLDINGS.NAME,
                    CRYPTO_HOLDINGS.CURRENT_PRICE,
                )
            ) { insert, holding ->
                insert.values(walletInternalId, holding.typeId, holding.segmentId, holding.ticker, holding.name, holding.currentPrice)
            }
                .returning(CRYPTO_HOLDINGS.ID, CRYPTO_HOLDINGS.EXTERNAL_ID, CRYPTO_HOLDINGS.TICKER)
                .fetch()
                .associate { record -> AssetKey.of(kind, record.ticker!!) to HoldingReference(record.id!!, record.externalId!!) }

            WalletKind.FUNDS -> throw IllegalArgumentException("Fund holdings only move whole")
        }
    }

    fun reattachChildren(kind: WalletKind, targetIdsByOriginId: Map<Long, Long>) {
        if (targetIdsByOriginId.isEmpty()) return

        val childUpdates = targetIdsByOriginId.map { (originId, targetId) ->
            if (kind == WalletKind.FUNDS) {
                dsl.update(FUND_CONTRIBUTIONS)
                    .set(FUND_CONTRIBUTIONS.FUND_HOLDING_ID, targetId)
                    .where(FUND_CONTRIBUTIONS.FUND_HOLDING_ID.eq(originId))
            } else {
                val lots = lotColumnsOf(kind)
                dsl.update(lots.table)
                    .set(lots.holdingId, targetId)
                    .where(lots.holdingId.eq(originId))
            }
        }
        dsl.batch(childUpdates).execute()

        val reinvestmentDestination = reinvestmentDestinationColumnOf(kind)
        val reinvestmentUpdates = targetIdsByOriginId.map { (originId, targetId) ->
            dsl.update(REINVESTMENTS)
                .set(reinvestmentDestination, targetId)
                .where(reinvestmentDestination.eq(originId))
        }
        dsl.batch(reinvestmentUpdates).execute()
    }

    fun delete(kind: WalletKind, holdingIds: Collection<Long>) {
        if (holdingIds.isEmpty()) return
        val columns = holdingColumnsOf(kind)

        dsl.deleteFrom(columns.table)
            .where(columns.id.`in`(holdingIds))
            .execute()
        dsl.deleteHoldingSnapshots(kind, holdingIds)
    }

    fun markCompleted(kind: WalletKind, holdingIds: Collection<Long>) {
        if (holdingIds.isEmpty()) return
        val columns = holdingColumnsOf(kind)

        dsl.update(columns.table)
            .set(columns.status, HoldingStatus.COMPLETED)
            .set(columns.updatedAt, OffsetDateTime.now())
            .where(columns.id.`in`(holdingIds))
            .execute()
    }

    fun findLots(kind: WalletKind, holdingIds: Collection<Long>): Map<Long, List<HoldingLot>> {
        if (holdingIds.isEmpty()) return emptyMap()
        val lots = lotColumnsOf(kind)

        return dsl.select(lots.holdingId, lots.id, lots.quantity, lots.price)
            .from(lots.table)
            .where(lots.holdingId.`in`(holdingIds))
            .orderBy(lots.lotDate, lots.id)
            .fetch { record ->
                record.get(lots.holdingId)!! to HoldingLot(
                    id = record.get(lots.id)!!,
                    quantity = record.get(lots.quantity)!!,
                    price = record.get(lots.price)!!,
                )
            }
            .groupBy({ (holdingId, _) -> holdingId }, { (_, lot) -> lot })
    }

    fun updateLots(kind: WalletKind, changedLots: List<HoldingLot>) {
        if (changedLots.isEmpty()) return
        val lots = lotColumnsOf(kind)

        dsl.batch(
            changedLots.map { lot ->
                dsl.update(lots.table)
                    .set(lots.quantity, lot.quantity)
                    .set(lots.price, lot.price)
                    .where(lots.id.eq(lot.id))
            }
        ).execute()
    }

    fun insertLots(kind: WalletKind, lotDate: LocalDate, newLots: List<NewHoldingLot>) {
        if (newLots.isEmpty()) return
        val lots = lotColumnsOf(kind)

        newLots.fold(
            dsl.insertInto(lots.table, lots.holdingId, lots.lotDate, lots.quantity, lots.price, lots.origin)
        ) { insert, lot -> insert.values(lot.holdingId, lotDate, lot.quantity, lot.price, LotOrigin.MOVE) }
            .execute()
    }

    fun findContributions(holdingIds: Collection<Long>): Map<Long, List<HoldingContribution>> {
        if (holdingIds.isEmpty()) return emptyMap()

        return dsl.select(FUND_CONTRIBUTIONS.FUND_HOLDING_ID, FUND_CONTRIBUTIONS.ID, FUND_CONTRIBUTIONS.AMOUNT)
            .from(FUND_CONTRIBUTIONS)
            .where(FUND_CONTRIBUTIONS.FUND_HOLDING_ID.`in`(holdingIds))
            .orderBy(FUND_CONTRIBUTIONS.CONTRIBUTION_DATE, FUND_CONTRIBUTIONS.ID)
            .fetch { record ->
                record.get(FUND_CONTRIBUTIONS.FUND_HOLDING_ID)!! to HoldingContribution(
                    id = record.get(FUND_CONTRIBUTIONS.ID)!!,
                    amount = record.get(FUND_CONTRIBUTIONS.AMOUNT)!!,
                )
            }
            .groupBy({ (holdingId, _) -> holdingId }, { (_, contribution) -> contribution })
    }

    fun updateContributionAmounts(contributions: List<HoldingContribution>) {
        if (contributions.isEmpty()) return

        dsl.batch(
            contributions.map { contribution ->
                dsl.update(FUND_CONTRIBUTIONS)
                    .set(FUND_CONTRIBUTIONS.AMOUNT, contribution.amount)
                    .where(FUND_CONTRIBUTIONS.ID.eq(contribution.id))
            }
        ).execute()
    }

    fun deleteContributions(holdingIds: Collection<Long>) {
        if (holdingIds.isEmpty()) return

        dsl.deleteFrom(FUND_CONTRIBUTIONS)
            .where(FUND_CONTRIBUTIONS.FUND_HOLDING_ID.`in`(holdingIds))
            .execute()
    }

    fun insertContributions(contributionDate: LocalDate, newContributions: List<NewHoldingContribution>) {
        if (newContributions.isEmpty()) return

        newContributions.fold(
            dsl.insertInto(
                FUND_CONTRIBUTIONS,
                FUND_CONTRIBUTIONS.FUND_HOLDING_ID,
                FUND_CONTRIBUTIONS.CONTRIBUTION_DATE,
                FUND_CONTRIBUTIONS.AMOUNT,
                FUND_CONTRIBUTIONS.ORIGIN,
            )
        ) { insert, contribution -> insert.values(contribution.holdingId, contributionDate, contribution.amount, LotOrigin.MOVE) }
            .execute()
    }

    fun transferFundCurrentValues(originHoldings: List<MovableHolding>, targetIdsByOriginId: Map<Long, Long>) {
        val valued = originHoldings.filter { holding -> holding.currentValue != null }
        if (valued.isEmpty()) return

        val valueByTargetId = valued.groupBy { holding -> targetIdsByOriginId.getValue(holding.id) }
            .mapValues { (_, holdings) -> holdings.sumOf { holding -> holding.currentValue!! } }

        dsl.batch(
            valueByTargetId.map { (targetId, value) ->
                dsl.update(FUND_HOLDINGS)
                    .set(FUND_HOLDINGS.CURRENT_VALUE, DSL.coalesce(FUND_HOLDINGS.CURRENT_VALUE, BigDecimal.ZERO).plus(value))
                    .set(FUND_HOLDINGS.UPDATED_AT, OffsetDateTime.now())
                    .where(FUND_HOLDINGS.ID.eq(targetId))
            }
        ).execute()

        dsl.update(FUND_HOLDINGS)
            .set(FUND_HOLDINGS.CURRENT_VALUE, BigDecimal.ZERO)
            .set(FUND_HOLDINGS.UPDATED_AT, OffsetDateTime.now())
            .where(FUND_HOLDINGS.ID.`in`(valued.map { holding -> holding.id }))
            .execute()
    }

    private fun holdingColumnsOf(kind: WalletKind) = when (kind) {
        WalletKind.STOCKS -> HoldingColumns(
            STOCK_HOLDINGS, STOCK_HOLDINGS.ID, STOCK_HOLDINGS.EXTERNAL_ID, STOCK_HOLDINGS.WALLET_ID,
            STOCK_HOLDINGS.STATUS, STOCK_HOLDINGS.HOLDING_TYPE_ID, STOCK_HOLDINGS.SEGMENT_ID, STOCK_HOLDINGS.UPDATED_AT,
        )

        WalletKind.CRYPTO -> HoldingColumns(
            CRYPTO_HOLDINGS, CRYPTO_HOLDINGS.ID, CRYPTO_HOLDINGS.EXTERNAL_ID, CRYPTO_HOLDINGS.WALLET_ID,
            CRYPTO_HOLDINGS.STATUS, CRYPTO_HOLDINGS.HOLDING_TYPE_ID, CRYPTO_HOLDINGS.SEGMENT_ID, CRYPTO_HOLDINGS.UPDATED_AT,
        )

        WalletKind.FUNDS -> HoldingColumns(
            FUND_HOLDINGS, FUND_HOLDINGS.ID, FUND_HOLDINGS.EXTERNAL_ID, FUND_HOLDINGS.WALLET_ID,
            FUND_HOLDINGS.STATUS, FUND_HOLDINGS.HOLDING_TYPE_ID, FUND_HOLDINGS.SEGMENT_ID, FUND_HOLDINGS.UPDATED_AT,
        )
    }

    private fun lotColumnsOf(kind: WalletKind) = when (kind) {
        WalletKind.STOCKS -> LotColumns(
            STOCK_LOTS, STOCK_LOTS.ID, STOCK_LOTS.STOCK_HOLDING_ID, STOCK_LOTS.LOT_DATE,
            STOCK_LOTS.QUANTITY, STOCK_LOTS.PRICE, STOCK_LOTS.ORIGIN,
        )

        WalletKind.CRYPTO -> LotColumns(
            CRYPTO_LOTS, CRYPTO_LOTS.ID, CRYPTO_LOTS.CRYPTO_HOLDING_ID, CRYPTO_LOTS.LOT_DATE,
            CRYPTO_LOTS.QUANTITY, CRYPTO_LOTS.PRICE, CRYPTO_LOTS.ORIGIN,
        )

        WalletKind.FUNDS -> throw IllegalArgumentException("Fund holdings have contributions, not lots")
    }

    private fun reinvestmentDestinationColumnOf(kind: WalletKind) = when (kind) {
        WalletKind.STOCKS -> REINVESTMENTS.DESTINATION_STOCK_HOLDING_ID
        WalletKind.CRYPTO -> REINVESTMENTS.DESTINATION_CRYPTO_HOLDING_ID
        WalletKind.FUNDS -> REINVESTMENTS.DESTINATION_FUND_HOLDING_ID
    }

    private fun resultHoldingColumnOf(kind: WalletKind) = when (kind) {
        WalletKind.STOCKS -> RESULTS.STOCK_HOLDING_ID
        WalletKind.CRYPTO -> RESULTS.CRYPTO_HOLDING_ID
        WalletKind.FUNDS -> RESULTS.FUND_HOLDING_ID
    }
}
