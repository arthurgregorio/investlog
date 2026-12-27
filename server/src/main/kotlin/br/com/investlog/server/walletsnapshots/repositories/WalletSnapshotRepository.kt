package br.com.investlog.server.walletsnapshots.repositories

import br.com.investlog.server.jooq.finances.enums.HoldingStatus
import br.com.investlog.server.jooq.finances.tables.references.HOLDINGS_OVERVIEW
import br.com.investlog.server.jooq.finances.tables.references.HOLDING_DAILY_SNAPSHOTS
import br.com.investlog.server.jooq.finances.tables.references.WALLETS
import br.com.investlog.server.jooq.finances.tables.references.WALLET_DAILY_SNAPSHOTS
import org.jooq.DSLContext
import org.jooq.DatePart
import org.jooq.impl.DSL
import org.springframework.stereotype.Repository
import java.math.BigDecimal
import java.time.LocalDate

@Repository
class WalletSnapshotRepository(private val dsl: DSLContext) {

    fun upsertWalletSnapshots(snapshotDate: LocalDate): Int {
        val currentValue = DSL.coalesce(DSL.sum(HOLDINGS_OVERVIEW.CURRENT_VALUE), BigDecimal.ZERO)
        val totalInvested = DSL.coalesce(DSL.sum(HOLDINGS_OVERVIEW.COST_BASIS), BigDecimal.ZERO)
        val gain = currentValue.minus(totalInvested)
        val gainPercentage = DSL.`when`(totalInvested.eq(BigDecimal.ZERO), BigDecimal.ZERO)
            .otherwise(DSL.round(gain.div(totalInvested), GAIN_RATIO_SCALE).mul(BigDecimal("100")))

        return dsl.insertInto(
            WALLET_DAILY_SNAPSHOTS,
            WALLET_DAILY_SNAPSHOTS.WALLET_ID,
            WALLET_DAILY_SNAPSHOTS.SNAPSHOT_DATE,
            WALLET_DAILY_SNAPSHOTS.CURRENT_VALUE,
            WALLET_DAILY_SNAPSHOTS.TOTAL_INVESTED,
            WALLET_DAILY_SNAPSHOTS.GAIN,
            WALLET_DAILY_SNAPSHOTS.GAIN_PCT,
        )
            .select(
                DSL.select(WALLETS.ID, DSL.value(snapshotDate), currentValue, totalInvested, gain, gainPercentage)
                    .from(WALLETS)
                    .leftJoin(HOLDINGS_OVERVIEW).on(HOLDINGS_OVERVIEW.WALLET_ID.eq(WALLETS.ID))
                    .groupBy(WALLETS.ID)
            )
            .onConflict(WALLET_DAILY_SNAPSHOTS.WALLET_ID, WALLET_DAILY_SNAPSHOTS.SNAPSHOT_DATE)
            .doUpdate()
            .set(WALLET_DAILY_SNAPSHOTS.CURRENT_VALUE, DSL.excluded(WALLET_DAILY_SNAPSHOTS.CURRENT_VALUE))
            .set(WALLET_DAILY_SNAPSHOTS.TOTAL_INVESTED, DSL.excluded(WALLET_DAILY_SNAPSHOTS.TOTAL_INVESTED))
            .set(WALLET_DAILY_SNAPSHOTS.GAIN, DSL.excluded(WALLET_DAILY_SNAPSHOTS.GAIN))
            .set(WALLET_DAILY_SNAPSHOTS.GAIN_PCT, DSL.excluded(WALLET_DAILY_SNAPSHOTS.GAIN_PCT))
            .execute()
    }

    fun upsertHoldingSnapshots(snapshotDate: LocalDate): Int =
        dsl.insertInto(
            HOLDING_DAILY_SNAPSHOTS,
            HOLDING_DAILY_SNAPSHOTS.KIND,
            HOLDING_DAILY_SNAPSHOTS.HOLDING_ID,
            HOLDING_DAILY_SNAPSHOTS.WALLET_ID,
            HOLDING_DAILY_SNAPSHOTS.SNAPSHOT_DATE,
            HOLDING_DAILY_SNAPSHOTS.CURRENT_PRICE,
            HOLDING_DAILY_SNAPSHOTS.CURRENT_VALUE,
            HOLDING_DAILY_SNAPSHOTS.COST_BASIS,
        )
            .select(
                DSL.select(
                    HOLDINGS_OVERVIEW.KIND,
                    HOLDINGS_OVERVIEW.HOLDING_ID,
                    HOLDINGS_OVERVIEW.WALLET_ID,
                    DSL.value(snapshotDate),
                    HOLDINGS_OVERVIEW.CURRENT_PRICE,
                    HOLDINGS_OVERVIEW.CURRENT_VALUE,
                    HOLDINGS_OVERVIEW.COST_BASIS,
                )
                    .from(HOLDINGS_OVERVIEW)
                    .where(HOLDINGS_OVERVIEW.STATUS.eq(HoldingStatus.ACTIVE))
            )
            .onConflict(HOLDING_DAILY_SNAPSHOTS.KIND, HOLDING_DAILY_SNAPSHOTS.HOLDING_ID, HOLDING_DAILY_SNAPSHOTS.SNAPSHOT_DATE)
            .doUpdate()
            .set(HOLDING_DAILY_SNAPSHOTS.WALLET_ID, DSL.excluded(HOLDING_DAILY_SNAPSHOTS.WALLET_ID))
            .set(HOLDING_DAILY_SNAPSHOTS.CURRENT_PRICE, DSL.excluded(HOLDING_DAILY_SNAPSHOTS.CURRENT_PRICE))
            .set(HOLDING_DAILY_SNAPSHOTS.CURRENT_VALUE, DSL.excluded(HOLDING_DAILY_SNAPSHOTS.CURRENT_VALUE))
            .set(HOLDING_DAILY_SNAPSHOTS.COST_BASIS, DSL.excluded(HOLDING_DAILY_SNAPSHOTS.COST_BASIS))
            .execute()

    fun deleteHoldingSnapshotsBefore(cutoff: LocalDate): Int =
        dsl.deleteFrom(HOLDING_DAILY_SNAPSHOTS)
            .where(HOLDING_DAILY_SNAPSHOTS.SNAPSHOT_DATE.lt(cutoff))
            .execute()

    fun deleteWalletSnapshotsBeforeExceptMonthLatest(cutoff: LocalDate): Int {
        val laterSnapshots = WALLET_DAILY_SNAPSHOTS.`as`("later_snapshots")

        return dsl.deleteFrom(WALLET_DAILY_SNAPSHOTS)
            .where(WALLET_DAILY_SNAPSHOTS.SNAPSHOT_DATE.lt(cutoff))
            .andExists(
                DSL.selectOne()
                    .from(laterSnapshots)
                    .where(laterSnapshots.WALLET_ID.eq(WALLET_DAILY_SNAPSHOTS.WALLET_ID))
                    .and(laterSnapshots.SNAPSHOT_DATE.gt(WALLET_DAILY_SNAPSHOTS.SNAPSHOT_DATE))
                    .and(
                        DSL.trunc(laterSnapshots.SNAPSHOT_DATE, DatePart.MONTH)
                            .eq(DSL.trunc(WALLET_DAILY_SNAPSHOTS.SNAPSHOT_DATE, DatePart.MONTH))
                    )
            )
            .execute()
    }

    companion object {
        private const val GAIN_RATIO_SCALE = 10
    }
}
