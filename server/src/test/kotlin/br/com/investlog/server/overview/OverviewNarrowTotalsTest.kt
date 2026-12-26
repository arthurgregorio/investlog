package br.com.investlog.server.overview

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.overview.rest.payloads.PortfolioSummaryResponse
import br.com.investlog.server.overview.rest.payloads.SeriesPointResponse
import br.com.investlog.server.stockholdings.rest.payloads.StockHoldingResponse
import br.com.investlog.server.typelists.rest.payloads.TypeResponse
import br.com.investlog.server.wallets.rest.payloads.WalletResponse
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class OverviewNarrowTotalsTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    private val today = LocalDate.now(ZoneId.of("America/Sao_Paulo"))

    @BeforeAll
    fun setup() {
        val typeId = restTestClient.post()
            .uri("/private/v1/holding-types")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Narrow Totals Type","kinds":["STOCKS"]}""")
            .exchange()
            .returnResult<TypeResponse>()
            .responseBody!!
            .id
        val cashWalletId = createWallet("Narrow Cash")
        val futureWalletId = createWallet("Narrow Future")

        val soldHoldingId = createStock(cashWalletId, typeId, "NARW3", today.minusMonths(2), currentPrice = "15")
        createStock(futureWalletId, typeId, "NARF3", today.plusMonths(1), currentPrice = "12")
        createStock(futureWalletId, typeId, "NARU3", today.minusMonths(1), currentPrice = null)

        restTestClient.post()
            .uri("/private/v1/wallets/$cashWalletId/stock-holdings/$soldHoldingId/withdrawals")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"resultDate":"$today","quantity":4,"unitPrice":20}""")
            .exchange()
            .expectStatus().isCreated()
    }

    @Test
    fun `the series ends this month on the summary's lifetime result, with purchases dated in the future`() {
        val summary = summary()
        val series = restTestClient.get()
            .uri("/private/v1/overview/series")
            .exchange()
            .expectStatus().isOk()
            .returnResult<List<SeriesPointResponse>>()
            .responseBody!!

        val currentPoint = series.single { point -> point.month == YearMonth.from(today).toString() }

        assertEquals(summary.lifetimeResult, currentPoint.result)
        assertEquals(YearMonth.from(today.plusMonths(1)).toString(), series.last().month)
    }

    @Test
    fun `the summary counts the wallets holding cash and the holdings without a price`() {
        val summary = summary()

        assertEquals(1, summary.cashWalletCount)
        assertEquals(1, summary.unpricedHoldingCount)
        assertEquals(0, BigDecimal("80").compareTo(summary.totalCash))
    }

    private fun summary(): PortfolioSummaryResponse = restTestClient.get()
        .uri("/private/v1/overview")
        .exchange()
        .expectStatus().isOk()
        .returnResult<PortfolioSummaryResponse>()
        .responseBody!!

    private fun createWallet(name: String): UUID = restTestClient.post()
        .uri("/private/v1/wallets")
        .contentType(MediaType.APPLICATION_JSON)
        .body("""{"name":"$name","kind":"stocks","currency":"BRL"}""")
        .exchange()
        .returnResult<WalletResponse>()
        .responseBody!!
        .id

    private fun createStock(walletId: UUID, typeId: UUID, ticker: String, lotDate: LocalDate, currentPrice: String?): UUID =
        restTestClient.post()
            .uri("/private/v1/wallets/$walletId/stock-holdings")
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """{"typeId":"$typeId","ticker":"$ticker","name":"Holding $ticker","currentPrice":$currentPrice,
                "lot":{"lotDate":"$lotDate","quantity":10,"price":10}}"""
            )
            .exchange()
            .expectStatus().isCreated()
            .returnResult<StockHoldingResponse>()
            .responseBody!!
            .id
}
