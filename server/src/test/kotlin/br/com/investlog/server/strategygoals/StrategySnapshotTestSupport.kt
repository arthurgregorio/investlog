package br.com.investlog.server.strategygoals

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.jooq.finances.tables.references.STRATEGY_DAILY_SNAPSHOTS
import br.com.investlog.server.strategygoals.services.StrategySnapshotService
import br.com.investlog.server.walletmoves.services.WalletMoveService
import org.jooq.DSLContext
import org.junit.jupiter.api.BeforeEach
import org.springframework.beans.factory.annotation.Autowired
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.time.LocalDate
import kotlin.test.assertEquals

abstract class StrategySnapshotTestSupport : BaseIntegrationTest() {

    @Autowired
    lateinit var dsl: DSLContext

    @Autowired
    lateinit var walletMoveService: WalletMoveService

    @Autowired
    lateinit var strategySnapshotService: StrategySnapshotService

    protected lateinit var portfolio: StrategyPortfolioFixture
    private var day = LocalDate.of(2026, 12, 1)

    @BeforeEach
    fun resetPortfolio() {
        portfolio = StrategyPortfolioFixture(dsl, walletMoveService)
        portfolio.clear()
        day = LocalDate.of(2026, 12, 1)
    }

    protected fun capture(): LocalDate {
        day = day.plusDays(1)
        strategySnapshotService.captureSnapshots(day)

        return day
    }

    protected fun captureAgain() {
        strategySnapshotService.captureSnapshots(day)
    }

    protected fun captureAfter(days: Long): LocalDate {
        day = day.plusDays(days - 1)

        return capture()
    }

    protected fun assertDay(strategy: FixtureStrategy, value: String, moneyIn: String, moneyOut: String, factor: String) {
        val (today, previous) = dsl.selectFrom(STRATEGY_DAILY_SNAPSHOTS)
            .where(STRATEGY_DAILY_SNAPSHOTS.STRATEGY_ID.eq(strategy.id))
            .orderBy(STRATEGY_DAILY_SNAPSHOTS.SNAPSHOT_DATE.desc())
            .limit(2)
            .fetch()

        assertAmount(value, today.value!!, "value")
        assertAmount(moneyIn, today.moneyIn!!, "money in")
        assertAmount(moneyOut, today.moneyOut!!, "money out")
        assertRatio(factor, today.returnIndex!!.divide(previous.returnIndex!!, MathContext.DECIMAL128), "day factor")
    }

    protected fun indexOf(strategy: FixtureStrategy): BigDecimal =
        dsl.select(STRATEGY_DAILY_SNAPSHOTS.RETURN_INDEX)
            .from(STRATEGY_DAILY_SNAPSHOTS)
            .where(STRATEGY_DAILY_SNAPSHOTS.STRATEGY_ID.eq(strategy.id))
            .orderBy(STRATEGY_DAILY_SNAPSHOTS.SNAPSHOT_DATE.desc())
            .limit(1)
            .fetchSingle()
            .value1()!!

    protected fun assertAmount(expected: String, actual: BigDecimal, label: String) {
        assertEquals(BigDecimal(expected).setScale(2), actual.setScale(2, RoundingMode.HALF_UP), label)
    }

    protected fun assertRatio(expected: String, actual: BigDecimal, label: String) {
        assertEquals(BigDecimal(expected).setScale(7), actual.setScale(7, RoundingMode.HALF_UP), label)
    }
}
