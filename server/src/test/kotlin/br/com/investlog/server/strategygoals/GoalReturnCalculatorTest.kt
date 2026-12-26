package br.com.investlog.server.strategygoals

import br.com.investlog.server.strategygoals.services.GoalReturnCalculator
import java.math.BigDecimal
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GoalReturnCalculatorTest {

    private val anchor = LocalDate.parse("2026-08-10")

    private val chain = listOf(
        GoalSamples.record("2026-07-31", index = "0.5"),
        GoalSamples.record("2026-08-15", index = "1"),
        GoalSamples.record("2026-09-15", index = "1.0095238"),
        GoalSamples.record("2026-12-20", index = "1.0163879"),
    )

    @Test
    fun `discounts inflation from the return since the anchor record`() {
        val performance = GoalReturnCalculator.calculate(chain, anchor, GoalSamples.inflation())!!

        assertEquals(BigDecimal("1.6388"), performance.nominal)
        assertEquals(BigDecimal("1.3246"), performance.inflation)
        assertEquals(BigDecimal("0.3101"), performance.real)
        assertEquals(LocalDate.parse("2026-08-15"), performance.since)
    }

    @Test
    fun `starts at the first record for a goal without an anchor`() {
        val performance = GoalReturnCalculator.calculate(chain, null, GoalSamples.inflation())!!

        assertEquals(LocalDate.parse("2026-07-31"), performance.since)
    }

    @Test
    fun `ends nominal and inflation alike at the last month of a stale series`() {
        val performance = GoalReturnCalculator.calculate(chain, anchor, GoalSamples.staleInflation())!!

        assertEquals(BigDecimal("0.9524"), performance.nominal)
        assertEquals(BigDecimal("0.8200"), performance.inflation)
    }

    @Test
    fun `is empty without two records, a series or a usable index`() {
        assertNull(GoalReturnCalculator.calculate(chain.takeLast(1), anchor, GoalSamples.inflation()))
        assertNull(GoalReturnCalculator.calculate(chain, anchor, GoalSamples.noInflation()))
        assertNull(
            GoalReturnCalculator.calculate(
                listOf(GoalSamples.record("2026-08-15", index = "0"), GoalSamples.record("2026-09-15")),
                anchor,
                GoalSamples.inflation(),
            ),
        )
    }
}
