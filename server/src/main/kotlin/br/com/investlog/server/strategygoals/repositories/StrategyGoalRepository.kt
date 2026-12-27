package br.com.investlog.server.strategygoals.repositories

import br.com.investlog.server.jooq.finances.tables.records.StrategyGoalsRecord
import br.com.investlog.server.jooq.finances.tables.references.STRATEGY_GOALS
import org.jooq.DSLContext
import org.springframework.stereotype.Repository
import java.time.OffsetDateTime

@Repository
class StrategyGoalRepository(private val dsl: DSLContext) {

    fun findByStrategy(strategyId: Long): StrategyGoal? =
        dsl.selectFrom(STRATEGY_GOALS)
            .where(STRATEGY_GOALS.STRATEGY_ID.eq(strategyId))
            .fetchOne()
            ?.toGoal()

    fun findByStrategies(strategyIds: Collection<Long>): Map<Long, StrategyGoal> =
        dsl.selectFrom(STRATEGY_GOALS)
            .where(STRATEGY_GOALS.STRATEGY_ID.`in`(strategyIds))
            .fetch()
            .map { record -> record.toGoal() }
            .associateBy { goal -> goal.strategyId }

    fun save(goal: StrategyGoal) {
        val values = mapOf(
            STRATEGY_GOALS.GOAL_TYPE to goal.type,
            STRATEGY_GOALS.TARGET_AMOUNT to goal.targetAmount,
            STRATEGY_GOALS.MONTHLY_INCOME to goal.monthlyIncome,
            STRATEGY_GOALS.INCOME_YIELD to goal.incomeYield,
            STRATEGY_GOALS.MONTHLY_COST to goal.monthlyCost,
            STRATEGY_GOALS.COVERAGE_MONTHS to goal.coverageMonths,
            STRATEGY_GOALS.MONTHLY_CONTRIBUTION to goal.monthlyContribution,
            STRATEGY_GOALS.REAL_RETURN to goal.realReturn,
            STRATEGY_GOALS.START_DATE to goal.startDate,
            STRATEGY_GOALS.ANCHOR_DATE to goal.anchorDate,
            STRATEGY_GOALS.START_VALUE to goal.startValue,
        )

        dsl.insertInto(STRATEGY_GOALS)
            .set(STRATEGY_GOALS.STRATEGY_ID, goal.strategyId)
            .set(values)
            .onConflict(STRATEGY_GOALS.STRATEGY_ID)
            .doUpdate()
            .set(values)
            .set(STRATEGY_GOALS.UPDATED_AT, OffsetDateTime.now())
            .execute()
    }

    fun delete(strategyId: Long): Int =
        dsl.deleteFrom(STRATEGY_GOALS)
            .where(STRATEGY_GOALS.STRATEGY_ID.eq(strategyId))
            .execute()

    private fun StrategyGoalsRecord.toGoal() = StrategyGoal(
        strategyId = strategyId!!,
        type = goalType!!,
        targetAmount = targetAmount,
        monthlyIncome = monthlyIncome,
        incomeYield = incomeYield,
        monthlyCost = monthlyCost,
        coverageMonths = coverageMonths,
        monthlyContribution = monthlyContribution,
        realReturn = realReturn,
        startDate = startDate,
        anchorDate = anchorDate,
        startValue = startValue,
    )
}
