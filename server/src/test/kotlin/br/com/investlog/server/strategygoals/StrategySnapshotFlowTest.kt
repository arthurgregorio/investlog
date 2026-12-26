package br.com.investlog.server.strategygoals

import br.com.investlog.server.jooq.finances.enums.WalletKind
import br.com.investlog.server.jooq.finances.tables.references.CURRENCY_RATES
import br.com.investlog.server.jooq.finances.tables.references.STRATEGY_DAILY_SNAPSHOTS
import br.com.investlog.server.jooq.finances.tables.references.STRATEGY_POSITIONS
import br.com.investlog.server.jooq.system.tables.references.USERS
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import java.math.BigDecimal
import java.math.MathContext
import kotlin.test.Test
import kotlin.test.assertEquals

class StrategySnapshotFlowTest : StrategySnapshotTestSupport() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    @Test
    fun `a backdated lot is money in at today's price`() {
        val strategy = portfolio.strategy()
        val holding = portfolio.stock(portfolio.wallet(), strategy, quantity = "100", price = "20")
        capture()

        portfolio.lot(holding, "100", "10")
        capture()

        assertDay(strategy, value = "4000", moneyIn = "2000", moneyOut = "0", factor = "1")
    }

    @Test
    fun `a deleted lot is money out at today's price`() {
        val strategy = portfolio.strategy()
        val holding = portfolio.stock(portfolio.wallet(), strategy, quantity = "100", price = "20")
        val backdatedLot = portfolio.lot(holding, "100", "10")
        capture()

        portfolio.deleteLot(backdatedLot)
        capture()

        assertDay(strategy, value = "2000", moneyIn = "0", moneyOut = "2000", factor = "1")
    }

    @Test
    fun `a corrected lot price creates no flow`() {
        val strategy = portfolio.strategy()
        val holding = portfolio.stock(portfolio.wallet(), strategy, quantity = "100", price = "20")
        capture()

        portfolio.changeLot(portfolio.lotsOf(holding).single(), "100", "15")
        capture()

        assertDay(strategy, value = "2000", moneyIn = "0", moneyOut = "0", factor = "1")
    }

    @Test
    fun `a split creates no flow`() {
        val strategy = portfolio.strategy()
        val holding = portfolio.stock(portfolio.wallet(), strategy, quantity = "100", price = "20")
        capture()

        portfolio.changeLot(portfolio.lotsOf(holding).single(), "200", "5")
        portfolio.price(holding, "10")
        capture()

        assertDay(strategy, value = "2000", moneyIn = "0", moneyOut = "0", factor = "1")
    }

    @Test
    fun `an exit is money out by its net amount`() {
        val strategy = portfolio.strategy()
        val holding = portfolio.stock(portfolio.wallet(), strategy, quantity = "100", price = "20")
        capture()

        portfolio.exit(holding, quantity = "40", cost = "400", gross = "800", fees = "10")
        capture()

        assertDay(strategy, value = "1200", moneyIn = "0", moneyOut = "790", factor = "0.995")
    }

    @Test
    fun `a holding that gets its first price makes a neutral day`() {
        val strategy = portfolio.strategy()
        val holding = portfolio.stock(portfolio.wallet(), strategy, quantity = "100", price = null)
        capture()

        portfolio.price(holding, "20")
        capture()

        assertDay(strategy, value = "2000", moneyIn = "1000", moneyOut = "0", factor = "1")
    }

    @Test
    fun `units moved in from a holding without strategy are money in`() {
        val strategy = portfolio.strategy()
        val origin = portfolio.wallet()
        val destination = portfolio.wallet()
        val untracked = portfolio.stock(origin, null, quantity = "80", price = "20", ticker = "SAME1")
        portfolio.stock(destination, strategy, quantity = "100", price = "20", ticker = "SAME1")
        capture()

        portfolio.move(origin, destination, untracked, "50")
        capture()

        assertDay(strategy, value = "3000", moneyIn = "1000", moneyOut = "0", factor = "1")
    }

    @Test
    fun `units moved into a new holding of the same strategy are no flow`() {
        val strategy = portfolio.strategy()
        val origin = portfolio.wallet()
        val destination = portfolio.wallet()
        val holding = portfolio.stock(origin, strategy, quantity = "1000", price = "12")
        capture()

        portfolio.assign(portfolio.move(origin, destination, holding, "400"), strategy)
        capture()

        assertDay(strategy, value = "12000", moneyIn = "0", moneyOut = "0", factor = "1")
    }

    @Test
    fun `two moves in one night each take their share of what was left`() {
        val strategy = portfolio.strategy()
        val origin = portfolio.wallet()
        val destination = portfolio.wallet()
        val holding = portfolio.stock(origin, strategy, quantity = "1000", price = "12")
        capture()

        portfolio.assign(portfolio.move(origin, destination, holding, "300"), strategy)
        portfolio.move(origin, destination, holding, "200")
        capture()

        assertDay(strategy, value = "12000", moneyIn = "0", moneyOut = "0", factor = "1")
    }

    @Test
    fun `units moved into another strategy leave one and enter the other`() {
        val strategy = portfolio.strategy()
        val otherStrategy = portfolio.strategy()
        val origin = portfolio.wallet()
        val destination = portfolio.wallet()
        val holding = portfolio.stock(origin, strategy, quantity = "1000", price = "12")
        capture()

        portfolio.assign(portfolio.move(origin, destination, holding, "400"), otherStrategy)
        capture()

        assertDay(strategy, value = "7200", moneyIn = "0", moneyOut = "4800", factor = "1")
        assertDay(otherStrategy, value = "4800", moneyIn = "4800", moneyOut = "0", factor = "1")
    }

    @Test
    fun `a partial move plus a purchase into the origin only counts the purchase`() {
        val strategy = portfolio.strategy()
        val origin = portfolio.wallet()
        val destination = portfolio.wallet()
        val holding = portfolio.stock(origin, strategy, quantity = "1000", price = "12")
        capture()

        portfolio.assign(portfolio.move(origin, destination, holding, "400"), strategy)
        portfolio.lot(holding, "100", "12")
        capture()

        assertDay(strategy, value = "13200", moneyIn = "1200", moneyOut = "0", factor = "1")
    }

    @Test
    fun `a full move that deletes the origin is no flow`() {
        val strategy = portfolio.strategy()
        val origin = portfolio.wallet()
        val destination = portfolio.wallet()
        val holding = portfolio.stock(origin, strategy, quantity = "100", price = "20", ticker = "SAME2")
        portfolio.stock(destination, strategy, quantity = "50", price = "20", ticker = "SAME2")
        capture()

        portfolio.move(origin, destination, holding)
        capture()

        assertDay(strategy, value = "3000", moneyIn = "0", moneyOut = "0", factor = "1")
        assertEquals(1, dsl.fetchCount(STRATEGY_POSITIONS))
    }

    @Test
    fun `a whole holding moved to another wallet is no flow`() {
        val strategy = portfolio.strategy()
        val origin = portfolio.wallet(WalletKind.FUNDS)
        val destination = portfolio.wallet(WalletKind.FUNDS)
        val fund = portfolio.fund(origin, strategy, contributed = "1000", currentValue = "1500")
        capture()

        portfolio.move(origin, destination, fund)
        capture()

        assertDay(strategy, value = "1500", moneyIn = "0", moneyOut = "0", factor = "1")
    }

    @Test
    fun `a partial move after an exit only counts the exit`() {
        val strategy = portfolio.strategy()
        val origin = portfolio.wallet()
        val destination = portfolio.wallet()
        val holding = portfolio.stock(origin, strategy, quantity = "1000", price = "12")
        capture()

        portfolio.exit(holding, quantity = "100", cost = "1000", gross = "1200")
        portfolio.assign(portfolio.move(origin, destination, holding, "400"), strategy)
        capture()

        assertDay(strategy, value = "10800", moneyIn = "0", moneyOut = "1200", factor = "1")
    }

    @Test
    fun `units moved into a holding that was just given a strategy bring its own units in at market value`() {
        val strategy = portfolio.strategy()
        val origin = portfolio.wallet()
        val destination = portfolio.wallet()
        val holding = portfolio.stock(origin, strategy, quantity = "100", price = "20", ticker = "SAME3")
        val untracked = portfolio.stock(destination, null, quantity = "100", price = "20", ticker = "SAME3")
        portfolio.exit(untracked, quantity = "50", cost = "500", gross = "900")
        capture()

        portfolio.assign(untracked, strategy)
        portfolio.move(origin, destination, holding, "40")
        capture()

        assertDay(strategy, value = "3000", moneyIn = "1000", moneyOut = "0", factor = "1")
    }

    @Test
    fun `units moved into a holding without strategy are money out`() {
        val strategy = portfolio.strategy()
        val origin = portfolio.wallet()
        val destination = portfolio.wallet()
        val holding = portfolio.stock(origin, strategy, quantity = "100", price = "20", ticker = "SAME4")
        val untracked = portfolio.stock(destination, null, quantity = "10", price = "20", ticker = "SAME4")
        portfolio.income(untracked, "300")
        capture()

        portfolio.move(origin, destination, holding, "40")
        capture()

        assertDay(strategy, value = "1200", moneyIn = "0", moneyOut = "800", factor = "1")
    }

    @Test
    fun `a move chain through a holding that no longer exists reaches the last one`() {
        val strategy = portfolio.strategy()
        val first = portfolio.wallet()
        val second = portfolio.wallet()
        val third = portfolio.wallet()
        val holding = portfolio.stock(first, strategy, quantity = "100", price = "20", ticker = "SAME5")
        portfolio.stock(third, strategy, quantity = "10", price = "20", ticker = "SAME5")
        capture()

        val middle = portfolio.move(first, second, holding, "100")
        portfolio.move(second, third, middle)
        capture()

        assertDay(strategy, value = "2200", moneyIn = "0", moneyOut = "0", factor = "1")
    }

    @Test
    fun `a full exit with fees leaves the fees as the loss`() {
        val strategy = portfolio.strategy()
        val holding = portfolio.stock(portfolio.wallet(), strategy, quantity = "100", price = "20")
        capture()

        portfolio.exit(holding, quantity = "100", cost = "1000", gross = "2000", fees = "30")
        portfolio.complete(holding)
        capture()

        assertDay(strategy, value = "0", moneyIn = "0", moneyOut = "1970", factor = "0.985")
    }

    @Test
    fun `a reinvestment inside one strategy does not change the index`() {
        val strategy = portfolio.strategy()
        val wallet = portfolio.wallet()
        val sold = portfolio.stock(wallet, strategy, quantity = "100", price = "20")
        capture()

        portfolio.exit(sold, quantity = "50", cost = "500", gross = "1000")
        portfolio.stock(wallet, strategy, quantity = "40", price = "25", lotPrice = "25")
        capture()

        assertDay(strategy, value = "2000", moneyIn = "1000", moneyOut = "1000", factor = "1")
    }

    @Test
    fun `a second run on the same day adds only what changed since the first`() {
        val strategy = portfolio.strategy()
        val holding = portfolio.stock(portfolio.wallet(), strategy, quantity = "100", price = "20")
        capture()
        portfolio.lot(holding, "50", "20")
        capture()

        captureAgain()
        assertDay(strategy, value = "3000", moneyIn = "1000", moneyOut = "0", factor = "1")

        portfolio.lot(holding, "50", "20")
        captureAgain()

        assertDay(strategy, value = "4000", moneyIn = "2000", moneyOut = "0", factor = "1")
        assertEquals(2, dsl.fetchCount(STRATEGY_DAILY_SNAPSHOTS, STRATEGY_DAILY_SNAPSHOTS.STRATEGY_ID.eq(strategy.id)))
    }

    @Test
    fun `after missed nights the day is measured from the last recorded one`() {
        val strategy = portfolio.strategy()
        val holding = portfolio.stock(portfolio.wallet(), strategy, quantity = "100", price = "20")
        capture()

        portfolio.lot(holding, "100", "20")
        portfolio.price(holding, "22")
        captureAfter(days = 5)

        assertDay(strategy, value = "4400", moneyIn = "2200", moneyOut = "0", factor = "1.0476190")
    }

    @Test
    fun `an exchange rate change is return, not money`() {
        val strategy = portfolio.strategy()
        portfolio.stock(portfolio.wallet(currency = "USD"), strategy, quantity = "100", price = "20")
        setUsdRate("5")
        capture()

        setUsdRate("5.5")
        capture()

        assertDay(strategy, value = "11000", moneyIn = "0", moneyOut = "0", factor = "1.1")
        setUsdRate("5")
    }

    @Test
    fun `a fund contribution shows a dip that is cancelled when the fund value is updated`() {
        val strategy = portfolio.strategy()
        val fund = portfolio.fund(portfolio.wallet(WalletKind.FUNDS), strategy, contributed = "1000", currentValue = "1000")
        capture()

        portfolio.contribute(fund, "1000")
        capture()
        assertDay(strategy, value = "1000", moneyIn = "1000", moneyOut = "0", factor = "0.5")
        val dipped = indexOf(strategy)

        portfolio.value(fund, "2000")
        capture()

        assertDay(strategy, value = "2000", moneyIn = "0", moneyOut = "0", factor = "2")
        assertRatio("1", indexOf(strategy), "index after the update")
        assertRatio("0.5", dipped.divide(BigDecimal.ONE, MathContext.DECIMAL128), "index during the dip")
    }

    @Test
    fun `a strategy without holdings is recorded empty and gets no return from its first money`() {
        val strategy = portfolio.strategy()
        capture()

        portfolio.stock(portfolio.wallet(), strategy, quantity = "100", price = "20")
        capture()

        assertDay(strategy, value = "2000", moneyIn = "2000", moneyOut = "0", factor = "1")
    }

    @Test
    fun `another user's holdings are never counted, even when pointed at this strategy's class`() {
        val strategy = portfolio.strategy()
        val otherUserId = registerUser("another-investor@example.com")
        val otherStrategy = portfolio.strategy(otherUserId)
        val otherWallet = portfolio.wallet(userId = otherUserId)
        portfolio.stock(portfolio.wallet(), strategy, quantity = "100", price = "20")
        portfolio.stock(otherWallet, otherStrategy, quantity = "100", price = "30")
        portfolio.stock(otherWallet, strategy, quantity = "100", price = "40")

        capture()
        capture()

        assertDay(strategy, value = "2000", moneyIn = "0", moneyOut = "0", factor = "1")
        assertDay(otherStrategy, value = "3000", moneyIn = "0", moneyOut = "0", factor = "1")
    }

    private fun setUsdRate(rate: String) {
        dsl.update(CURRENCY_RATES)
            .set(CURRENCY_RATES.RATE, BigDecimal(rate))
            .where(CURRENCY_RATES.CURRENCY_CODE.eq("USD"))
            .execute()
    }

    private fun registerUser(email: String): Long {
        restTestClient.post()
            .uri("/private/v1/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Another Investor","email":"$email","password":"Senha123"}""")
            .exchange()
            .expectStatus().is2xxSuccessful

        return dsl.select(USERS.ID).from(USERS).where(USERS.EMAIL.eq(email)).fetchSingle().value1()!!
    }
}
