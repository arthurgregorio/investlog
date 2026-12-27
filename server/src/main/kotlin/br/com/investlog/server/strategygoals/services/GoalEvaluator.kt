package br.com.investlog.server.strategygoals.services

import br.com.investlog.server.jooq.finances.enums.GoalType
import br.com.investlog.server.strategygoals.repositories.StrategyGoal
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

object GoalEvaluator {

    private val MONTHS_IN_YEAR = BigDecimal("12")
    private val ON_TRACK_TOLERANCE = BigDecimal("0.01")

    fun evaluate(goal: StrategyGoal, currentValue: BigDecimal, inflation: InflationSeries, today: LocalDate): GoalEvaluation =
        if (goal.type == GoalType.EMERGENCY_RESERVE) reserve(goal, currentValue)
        else accumulation(goal, currentValue, inflation, YearMonth.from(today))

    fun target(goal: StrategyGoal): BigDecimal = goal.targetAmount
        ?: goal.monthlyIncome!!.multiply(MONTHS_IN_YEAR)
            .movePointRight(2)
            .divide(goal.incomeYield!!, MathContext.DECIMAL128)

    private fun reserve(goal: StrategyGoal, currentValue: BigDecimal): GoalEvaluation {
        val monthlyCost = goal.monthlyCost!!
        val coverageMonths = goal.coverageMonths!!.toBigDecimal()
        val required = monthlyCost.multiply(coverageMonths)
        val covered = currentValue.divide(monthlyCost, MathContext.DECIMAL128)

        return GoalEvaluation(
            currentValue = currentValue,
            percentage = percentage(currentValue, required),
            status = if (currentValue >= required) GoalStatus.REACHED else GoalStatus.MISSING,
            requiredAmount = required,
            coveredMonths = covered,
            missingMonths = (coverageMonths - covered).max(BigDecimal.ZERO),
            missingAmount = (required - currentValue).max(BigDecimal.ZERO),
        )
    }

    private fun accumulation(
        goal: StrategyGoal,
        currentValue: BigDecimal,
        inflation: InflationSeries,
        currentMonth: YearMonth,
    ): GoalEvaluation {
        val target = target(goal)
        val growth = Growth(goal.realReturn!!, goal.monthlyContribution!!)
        val anchorMonth = YearMonth.from(goal.anchorDate!!)
        val start = goal.startValue!!.multiply(inflation.factor(anchorMonth), MathContext.DECIMAL128)
        val forecastMonth = growth.monthsToReach(currentValue, target)?.let(currentMonth::plusMonths)

        val plannedToday = if (inflation.isCurrent) {
            growth.trajectory(start).elementAt(anchorMonth.until(currentMonth, ChronoUnit.MONTHS).toInt())
        } else {
            null
        }

        val status = when {
            currentValue >= target -> GoalStatus.REACHED
            forecastMonth == null -> GoalStatus.UNREACHABLE
            plannedToday == null || anchorMonth == currentMonth -> GoalStatus.NONE
            else -> pace(currentValue, plannedToday)
        }

        return GoalEvaluation(
            currentValue = currentValue,
            percentage = percentage(currentValue, target),
            status = status,
            requiredAmount = target.takeIf { goal.type == GoalType.MONTHLY_INCOME },
            forecastMonth = forecastMonth,
            plannedMonth = if (inflation.isCurrent) growth.monthsToReach(start, target)?.let(anchorMonth::plusMonths) else null,
            plannedToday = plannedToday,
        )
    }

    private fun pace(currentValue: BigDecimal, planned: BigDecimal): GoalStatus {
        val difference = currentValue - planned

        return when {
            difference.abs() <= planned.multiply(ON_TRACK_TOLERANCE) -> GoalStatus.ON_TRACK
            difference.signum() > 0 -> GoalStatus.AHEAD
            else -> GoalStatus.BEHIND
        }
    }

    private fun percentage(part: BigDecimal, whole: BigDecimal): BigDecimal =
        part.movePointRight(2).divide(whole, 0, RoundingMode.DOWN)
}
