package br.com.investlog.server.overview

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.cents
import br.com.investlog.server.createWallet
import br.com.investlog.server.overview
import br.com.investlog.server.overview.rest.payloads.SeriesPointResponse
import br.com.investlog.server.overviewSeries
import br.com.investlog.server.post
import br.com.investlog.server.postStockHolding
import br.com.investlog.server.typelists.rest.payloads.TypeResponse
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Order
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import java.math.BigDecimal
import java.time.YearMonth
import java.time.ZoneId
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class OverviewCapitalSeriesTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    lateinit var stockTypeId: UUID
    lateinit var realWalletId: UUID
    lateinit var tradedHoldingId: UUID

    @BeforeAll
    fun setup() {
        restTestClient.put()
            .uri("/private/v1/currency-rates/USD")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"rate":5.00}""")
            .exchange()
            .expectStatus().isOk()

        stockTypeId = restTestClient.post()
            .uri("/private/v1/holding-types")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Capital Series Type","kinds":["STOCKS"]}""")
            .exchange()
            .returnResult<TypeResponse>()
            .responseBody!!
            .id

        realWalletId = createWallet("Capital Real", "BRL")
        val dollarWalletId = createWallet("Capital Dólar", "USD")

        tradedHoldingId = createStock(realWalletId, "CAPX3", "2025-01-10", "10", "30")
        val sourceHoldingId = createStock(realWalletId, "CAPZ3", "2025-01-11", "10", "10")
        val dollarHoldingId = createStock(dollarWalletId, "CAPY", "2025-01-12", "10", "10")

        post("/private/v1/wallets/$realWalletId/stock-holdings/$tradedHoldingId/withdrawals", """{"resultDate":"2025-02-01","quantity":4,"unitPrice":50}""")
        post("/private/v1/wallets/$realWalletId/stock-holdings/$tradedHoldingId/lots", """{"lotDate":"2025-02-15","quantity":2,"price":50}""")
        post("/private/v1/wallets/$dollarWalletId/stock-holdings/$dollarHoldingId/withdrawals", """{"resultDate":"2025-02-05","quantity":5,"unitPrice":20}""")
        post("/private/v1/wallets/$dollarWalletId/cash-transfers", """{"destinationWalletId":"$realWalletId","transferDate":"2025-02-10","amount":100,"rate":5.2}""")
        post("/private/v1/wallets/$realWalletId/cash-withdrawals", """{"withdrawalDate":"2025-03-01","amount":50,"bankName":"Itaú"}""")
        post(
            "/private/v1/reinvestments",
            """
            {
              "sourceKind":"STOCKS","sourceHoldingId":"$sourceHoldingId",
              "destinationKind":"STOCKS","destinationHoldingId":"$tradedHoldingId",
              "reinvestmentDate":"2025-03-10","quantity":5,"unitPrice":20
            }
            """.trimIndent(),
        )
    }

    private fun createWallet(name: String, currency: String): UUID = createWallet(name, "STOCKS", currency)

    private fun createStock(walletId: UUID, ticker: String, lotDate: String, quantity: String, price: String): UUID =
        postStockHolding(walletId, stockTypeId, ticker, lotDate, quantity, price, "50").id

    private fun assertMonth(point: SeriesPointResponse, month: String, ownMoney: String, reinvestedProfit: String) {
        assertEquals(month, point.month)
        assertEquals(BigDecimal(ownMoney), cents(point.ownMoney))
        assertEquals(BigDecimal(reinvestedProfit), cents(point.reinvestedProfit))
        assertEquals(cents(point.ownMoney + point.reinvestedProfit), cents(point.totalInvested))
    }

    @Test
    @Order(1)
    fun `own money counts new money and transfers less bank withdrawals, and every exit adds its profit`() {
        val points = overviewSeries()

        assertMonth(points[0], "2025-01", "900.00", "0.00")
        assertMonth(points[1], "2025-02", "920.00", "330.00")
        assertMonth(points[2], "2025-03", "870.00", "380.00")
    }

    @Test
    @Order(2)
    fun `the series has one point per calendar month up to the current month, repeating the totals of quiet months`() {
        val points = overviewSeries()
        val currentMonth = YearMonth.now(ZoneId.of("America/Sao_Paulo"))

        assertEquals(
            generateSequence(YearMonth.of(2025, 1)) { month -> month.plusMonths(1) }
                .takeWhile { month -> !month.isAfter(currentMonth) }
                .map { month -> month.toString() }
                .toList(),
            points.map { point -> point.month },
        )
        assertMonth(points[3], "2025-04", "870.00", "380.00")
        assertEquals(cents(points[3].reinvestedProfit), cents(points[3].result))
        assertFalse(points[3].marketValued)
    }

    @Test
    @Order(3)
    fun `the lifetime result is realized profit plus the current result, and the series ends on it`() {
        val summary = overview()

        assertEquals(BigDecimal("870.00"), cents(summary.ownMoney))
        assertEquals(BigDecimal("380.00"), cents(summary.realizedProfit))
        assertEquals(cents(summary.totalCurrentValue - summary.ownMoney), cents(summary.lifetimeResult))
        assertEquals(cents(summary.realizedProfit + summary.totalGain), cents(summary.lifetimeResult))
        assertEquals(cents(summary.totalCurrentValue - summary.totalCash), cents(summary.positionsValue))
        assertEquals(1, summary.cashWalletCount)
        assertEquals(0, summary.unpricedHoldingCount)
        assertEquals(summary.lifetimeResult, overviewSeries().last().result)
    }

    @Test
    @Order(4)
    fun `the series ends at the invested cost basis plus the cash, also after a partial move`() {
        val before = overviewSeries().last()
        val summaryBefore = overview()
        assertEquals(cents(summaryBefore.totalCostBasis + summaryBefore.totalCash), cents(before.ownMoney + before.reinvestedProfit))
        assertEquals(BigDecimal("1250.00"), cents(before.totalInvested))

        val destinationWalletId = createWallet("Capital Destino", "BRL")
        post("/private/v1/wallets/$realWalletId/moves", """{"destinationWalletId":"$destinationWalletId","items":[{"holdingId":"$tradedHoldingId","quantity":3}]}""")

        val after = overviewSeries().last()
        val summaryAfter = overview()
        assertEquals(cents(summaryAfter.totalCostBasis + summaryAfter.totalCash), cents(after.ownMoney + after.reinvestedProfit))
        assertEquals(BigDecimal("1250.00"), cents(after.totalInvested))
    }
}
