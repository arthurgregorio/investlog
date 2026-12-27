package br.com.investlog.server.overview

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.createWallet
import br.com.investlog.server.get
import br.com.investlog.server.postStockHolding
import br.com.investlog.server.typelists.rest.payloads.TypeResponse
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Order
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class OverviewSummaryPayloadTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    lateinit var stockTypeId: UUID

    @BeforeAll
    fun setup() {
        restTestClient.put()
            .uri("/private/v1/currency-rates/USD")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"rate":7.00}""")
            .exchange()
            .expectStatus().isOk()

        stockTypeId = restTestClient.post()
            .uri("/private/v1/holding-types")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Summary Payload Type","kinds":["STOCKS"]}""")
            .exchange()
            .returnResult<TypeResponse>()
            .responseBody!!
            .id

        val brlWalletId = createWallet("Summary BRL", "BRL")
        val usdWalletId = createWallet("Summary USD", "USD")

        createStockHolding(brlWalletId, "SMBRL3", currentPrice = "50.00", quantity = "10", price = "45.00")
        createStockHolding(usdWalletId, "SMUSD3", currentPrice = "110.00", quantity = "2", price = "100.00")
        createStockHolding(usdWalletId, "SMNPR3", currentPrice = null, quantity = "3", price = "33.33")
    }

    private fun createWallet(name: String, currency: String): UUID = createWallet(name, "STOCKS", currency)

    private fun createStockHolding(walletId: UUID, ticker: String, currentPrice: String?, quantity: String, price: String) {
        postStockHolding(walletId, stockTypeId, ticker, "2025-01-15", quantity, price, currentPrice)
    }

    private fun summaryBody(): String = get("/private/v1/overview")

    @Test
    @Order(1)
    fun `the summary in the anchor currency converts every wallet at its stored rate`() {
        assertEquals(
            """{"displayCurrency":"BRL","totalCostBasis":2549.9300000000000000000000,"totalCurrentValue":2040.0000000000000000000000,"totalCash":0,"totalGain":-509.9300000000000000000000,"totalGainPct":-19.9978038600,"positionsValue":2040.0000000000000000000000,"ownMoney":2549.9300000000000000000000,"realizedProfit":0,"lifetimeResult":-509.9300000000000000000000,"lifetimeResultPct":-19.9978038600,"unpricedHoldingCount":1,"cashWalletCount":0,"kindSummaries":[{"kind":"STOCKS","holdingCount":3,"walletCount":2,"totalCostBasis":2549.9300000000000000000000,"totalCurrentValue":2040.0000000000000000000000,"totalGain":-509.9300000000000000000000,"totalGainPct":-19.9978038600}]}""",
            summaryBody(),
        )
    }

    @Test
    @Order(2)
    fun `the summary in another display currency divides by that currency's rate`() {
        restTestClient.patch()
            .uri("/private/v1/profile")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"preferredCurrency":"USD"}""")
            .exchange()
            .expectStatus().isOk()

        assertEquals(
            """{"displayCurrency":"USD","totalCostBasis":364.2757142857142857130000,"totalCurrentValue":291.4285714285714285700000,"totalCash":0,"totalGain":-72.8471428571428571430000,"totalGainPct":-19.9978038600,"positionsValue":291.4285714285714285700000,"ownMoney":364.2757142857142857130000,"realizedProfit":0,"lifetimeResult":-72.8471428571428571430000,"lifetimeResultPct":-19.9978038600,"unpricedHoldingCount":1,"cashWalletCount":0,"kindSummaries":[{"kind":"STOCKS","holdingCount":3,"walletCount":2,"totalCostBasis":364.2757142857142857130000,"totalCurrentValue":291.4285714285714285700000,"totalGain":-72.8471428571428571430000,"totalGainPct":-19.9978038600}]}""",
            summaryBody(),
        )
    }
}
