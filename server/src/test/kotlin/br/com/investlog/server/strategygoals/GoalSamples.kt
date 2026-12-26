package br.com.investlog.server.strategygoals

import br.com.investlog.server.jooq.finances.enums.GoalType
import br.com.investlog.server.strategygoals.repositories.StrategyGoal
import br.com.investlog.server.strategygoals.repositories.StrategySnapshot
import br.com.investlog.server.strategygoals.services.InflationSeries
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth

object GoalSamples {

    val today: LocalDate = LocalDate.of(2026, 12, 26)

    val variations: Map<YearMonth, BigDecimal> =
        listOf("0.33", "0.70", "0.88", "0.67", "0.58", "0.16", "0.07", "-0.32", "0.82", "0.14", "0.36")
            .mapIndexed { index, variation -> YearMonth.of(2026, index + 1) to BigDecimal(variation) }
            .toMap()

    fun inflation() = InflationSeries(variations, today)

    fun staleInflation() = InflationSeries(variations.filterKeys { month -> month <= YearMonth.of(2026, 9) }, today)

    fun noInflation() = InflationSeries(emptyMap(), today)

    fun netWorth(
        contribution: String = "2000",
        realReturn: String = "4",
        anchorDate: String = "2026-01-15",
        startValue: String = "300000",
    ) = StrategyGoal(
        strategyId = 1,
        type = GoalType.NET_WORTH,
        targetAmount = BigDecimal("500000"),
        monthlyContribution = BigDecimal(contribution),
        realReturn = BigDecimal(realReturn),
        startDate = LocalDate.parse(anchorDate),
        anchorDate = LocalDate.parse(anchorDate),
        startValue = BigDecimal(startValue),
    )

    fun monthlyIncome() = netWorth(contribution = "1000").copy(
        type = GoalType.MONTHLY_INCOME,
        targetAmount = null,
        monthlyIncome = BigDecimal("1500"),
        incomeYield = BigDecimal("6"),
    )

    fun reserve() = StrategyGoal(
        strategyId = 1,
        type = GoalType.EMERGENCY_RESERVE,
        monthlyCost = BigDecimal("8000"),
        coverageMonths = 12,
    )

    fun record(date: String, value: String = "1000", index: String = "1") = StrategySnapshot(
        strategyId = 1,
        date = LocalDate.parse(date),
        value = BigDecimal(value),
        moneyIn = BigDecimal.ZERO,
        moneyOut = BigDecimal.ZERO,
        returnIndex = BigDecimal(index),
    )
}
