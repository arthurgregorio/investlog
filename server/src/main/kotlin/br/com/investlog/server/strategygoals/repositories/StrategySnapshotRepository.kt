package br.com.investlog.server.strategygoals.repositories

import br.com.investlog.server.jooq.finances.tables.references.STRATEGIES
import br.com.investlog.server.jooq.finances.tables.references.STRATEGY_DAILY_SNAPSHOTS
import br.com.investlog.server.jooq.finances.tables.references.STRATEGY_POSITIONS
import br.com.investlog.server.jooq.finances.tables.references.WALLET_MOVES
import org.jooq.DSLContext
import org.jooq.Record
import org.jooq.impl.DSL
import org.springframework.stereotype.Repository
import java.time.LocalDate
import java.time.OffsetDateTime

@Repository
class StrategySnapshotRepository(private val dsl: DSLContext) {

    fun findTransactionTimestamp(): OffsetDateTime =
        dsl.select(DSL.currentOffsetDateTime()).fetchSingle().value1()!!

    fun findTrackedStrategies(): List<TrackedStrategy> =
        dsl.select(STRATEGIES.ID, STRATEGIES.USER_ID)
            .from(STRATEGIES)
            .where(STRATEGIES.IS_DEFAULT.isFalse)
            .fetch { record -> TrackedStrategy(record.get(STRATEGIES.ID)!!, record.get(STRATEGIES.USER_ID)!!) }

    fun findPositions(): List<StrategyPosition> =
        dsl.select(STRATEGY_POSITIONS.asterisk(), STRATEGIES.USER_ID)
            .from(STRATEGY_POSITIONS)
            .join(STRATEGIES).on(STRATEGIES.ID.eq(STRATEGY_POSITIONS.STRATEGY_ID))
            .fetch { record ->
                StrategyPosition(
                    key = HoldingKey(record.get(STRATEGY_POSITIONS.KIND)!!, record.get(STRATEGY_POSITIONS.HOLDING_EXTERNAL_ID)!!),
                    userId = record.get(STRATEGIES.USER_ID)!!,
                    strategyId = record.get(STRATEGY_POSITIONS.STRATEGY_ID)!!,
                    value = record.get(STRATEGY_POSITIONS.VALUE)!!,
                    quantity = record.get(STRATEGY_POSITIONS.QUANTITY),
                    exitedQuantity = record.get(STRATEGY_POSITIONS.EXITED_QUANTITY),
                    costBasis = record.get(STRATEGY_POSITIONS.COST_BASIS)!!,
                    exitedCost = record.get(STRATEGY_POSITIONS.EXITED_COST)!!,
                    exitProceeds = record.get(STRATEGY_POSITIONS.EXIT_PROCEEDS)!!,
                    netIncome = record.get(STRATEGY_POSITIONS.NET_INCOME)!!,
                    valuedAtCost = record.get(STRATEGY_POSITIONS.VALUED_AT_COST)!!,
                    capturedAt = record.get(STRATEGY_POSITIONS.CAPTURED_AT)!!,
                )
            }

    fun findMovesAfter(instant: OffsetDateTime): List<HoldingMove> =
        dsl.selectFrom(WALLET_MOVES)
            .where(WALLET_MOVES.CREATED_AT.gt(instant))
            .orderBy(WALLET_MOVES.CREATED_AT, WALLET_MOVES.ID)
            .fetch { record ->
                HoldingMove(
                    origin = HoldingKey(record.kind!!, record.originHoldingExternalId!!),
                    destination = HoldingKey(record.kind!!, record.destinationHoldingExternalId!!),
                    quantity = record.quantity,
                    createdAt = record.createdAt!!,
                )
            }

    fun findLatestSnapshotsBefore(date: LocalDate): Map<Long, StrategySnapshot> =
        dsl.select(STRATEGY_DAILY_SNAPSHOTS.asterisk())
            .distinctOn(STRATEGY_DAILY_SNAPSHOTS.STRATEGY_ID)
            .from(STRATEGY_DAILY_SNAPSHOTS)
            .where(STRATEGY_DAILY_SNAPSHOTS.SNAPSHOT_DATE.lt(date))
            .orderBy(STRATEGY_DAILY_SNAPSHOTS.STRATEGY_ID, STRATEGY_DAILY_SNAPSHOTS.SNAPSHOT_DATE.desc())
            .fetch { record -> snapshotOf(record) }
            .associateBy { snapshot -> snapshot.strategyId }

    fun findSnapshotsOn(date: LocalDate): Map<Long, StrategySnapshot> =
        dsl.selectFrom(STRATEGY_DAILY_SNAPSHOTS)
            .where(STRATEGY_DAILY_SNAPSHOTS.SNAPSHOT_DATE.eq(date))
            .fetch { record -> snapshotOf(record) }
            .associateBy { snapshot -> snapshot.strategyId }

    fun findSnapshots(strategyId: Long): List<StrategySnapshot> =
        dsl.selectFrom(STRATEGY_DAILY_SNAPSHOTS)
            .where(STRATEGY_DAILY_SNAPSHOTS.STRATEGY_ID.eq(strategyId))
            .orderBy(STRATEGY_DAILY_SNAPSHOTS.SNAPSHOT_DATE)
            .fetch { record -> snapshotOf(record) }

    fun findLastSnapshotUpTo(strategyId: Long, date: LocalDate): StrategySnapshot? =
        dsl.selectFrom(STRATEGY_DAILY_SNAPSHOTS)
            .where(STRATEGY_DAILY_SNAPSHOTS.STRATEGY_ID.eq(strategyId))
            .and(STRATEGY_DAILY_SNAPSHOTS.SNAPSHOT_DATE.le(date))
            .orderBy(STRATEGY_DAILY_SNAPSHOTS.SNAPSHOT_DATE.desc())
            .limit(1)
            .fetchOne { record -> snapshotOf(record) }

    fun findFirstSnapshot(strategyId: Long): StrategySnapshot? =
        dsl.selectFrom(STRATEGY_DAILY_SNAPSHOTS)
            .where(STRATEGY_DAILY_SNAPSHOTS.STRATEGY_ID.eq(strategyId))
            .orderBy(STRATEGY_DAILY_SNAPSHOTS.SNAPSHOT_DATE)
            .limit(1)
            .fetchOne { record -> snapshotOf(record) }

    fun upsert(snapshot: StrategySnapshot) {
        dsl.insertInto(STRATEGY_DAILY_SNAPSHOTS)
            .set(STRATEGY_DAILY_SNAPSHOTS.STRATEGY_ID, snapshot.strategyId)
            .set(STRATEGY_DAILY_SNAPSHOTS.SNAPSHOT_DATE, snapshot.date)
            .set(STRATEGY_DAILY_SNAPSHOTS.VALUE, snapshot.value)
            .set(STRATEGY_DAILY_SNAPSHOTS.MONEY_IN, snapshot.moneyIn)
            .set(STRATEGY_DAILY_SNAPSHOTS.MONEY_OUT, snapshot.moneyOut)
            .set(STRATEGY_DAILY_SNAPSHOTS.RETURN_INDEX, snapshot.returnIndex)
            .onConflict(STRATEGY_DAILY_SNAPSHOTS.STRATEGY_ID, STRATEGY_DAILY_SNAPSHOTS.SNAPSHOT_DATE)
            .doUpdate()
            .set(STRATEGY_DAILY_SNAPSHOTS.VALUE, snapshot.value)
            .set(STRATEGY_DAILY_SNAPSHOTS.MONEY_IN, snapshot.moneyIn)
            .set(STRATEGY_DAILY_SNAPSHOTS.MONEY_OUT, snapshot.moneyOut)
            .set(STRATEGY_DAILY_SNAPSHOTS.RETURN_INDEX, snapshot.returnIndex)
            .execute()
    }

    fun replacePositions(positions: List<StrategyPosition>) {
        dsl.deleteFrom(STRATEGY_POSITIONS).execute()

        val inserts = positions.map { position ->
            dsl.insertInto(STRATEGY_POSITIONS)
                .set(STRATEGY_POSITIONS.STRATEGY_ID, position.strategyId)
                .set(STRATEGY_POSITIONS.KIND, position.key.kind)
                .set(STRATEGY_POSITIONS.HOLDING_EXTERNAL_ID, position.key.externalId)
                .set(STRATEGY_POSITIONS.VALUE, position.value)
                .set(STRATEGY_POSITIONS.QUANTITY, position.quantity)
                .set(STRATEGY_POSITIONS.EXITED_QUANTITY, position.exitedQuantity)
                .set(STRATEGY_POSITIONS.COST_BASIS, position.costBasis)
                .set(STRATEGY_POSITIONS.EXITED_COST, position.exitedCost)
                .set(STRATEGY_POSITIONS.EXIT_PROCEEDS, position.exitProceeds)
                .set(STRATEGY_POSITIONS.NET_INCOME, position.netIncome)
                .set(STRATEGY_POSITIONS.VALUED_AT_COST, position.valuedAtCost)
                .set(STRATEGY_POSITIONS.CAPTURED_AT, position.capturedAt)
        }

        dsl.batch(inserts).execute()
    }

    private fun snapshotOf(record: Record) = StrategySnapshot(
        strategyId = record.get(STRATEGY_DAILY_SNAPSHOTS.STRATEGY_ID)!!,
        date = record.get(STRATEGY_DAILY_SNAPSHOTS.SNAPSHOT_DATE)!!,
        value = record.get(STRATEGY_DAILY_SNAPSHOTS.VALUE)!!,
        moneyIn = record.get(STRATEGY_DAILY_SNAPSHOTS.MONEY_IN)!!,
        moneyOut = record.get(STRATEGY_DAILY_SNAPSHOTS.MONEY_OUT)!!,
        returnIndex = record.get(STRATEGY_DAILY_SNAPSHOTS.RETURN_INDEX)!!,
    )
}
