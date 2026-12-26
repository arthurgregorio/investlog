package br.com.investlog.server.strategygoals

import br.com.investlog.server.strategygoals.repositories.StrategyGoal
import br.com.investlog.server.strategygoals.repositories.StrategySnapshot
import br.com.investlog.server.strategygoals.services.GoalEvaluator
import br.com.investlog.server.strategygoals.services.GoalSeriesBuilder
import br.com.investlog.server.strategygoals.services.InflationSeries
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GoalSeriesBuilderTest {

    @Test
    fun `plans from the anchor and projects from today, up to the later of the forecast and planned months`() {
        val series = build(GoalSamples.netWorth())

        val atAnchor = series.planned.first()
        assertEquals(LocalDate.parse("2026-01-15"), atAnchor.date)
        assertEquals(BigDecimal("312383.92"), atAnchor.real)
        assertEquals(BigDecimal("300000.00"), atAnchor.nominal)
        assertEquals(BigDecimal("346182.85"), series.planned[11].real)
        assertEquals(series.planned.last().real, series.planned.last().nominal)
        assertEquals(YearMonth.of(2030, 12), YearMonth.from(series.planned.last().date))

        assertEquals(GoalSamples.today, series.projection.first().date)
        assertEquals(BigDecimal("341000.00"), series.projection.first().real)
        assertNull(series.projection.first().nominal)
        assertEquals(49, series.projection.size)
    }

    @Test
    fun `looks forty eight months ahead without a forecast and at least twelve once reached`() {
        val unreachable = build(GoalSamples.netWorth(contribution = "0", realReturn = "0"))
        val reached = build(GoalSamples.netWorth(startValue = "600000"), currentValue = "600000")

        assertEquals(49, unreachable.projection.size)
        assertEquals(13, reached.projection.size)
    }

    @Test
    fun `keeps every record up to ninety two days and then one a month`() {
        val daily = build(
            GoalSamples.netWorth(),
            records = listOf(GoalSamples.record("2026-09-25"), GoalSamples.record("2026-09-26"), GoalSamples.record("2026-12-26", "1")),
        )

        assertEquals(listOf("2026-09-25", "2026-09-26", "2026-12-26"), daily.actual.map { point -> point.date.toString() })
        assertEquals(BigDecimal("341000.00"), daily.actual.last().nominal)

        val monthly = build(
            GoalSamples.netWorth(),
            records = listOf(GoalSamples.record("2026-09-24"), GoalSamples.record("2026-09-25"), GoalSamples.record("2026-12-25")),
        )

        assertEquals(listOf("2026-09-25", "2026-12-25", "2026-12-26"), monthly.actual.map { point -> point.date.toString() })
    }

    @Test
    fun `brings the history into today's money`() {
        val series = build(GoalSamples.netWorth(), records = listOf(GoalSamples.record("2026-08-31", "100000")))

        assertEquals(BigDecimal("101324.61"), series.actual.first().real)
        assertEquals(BigDecimal("100000.00"), series.actual.first().nominal)
    }

    @Test
    fun `stops history and plan at the last month of a stale series, without projection`() {
        val series = build(
            GoalSamples.netWorth(),
            records = listOf(GoalSamples.record("2026-09-30"), GoalSamples.record("2026-10-01")),
            inflation = GoalSamples.staleInflation(),
        )

        assertEquals(listOf("2026-09-30"), series.actual.map { point -> point.date.toString() })
        assertEquals(YearMonth.of(2026, 9), YearMonth.from(series.planned.last().date))
        assertEquals(emptyList(), series.projection)
    }

    @Test
    fun `has only nominal history without any series`() {
        val series = build(
            GoalSamples.netWorth(),
            records = listOf(GoalSamples.record("2026-12-01")),
            inflation = GoalSamples.noInflation(),
        )

        assertEquals(2, series.actual.size)
        assertNull(series.actual.first().real)
        assertEquals(BigDecimal("1000.00"), series.actual.first().nominal)
        assertEquals(emptyList(), series.planned)
        assertEquals(emptyList(), series.projection)
    }

    @Test
    fun `charts a reserve in months covered, with no plan or projection`() {
        val series = build(
            GoalSamples.reserve(),
            records = listOf(GoalSamples.record("2026-08-31", "64000")),
            currentValue = "64550",
        )

        assertEquals(BigDecimal("8.11"), series.actual.first().real)
        assertEquals(BigDecimal("8.00"), series.actual.first().nominal)
        assertEquals(BigDecimal("8.07"), series.actual.last().real)
        assertEquals(emptyList(), series.planned)
        assertEquals(emptyList(), series.projection)
    }

    private fun build(
        goal: StrategyGoal,
        records: List<StrategySnapshot> = emptyList(),
        currentValue: String = "341000",
        inflation: InflationSeries = GoalSamples.inflation(),
    ) = GoalSeriesBuilder.build(
        goal,
        records,
        GoalEvaluator.evaluate(goal, BigDecimal(currentValue), inflation, GoalSamples.today),
        inflation,
        GoalSamples.today,
    )
}
