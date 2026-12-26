package br.com.investlog.server.strategygoals.services

import br.com.investlog.server.jooq.finances.enums.GoalType
import br.com.investlog.server.strategies.services.Shares
import br.com.investlog.server.strategygoals.repositories.StrategyGoal
import br.com.investlog.server.strategygoals.repositories.StrategySnapshot
import br.com.investlog.server.strategygoals.rest.payloads.GoalPointResponse
import java.math.BigDecimal
import java.math.MathContext
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

object GoalSeriesBuilder {

    private const val DAILY_HISTORY_DAYS = 92L
    private const val MINIMUM_MONTHS_AHEAD = 12L
    private const val MONTHS_AHEAD_WITHOUT_FORECAST = 48L

    fun build(
        goal: StrategyGoal,
        records: List<StrategySnapshot>,
        evaluation: GoalEvaluation,
        inflation: InflationSeries,
        today: LocalDate,
    ): GoalSeries {
        val actual = actual(goal, records, evaluation.currentValue, inflation, today)
        if (goal.type == GoalType.EMERGENCY_RESERVE || !inflation.isAvailable) {
            return GoalSeries(actual, emptyList(), emptyList())
        }

        val growth = Growth(goal.realReturn!!, goal.monthlyContribution!!)
        val lastMonth = if (inflation.isStale) inflation.lastMonth!! else horizon(evaluation, YearMonth.from(today))
        val start = goal.startValue!!.multiply(inflation.factor(YearMonth.from(goal.anchorDate!!)), MathContext.DECIMAL128)

        val planned = monthly(goal.anchorDate, lastMonth, growth.trajectory(start)) { date, value ->
            GoalPointResponse(
                date = date,
                real = Shares.money(value),
                nominal = Shares.money(value.divide(inflation.factor(YearMonth.from(date)), MathContext.DECIMAL128)),
            )
        }

        val projection = if (inflation.isStale) {
            emptyList()
        } else {
            monthly(today, lastMonth, growth.trajectory(evaluation.currentValue)) { date, value ->
                GoalPointResponse(date = date, real = Shares.money(value), nominal = null)
            }
        }

        return GoalSeries(actual, planned, projection)
    }

    private fun actual(
        goal: StrategyGoal,
        records: List<StrategySnapshot>,
        currentValue: BigDecimal,
        inflation: InflationSeries,
        today: LocalDate,
    ): List<GoalPointResponse> {
        val liveValue = (today to currentValue).takeIf { inflation.covers(today) }
        val recorded = records
            .filter { record -> inflation.covers(record.date) && (liveValue == null || record.date < today) }
            .map { record -> record.date to record.value }
        val spansFewDays = recorded.isEmpty() ||
            ChronoUnit.DAYS.between(recorded.first().first, liveValue?.first ?: recorded.last().first) <= DAILY_HISTORY_DAYS
        val history = if (spansFewDays) {
            recorded
        } else {
            recorded.groupBy { (date, _) -> YearMonth.from(date) }.values.map { month -> month.last() }
        }
        val divisor = goal.monthlyCost ?: BigDecimal.ONE

        return (history + listOfNotNull(liveValue)).map { (date, value) ->
            val adjusted = value.multiply(inflation.factor(YearMonth.from(date)), MathContext.DECIMAL128)

            GoalPointResponse(
                date = date,
                real = if (inflation.isAvailable) Shares.money(adjusted.divide(divisor, MathContext.DECIMAL128)) else null,
                nominal = Shares.money(value.divide(divisor, MathContext.DECIMAL128)),
            )
        }
    }

    private fun horizon(evaluation: GoalEvaluation, currentMonth: YearMonth): YearMonth {
        val reached = evaluation.forecastMonth
            ?.let { forecast -> maxOf(forecast, evaluation.plannedMonth ?: forecast) }
            ?: currentMonth.plusMonths(MONTHS_AHEAD_WITHOUT_FORECAST)

        return maxOf(reached, currentMonth.plusMonths(MINIMUM_MONTHS_AHEAD))
    }

    private fun monthly(
        from: LocalDate,
        lastMonth: YearMonth,
        values: Sequence<BigDecimal>,
        point: (LocalDate, BigDecimal) -> GoalPointResponse,
    ): List<GoalPointResponse> =
        values
            .mapIndexed { months, value -> from.plusMonths(months.toLong()) to value }
            .takeWhile { (date, _) -> YearMonth.from(date) <= lastMonth }
            .map { (date, value) -> point(date, value) }
            .toList()
}
