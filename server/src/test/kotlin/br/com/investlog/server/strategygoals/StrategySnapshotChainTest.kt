package br.com.investlog.server.strategygoals

import br.com.investlog.server.jooq.finances.enums.WalletKind
import kotlin.test.Test

class StrategySnapshotChainTest : StrategySnapshotTestSupport() {

    @Test
    fun `purchases, exits, payments, contributions and strategy changes only move the index by what they earned`() {
        val strategy = portfolio.strategy()
        val otherStrategy = portfolio.strategy()
        val stocks = portfolio.wallet()
        val funds = portfolio.wallet(WalletKind.FUNDS)
        val traded = portfolio.stock(stocks, strategy, quantity = "200", price = "100", lotPrice = "80")
        val balance = portfolio.stock(stocks, strategy, quantity = "1", price = "70000")
        val fund = portfolio.fund(funds, strategy, contributed = "9000", currentValue = "10000")
        val incoming = portfolio.stock(stocks, otherStrategy, quantity = "200", price = "100")

        capture()
        assertAmount("1", indexOf(strategy), "first index")

        portfolio.lot(traded, "50", "100")
        portfolio.price(balance, "71000")
        capture()
        assertDay(strategy, value = "106000", moneyIn = "5000", moneyOut = "0", factor = "1.0095238")
        assertRatio("1.0095238", indexOf(strategy), "index")

        portfolio.exit(traded, quantity = "100", cost = "8000", gross = "10000")
        portfolio.price(balance, "71500")
        capture()
        assertDay(strategy, value = "96500", moneyIn = "0", moneyOut = "10000", factor = "1.0047170")
        assertRatio("1.0142857", indexOf(strategy), "index")

        portfolio.income(balance, "500")
        portfolio.price(balance, "71200")
        capture()
        assertDay(strategy, value = "96200", moneyIn = "0", moneyOut = "500", factor = "1.0020725")
        assertRatio("1.0163879", indexOf(strategy), "index")

        portfolio.contribute(fund, "1000")
        capture()
        assertDay(strategy, value = "96200", moneyIn = "1000", moneyOut = "0", factor = "0.9897119")
        assertRatio("1.0059312", indexOf(strategy), "index")

        portfolio.value(fund, "11000")
        capture()
        assertDay(strategy, value = "97200", moneyIn = "0", moneyOut = "0", factor = "1.0103950")
        assertRatio("1.0163879", indexOf(strategy), "index")

        portfolio.assign(incoming, strategy)
        capture()
        assertDay(strategy, value = "117200", moneyIn = "20000", moneyOut = "0", factor = "1.0000000")
        assertRatio("1.0163879", indexOf(strategy), "index")

        portfolio.delete(incoming)
        capture()
        assertDay(strategy, value = "97200", moneyIn = "0", moneyOut = "20000", factor = "1.0000000")
        assertRatio("1.0163879", indexOf(strategy), "index")
    }
}
