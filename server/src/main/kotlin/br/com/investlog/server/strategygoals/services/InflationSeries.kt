package br.com.investlog.server.strategygoals.services

import java.math.BigDecimal
import java.math.MathContext
import java.time.LocalDate
import java.time.YearMonth

class InflationSeries(private val variations: Map<YearMonth, BigDecimal>, today: LocalDate) {

    val lastMonth: YearMonth? = variations.keys.maxOrNull()

    val isAvailable: Boolean = lastMonth != null

    val isCurrent: Boolean = lastMonth != null && lastMonth >= YearMonth.from(today).minusMonths(MONTHS_BEHIND_ACCEPTED)

    val isStale: Boolean = isAvailable && !isCurrent

    fun covers(date: LocalDate): Boolean = !isStale || YearMonth.from(date) <= lastMonth

    fun factor(month: YearMonth): BigDecimal = lastMonth?.let { latest -> accumulated(month, latest) } ?: BigDecimal.ONE

    fun accumulated(after: YearMonth, upTo: YearMonth): BigDecimal =
        variations
            .filterKeys { month -> month > after && month <= upTo }
            .values
            .fold(BigDecimal.ONE) { product, variation ->
                product.multiply(BigDecimal.ONE + variation.movePointLeft(2), MathContext.DECIMAL128)
            }

    companion object {
        private const val MONTHS_BEHIND_ACCEPTED = 2L
    }
}
