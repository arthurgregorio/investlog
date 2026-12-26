package br.com.investlog.server.strategygoals.services

import java.math.BigDecimal
import java.math.MathContext

class Growth(annualReturn: BigDecimal, private val contribution: BigDecimal) {

    private val monthlyFactor =
        BigDecimal.valueOf(StrictMath.pow(1 + annualReturn.movePointLeft(2).toDouble(), 1.0 / MONTHS_IN_YEAR))

    fun trajectory(start: BigDecimal): Sequence<BigDecimal> =
        generateSequence(start) { value -> value.multiply(monthlyFactor, MathContext.DECIMAL128).add(contribution) }

    fun monthsToReach(start: BigDecimal, target: BigDecimal): Long? =
        trajectory(start)
            .take(MAXIMUM_MONTHS + 1)
            .indexOfFirst { value -> value >= target }
            .takeIf { months -> months >= 0 }
            ?.toLong()

    companion object {
        private const val MONTHS_IN_YEAR = 12
        private const val MAXIMUM_MONTHS = 600
    }
}
