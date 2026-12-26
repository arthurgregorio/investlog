package br.com.investlog.server.strategygoals

import br.com.investlog.server.strategygoals.services.GoalEvaluator
import br.com.investlog.server.strategygoals.services.GoalStatus
import br.com.investlog.server.strategygoals.services.Growth
import br.com.investlog.server.strategygoals.services.InflationSeries
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GoalEvaluatorTest {

    private val inflation = GoalSamples.inflation()
    private val currentMonth = YearMonth.of(2026, 12)
    private val anchorMonth = YearMonth.of(2026, 1)

    @Test
    fun `brings past months into the money of the last published one`() {
        assertRounded("1.013246", inflation.factor(YearMonth.of(2026, 8)), 6)
        assertRounded("101324.61", BigDecimal("100000") * inflation.factor(YearMonth.of(2026, 8)), 2)
        assertRounded("1.041280", inflation.factor(anchorMonth), 6)
        assertRounded("1", inflation.factor(YearMonth.of(2026, 11)), 0)
        assertRounded("1", inflation.factor(currentMonth), 0)
    }

    @Test
    fun `a series is current up to two months behind and stale after that`() {
        assertEquals(true, InflationSeries(mapOf(YearMonth.of(2026, 10) to BigDecimal.ONE), GoalSamples.today).isCurrent)
        assertEquals(true, InflationSeries(mapOf(YearMonth.of(2026, 9) to BigDecimal.ONE), GoalSamples.today).isStale)
        assertEquals(false, GoalSamples.noInflation().isStale)
        assertEquals(false, GoalSamples.noInflation().isCurrent)
    }

    @Test
    fun `turns the yearly return into a monthly one`() {
        val monthly = Growth(BigDecimal("4"), BigDecimal.ZERO).trajectory(BigDecimal.ONE).elementAt(1) - BigDecimal.ONE

        assertRounded("0.00327374", monthly, 8)
    }

    @Test
    fun `measures a net worth goal against its plan and forecasts it`() {
        val goal = GoalSamples.netWorth()

        val evaluation = evaluate("341000")

        assertRounded("312383.92", goal.startValue!! * inflation.factor(anchorMonth), 2)
        assertRounded("346182.85", evaluation.plannedToday!!, 2)
        assertRounded("-5182.85", evaluation.currentValue - evaluation.plannedToday!!, 2)
        assertEquals(GoalStatus.BEHIND, evaluation.status)
        assertRounded("68", evaluation.percentage, 0)
        assertEquals(currentMonth.plusMonths(48), evaluation.forecastMonth)
        assertEquals(YearMonth.of(2030, 12), evaluation.forecastMonth)
        assertEquals(YearMonth.of(2030, 10), evaluation.plannedMonth)
        assertEquals(57, anchorMonth.until(evaluation.plannedMonth, ChronoUnit.MONTHS))
        assertNull(evaluation.requiredAmount)
    }

    @Test
    fun `forecasts without return, without contribution and without either`() {
        assertEquals(currentMonth.plusMonths(80), evaluate("341000", realReturn = "0").forecastMonth)
        assertEquals(YearMonth.of(2036, 10), evaluate("341000", contribution = "0").forecastMonth)

        val idle = evaluate("341000", contribution = "0", realReturn = "0")
        assertNull(idle.forecastMonth)
        assertEquals(GoalStatus.UNREACHABLE, idle.status)

        val tooFar = evaluate("1000", contribution = "0")
        assertNull(tooFar.forecastMonth)
        assertEquals(GoalStatus.UNREACHABLE, tooFar.status)
    }

    @Test
    fun `a value at or above the target is reached`() {
        val evaluation = evaluate("520000")

        assertEquals(GoalStatus.REACHED, evaluation.status)
        assertRounded("104", evaluation.percentage, 0)
        assertEquals(currentMonth, evaluation.forecastMonth)
    }

    @Test
    fun `is on track within one percent of the plan and ahead above it`() {
        assertEquals(GoalStatus.ON_TRACK, evaluate("346000").status)
        assertEquals(GoalStatus.ON_TRACK, evaluate("349600").status)
        assertEquals(GoalStatus.AHEAD, evaluate("349700").status)
        assertEquals(GoalStatus.BEHIND, evaluate("342700").status)
    }

    @Test
    fun `has no pace without a current series or in the month of the anchor`() {
        val withoutSeries = evaluate("341000", series = GoalSamples.noInflation())
        val stale = evaluate("341000", series = GoalSamples.staleInflation())
        val justAnchored = evaluate("341000", anchorDate = "2026-12-01")

        listOf(withoutSeries, stale).forEach { evaluation ->
            assertEquals(GoalStatus.NONE, evaluation.status)
            assertNull(evaluation.plannedToday)
            assertNull(evaluation.plannedMonth)
            assertEquals(YearMonth.of(2030, 12), evaluation.forecastMonth)
        }
        assertEquals(GoalStatus.NONE, justAnchored.status)
        assertRounded("300000.00", justAnchored.plannedToday!!, 2)
    }

    @Test
    fun `derives the target of a monthly income goal from its yield`() {
        val evaluation = GoalEvaluator.evaluate(GoalSamples.monthlyIncome(), BigDecimal("36700"), inflation, GoalSamples.today)

        assertRounded("300000", evaluation.requiredAmount!!, 0)
        assertRounded("12", evaluation.percentage, 0)
        assertEquals(currentMonth.plusMonths(175), evaluation.forecastMonth)
        assertEquals(YearMonth.of(2041, 7), evaluation.forecastMonth)
    }

    @Test
    fun `counts the months a reserve covers`() {
        val evaluation = GoalEvaluator.evaluate(GoalSamples.reserve(), BigDecimal("64550"), inflation, GoalSamples.today)

        assertRounded("8.1", evaluation.coveredMonths!!, 1)
        assertRounded("67", evaluation.percentage, 0)
        assertRounded("3.9", evaluation.missingMonths!!, 1)
        assertRounded("31450", evaluation.missingAmount!!, 0)
        assertRounded("96000", evaluation.requiredAmount!!, 0)
        assertEquals(GoalStatus.MISSING, evaluation.status)
        assertNull(evaluation.forecastMonth)

        val complete = GoalEvaluator.evaluate(GoalSamples.reserve(), BigDecimal("100000"), inflation, GoalSamples.today)

        assertEquals(GoalStatus.REACHED, complete.status)
        assertRounded("0", complete.missingMonths!!, 0)
        assertRounded("0", complete.missingAmount!!, 0)
    }

    private fun evaluate(
        currentValue: String,
        contribution: String = "2000",
        realReturn: String = "4",
        anchorDate: String = "2026-01-15",
        series: InflationSeries = inflation,
    ) = GoalEvaluator.evaluate(
        GoalSamples.netWorth(contribution = contribution, realReturn = realReturn, anchorDate = anchorDate),
        BigDecimal(currentValue),
        series,
        GoalSamples.today,
    )

    private fun assertRounded(expected: String, actual: BigDecimal, scale: Int) {
        assertEquals(
            BigDecimal(expected).setScale(scale, RoundingMode.HALF_UP),
            actual.round(MathContext.DECIMAL128).setScale(scale, RoundingMode.HALF_UP),
        )
    }
}
