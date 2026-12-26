package br.com.investlog.server.strategygoals

import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals

class StrategySnapshotReversalTest : StrategySnapshotTestSupport() {

    @Test
    fun `a payment deleted after its capture takes the index back to where it was`() {
        val strategy = portfolio.strategy()
        val holding = portfolio.stock(portfolio.wallet(), strategy, quantity = "500", price = "20")
        capture()
        portfolio.income(holding, "5000")
        capture()
        assertDay(strategy, value = "10000", moneyIn = "0", moneyOut = "5000", factor = "1.5")

        portfolio.deleteIncome(holding)
        capture()

        assertDay(strategy, value = "10000", moneyIn = "5000", moneyOut = "0", factor = "0.6666667")
        assertEquals(0, BigDecimal.ONE.compareTo(indexOf(strategy)))
    }

    @Test
    fun `a lowered payment is money in by the difference`() {
        val strategy = portfolio.strategy()
        val holding = portfolio.stock(portfolio.wallet(), strategy, quantity = "500", price = "20")
        capture()
        portfolio.income(holding, "50000")
        capture()

        portfolio.deleteIncome(holding)
        portfolio.income(holding, "500")
        capture()

        assertDay(strategy, value = "10000", moneyIn = "49500", moneyOut = "0", factor = "0.1680672")
        assertRatio("1.0084034", indexOf(strategy), "index")
    }

    @Test
    fun `an undone withdrawal is money in and leaves only the price change`() {
        val strategy = portfolio.strategy()
        val wallet = portfolio.wallet()
        val withdrawn = portfolio.stock(wallet, strategy, quantity = "100", price = "100")
        portfolio.stock(wallet, strategy, quantity = "5", price = "20")
        capture()
        portfolio.exit(withdrawn, quantity = "100", cost = "1000", gross = "10000")
        portfolio.complete(withdrawn)
        capture()
        assertDay(strategy, value = "100", moneyIn = "0", moneyOut = "10000", factor = "1")

        portfolio.undoExits(withdrawn)
        portfolio.price(withdrawn, "90")
        capture()

        assertDay(strategy, value = "9100", moneyIn = "10000", moneyOut = "0", factor = "0.9009901")
    }

    @Test
    fun `a withdrawal undone before the same day is captured again changes nothing`() {
        val strategy = portfolio.strategy()
        val holding = portfolio.stock(portfolio.wallet(), strategy, quantity = "100", price = "100")
        capture()
        portfolio.exit(holding, quantity = "100", cost = "1000", gross = "10000")
        portfolio.complete(holding)
        capture()

        portfolio.undoExits(holding)
        captureAgain()

        assertDay(strategy, value = "10000", moneyIn = "10000", moneyOut = "10000", factor = "1")
    }

    @Test
    fun `a payment deleted on the day the holding gets its first price leaves that day neutral`() {
        val strategy = portfolio.strategy()
        val wallet = portfolio.wallet()
        val unpriced = portfolio.stock(wallet, strategy, quantity = "100", price = null)
        portfolio.stock(wallet, strategy, quantity = "100", price = "20")
        capture()
        portfolio.income(unpriced, "500")
        capture()

        portfolio.deleteIncome(unpriced)
        portfolio.price(unpriced, "20")
        capture()

        assertDay(strategy, value = "4000", moneyIn = "1000", moneyOut = "0", factor = "1")
    }
}
