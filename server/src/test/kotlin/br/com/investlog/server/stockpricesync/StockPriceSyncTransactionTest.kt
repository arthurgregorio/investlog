package br.com.investlog.server.stockpricesync

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.shared.activeConnections
import br.com.investlog.server.stockholdings.rest.payloads.StockHoldingResponse
import br.com.investlog.server.stockpricesync.services.StockPriceSyncService
import br.com.investlog.server.typelists.rest.payloads.TypeResponse
import br.com.investlog.server.wallets.rest.payloads.WalletResponse
import com.github.tomakehurst.wiremock.WireMockServer
import com.github.tomakehurst.wiremock.client.WireMock.aResponse
import com.github.tomakehurst.wiremock.client.WireMock.equalTo
import com.github.tomakehurst.wiremock.client.WireMock.get
import com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor
import com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo
import com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig
import javax.sql.DataSource
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import java.math.BigDecimal
import java.util.UUID
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class StockPriceSyncTransactionTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    @Autowired
    lateinit var stockPriceSyncService: StockPriceSyncService

    @Autowired
    lateinit var dataSource: DataSource

    @AfterAll
    fun tearDown() {
        wireMockServer.stop()
    }

    @Test
    fun `no transaction is open while brapi answers, and what the user changes meanwhile is kept`() {
        val walletId = createWallet()
        val typeId = createType()
        val untouched = createHolding(walletId, typeId, "KEEP3")
        val repriced = createHolding(walletId, typeId, "EDIT3")
        val renamed = createHolding(walletId, typeId, "NAME3")
        val sold = createHolding(walletId, typeId, "SOLD3")
        val deleted = createHolding(walletId, typeId, "GONE3")
        val soldBefore = createHolding(walletId, typeId, "PAST3")
        sell(walletId, soldBefore.id)
        wireMockServer.stubFor(
            get(urlPathEqualTo("/v2/stocks/quote")).willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("""{"results":[{"symbol":"ANY","data":{"regularMarketPrice":99.00}}]}""")
                    .withFixedDelay(DELAY_MILLISECONDS),
            )
        )

        val synchronization = thread { stockPriceSyncService.syncPrices() }
        waitForFirstRequest()

        assertEquals(0, dataSource.activeConnections())
        patch(walletId, repriced.id, """{"currentPrice":12.00}""")
        patch(walletId, renamed.id, """{"ticker":"NEWN3"}""")
        sell(walletId, sold.id)
        restTestClient.delete()
            .uri("/private/v1/wallets/$walletId/stock-holdings/${deleted.id}")
            .exchange()
            .expectStatus().isNoContent()
        assertTrue(synchronization.isAlive)

        synchronization.join()

        assertEquals(BigDecimal("99.00"), priceOf(walletId, untouched.id))
        assertEquals(BigDecimal("12.00"), priceOf(walletId, repriced.id))
        assertEquals(BigDecimal("10.00"), priceOf(walletId, renamed.id))
        assertEquals(BigDecimal("10.00"), priceOf(walletId, sold.id))
        assertEquals(BigDecimal("10.00"), priceOf(walletId, soldBefore.id))
        wireMockServer.verify(0, getRequestedFor(urlPathEqualTo("/v2/stocks/quote")).withQueryParam("symbols", equalTo("PAST3")))
    }

    private fun waitForFirstRequest() {
        val deadline = System.currentTimeMillis() + DELAY_MILLISECONDS
        while (wireMockServer.allServeEvents.isEmpty()) {
            check(System.currentTimeMillis() < deadline) { "brapi was never called" }
            Thread.sleep(20)
        }
    }

    private fun createWallet(): UUID = restTestClient.post()
        .uri("/private/v1/wallets")
        .contentType(MediaType.APPLICATION_JSON)
        .body("""{"name":"Slow Quotes","kind":"stocks","currency":"BRL"}""")
        .exchange()
        .returnResult<WalletResponse>()
        .responseBody!!
        .id

    private fun createType(): UUID = restTestClient.post()
        .uri("/private/v1/holding-types")
        .contentType(MediaType.APPLICATION_JSON)
        .body("""{"name":"Slow Quotes Type","kinds":["STOCKS"]}""")
        .exchange()
        .returnResult<TypeResponse>()
        .responseBody!!
        .id

    private fun createHolding(walletId: UUID, typeId: UUID, ticker: String): StockHoldingResponse = restTestClient.post()
        .uri("/private/v1/wallets/$walletId/stock-holdings")
        .contentType(MediaType.APPLICATION_JSON)
        .body(
            """{"typeId":"$typeId","ticker":"$ticker","name":"$ticker","currentPrice":10.00,
               "lot":{"lotDate":"2024-01-15","quantity":100,"price":10.00}}""",
        )
        .exchange()
        .expectStatus().isCreated()
        .returnResult<StockHoldingResponse>()
        .responseBody!!

    private fun patch(walletId: UUID, holdingId: UUID, body: String) {
        restTestClient.patch()
            .uri("/private/v1/wallets/$walletId/stock-holdings/$holdingId")
            .contentType(MediaType.APPLICATION_JSON)
            .body(body)
            .exchange()
            .expectStatus().isOk()
    }

    private fun sell(walletId: UUID, holdingId: UUID) {
        restTestClient.post()
            .uri("/private/v1/wallets/$walletId/stock-holdings/$holdingId/withdrawals")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"resultDate":"2024-06-01","quantity":100,"unitPrice":11.00}""")
            .exchange()
            .expectStatus().isCreated()
    }

    private fun priceOf(walletId: UUID, holdingId: UUID): BigDecimal? = restTestClient.get()
        .uri("/private/v1/wallets/$walletId/stock-holdings/$holdingId")
        .exchange()
        .returnResult<StockHoldingResponse>()
        .responseBody!!
        .currentPrice

    companion object {
        private const val DELAY_MILLISECONDS = 1500
        private val wireMockServer = WireMockServer(wireMockConfig().dynamicPort())

        @JvmStatic
        @DynamicPropertySource
        fun properties(registry: DynamicPropertyRegistry) {
            wireMockServer.start()
            registry.add("investlog.brapi.base-url") { "http://localhost:${wireMockServer.port()}" }
            registry.add("investlog.brapi.token") { "test-token" }
        }
    }
}
