package br.com.investlog.server.overview

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.createHoldingType
import br.com.investlog.server.createWallet
import br.com.investlog.server.get
import br.com.investlog.server.postCryptoHolding
import br.com.investlog.server.postFundHolding
import br.com.investlog.server.postStockHolding
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Order
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertTrue

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class OverviewSeriesPayloadTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    lateinit var stockTypeId: UUID
    lateinit var fundTypeId: UUID

    @BeforeAll
    fun setup() {
        restTestClient.put()
            .uri("/private/v1/currency-rates/USD")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"rate":7.00}""")
            .exchange()
            .expectStatus().isOk()

        stockTypeId = createHoldingType("Series Payload Stock Type", "STOCKS")
        fundTypeId = createHoldingType("Series Payload Fund Type", "FUNDS")

        val brlStocksWalletId = createWallet("Series BRL Stocks", "STOCKS", "BRL")
        val usdStocksWalletId = createWallet("Series USD Stocks", "STOCKS", "USD")
        val brlCryptoWalletId = createWallet("Series BRL Crypto", "CRYPTO", "BRL")
        val usdFundsWalletId = createWallet("Series USD Funds", "FUNDS", "USD")

        createStockHolding(brlStocksWalletId, "SRBRL3", lotDate = "2025-01-15", quantity = "10", price = "45.00")
        createStockHolding(usdStocksWalletId, "SRUSD3", lotDate = "2025-01-20", quantity = "2", price = "100.00")
        createStockHolding(usdStocksWalletId, "SRUSE3", lotDate = "2025-03-05", quantity = "3", price = "33.33")
        createCryptoHolding(brlCryptoWalletId, "SRBTC", lotDate = "2025-02-10", quantity = "0.5", price = "1234.56")
        createFundHolding(usdFundsWalletId, "Series Fund", contributionDate = "2025-03-25", amount = "321.09")
    }

    private fun createStockHolding(walletId: UUID, ticker: String, lotDate: String, quantity: String, price: String) {
        postStockHolding(walletId, stockTypeId, ticker, lotDate, quantity, price, "50.00")
    }

    private fun createCryptoHolding(walletId: UUID, ticker: String, lotDate: String, quantity: String, price: String) {
        postCryptoHolding(walletId, ticker, lotDate, quantity, price, price, "Series $ticker")
    }

    private fun createFundHolding(walletId: UUID, name: String, contributionDate: String, amount: String) {
        postFundHolding(walletId, fundTypeId, name, contributionDate, amount, amount)
    }

    private fun assertStartsWith(expectedPrefix: String, actual: String) =
        assertTrue(actual.startsWith(expectedPrefix), "expected $actual to start with $expectedPrefix")

    private fun seriesBody(): String = get("/private/v1/overview/series")

    @Test
    @Order(1)
    fun `the series in the anchor currency accumulates every kind month by month`() {
        assertStartsWith(
            """[{"month":"2025-01","ownMoney":1850.0000000000000000000000,"reinvestedProfit":0,"totalInvested":1850.0000000000000000000000,"result":0,"marketValued":false},{"month":"2025-02","ownMoney":2467.28000000000000000000000,"reinvestedProfit":0,"totalInvested":2467.28000000000000000000000,"result":0,"marketValued":false},{"month":"2025-03","ownMoney":5414.84000000000000000000000,"reinvestedProfit":0,"totalInvested":5414.84000000000000000000000,"result":0,"marketValued":false},""",
            seriesBody(),
        )
    }

    @Test
    @Order(2)
    fun `the series in another display currency divides by that currency's rate`() {
        restTestClient.patch()
            .uri("/private/v1/profile")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"preferredCurrency":"USD"}""")
            .exchange()
            .expectStatus().isOk()

        assertStartsWith(
            """[{"month":"2025-01","ownMoney":264.2857142857142857130000,"reinvestedProfit":0,"totalInvested":264.2857142857142857130000,"result":0,"marketValued":false},{"month":"2025-02","ownMoney":352.46857142857142856837920,"reinvestedProfit":0,"totalInvested":352.46857142857142856837920,"result":0,"marketValued":false},{"month":"2025-03","ownMoney":773.54857142857142856837920,"reinvestedProfit":0,"totalInvested":773.54857142857142856837920,"result":0,"marketValued":false},""",
            seriesBody(),
        )
    }
}
