package br.com.investlog.server.strategygoals.services

import br.com.investlog.server.strategygoals.repositories.StrategySnapshot
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth

object GoalReturnCalculator {

    private const val PERCENTAGE_SCALE = 4

    fun calculate(records: List<StrategySnapshot>, anchorDate: LocalDate?, inflation: InflationSeries): GoalReturn? {
        val lastMonth = inflation.lastMonth ?: return null
        val compared = records.filter { record ->
            inflation.covers(record.date) && (anchorDate == null || record.date >= anchorDate)
        }
        if (compared.size < 2 || compared.first().returnIndex.signum() == 0) return null

        val first = compared.first()
        val last = compared.last()
        val nominalGrowth = last.returnIndex.divide(first.returnIndex, MathContext.DECIMAL128)
        val inflationGrowth = inflation.accumulated(YearMonth.from(first.date), minOf(YearMonth.from(last.date), lastMonth))

        return GoalReturn(
            nominal = percentageOf(nominalGrowth),
            inflation = percentageOf(inflationGrowth),
            real = percentageOf(nominalGrowth.divide(inflationGrowth, MathContext.DECIMAL128)),
            since = first.date,
        )
    }

    private fun percentageOf(growth: BigDecimal): BigDecimal =
        (growth - BigDecimal.ONE).movePointRight(2).setScale(PERCENTAGE_SCALE, RoundingMode.HALF_EVEN)
}
