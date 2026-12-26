package br.com.investlog.server.cryptopricesync

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.config.core.CachingConfiguration
import br.com.investlog.server.configurations.services.ConfigurationService
import br.com.investlog.server.cryptopricesync.repositories.CryptoPriceSyncRepository
import br.com.investlog.server.cryptopricesync.scheduler.CryptoPriceSyncScheduler
import br.com.investlog.server.cryptopricesync.services.CoinGeckoSymbolResolver
import br.com.investlog.server.cryptopricesync.services.CryptoPriceSyncService
import br.com.investlog.server.shared.http.coingecko.CoinGeckoClient
import br.com.investlog.server.shared.http.coingecko.CoinGeckoMarketEntry
import br.com.investlog.server.wallets.rest.payloads.WalletResponse
import com.github.tomakehurst.wiremock.WireMockServer
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder
import com.github.tomakehurst.wiremock.client.WireMock.aResponse
import com.github.tomakehurst.wiremock.client.WireMock.get
import com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor
import com.github.tomakehurst.wiremock.client.WireMock.okJson
import com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo
import com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.cache.CacheManager
import org.springframework.http.MediaType
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import org.springframework.transaction.support.TransactionTemplate
import java.math.BigDecimal
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@ExtendWith(OutputCaptureExtension::class)
class CryptoPriceSyncSchedulerTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    @Autowired
    lateinit var cryptoPriceSyncScheduler: CryptoPriceSyncScheduler

    @Autowired
    lateinit var configurationService: ConfigurationService

    @Autowired
    lateinit var cryptoPriceSyncRepository: CryptoPriceSyncRepository

    @Autowired
    lateinit var transactionTemplate: TransactionTemplate

    @Autowired
    lateinit var cacheManager: CacheManager

    lateinit var walletId: UUID

    @BeforeAll
    fun setup() {
        walletId = restTestClient.post()
            .uri("/private/v1/wallets")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Scheduler Guard Wallet","kind":"crypto","currency":"BRL"}""")
            .exchange()
            .returnResult<WalletResponse>()
            .responseBody!!
            .id

        restTestClient.post()
            .uri("/private/v1/wallets/$walletId/crypto-holdings")
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {
                  "ticker":"GUARD",
                  "name":"GUARD",
                  "currentPrice":10.00,
                  "lot":{"lotDate":"2024-01-15","quantity":1,"price":10.00}
                }
                """.trimIndent()
            )
            .exchange()
            .expectStatus().isCreated()
    }

    @BeforeEach
    fun resetWireMock() {
        wireMockServer.resetAll()
        cacheManager.getCache(CachingConfiguration.CRYPTO_TICKER_RESOLUTION_CACHE)!!.clear()
    }

    @AfterAll
    fun tearDown() {
        wireMockServer.stop()
    }

    private fun setSyncEnabled(enabled: Boolean) {
        restTestClient.patch()
            .uri("/private/v1/configurations/crypto_price_sync_enabled")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"value":"$enabled"}""")
            .exchange()
            .expectStatus().isOk()
    }

    private fun currentPrice(): BigDecimal = restTestClient.get()
        .uri("/private/v1/wallets/$walletId/crypto-holdings")
        .exchange()
        .expectStatus().isOk()
        .returnResult<Map<String, Any?>>()
        .responseBody!!
        .let { page -> (page["content"] as List<*>).map { holding -> holding as Map<*, *> }.single()["currentPrice"] }
        .let { price -> BigDecimal(price.toString()) }

    @Test
    fun `scheduler skips the sync run when crypto_price_sync_enabled is false`() {
        setSyncEnabled(false)

        cryptoPriceSyncScheduler.syncPrices()

        wireMockServer.verify(0, getRequestedFor(urlPathEqualTo("/coins/markets")))
        wireMockServer.verify(0, getRequestedFor(urlPathEqualTo("/simple/price")))
    }

    @Test
    fun `scheduler runs the sync and writes the quoted price when crypto_price_sync_enabled is true`(output: CapturedOutput) {
        setSyncEnabled(true)
        wireMockServer.stubFor(
            get(urlPathEqualTo("/coins/markets"))
                .willReturn(okJson("""[{"id":"guard-coin","symbol":"guard"}]"""))
        )
        wireMockServer.stubFor(
            get(urlPathEqualTo("/simple/price"))
                .willReturn(okJson("""{"guard-coin":{"brl":12.34}}"""))
        )

        cryptoPriceSyncScheduler.syncPrices()

        wireMockServer.verify(1, getRequestedFor(urlPathEqualTo("/coins/markets")))
        wireMockServer.verify(1, getRequestedFor(urlPathEqualTo("/simple/price")))
        assertEquals(0, BigDecimal("12.34").compareTo(currentPrice()))
        assertTrue("Crypto price sync run completed" in output.out)
    }

    @Test
    fun `a service that throws does not propagate out of syncPrices and leaves the price untouched`(output: CapturedOutput) {
        setSyncEnabled(true)
        val priceBefore = currentPrice()
        val failingClient = object : CoinGeckoClient {
            override fun getMarkets(vsCurrency: String, symbols: String, order: String): List<CoinGeckoMarketEntry> =
                throw IllegalStateException("coingecko client exploded")

            override fun getPrices(ids: String, vsCurrencies: String): Map<String, Map<String, BigDecimal>> =
                throw IllegalStateException("coingecko client exploded")
        }
        val scheduler = CryptoPriceSyncScheduler(
            CryptoPriceSyncService(failingClient, CoinGeckoSymbolResolver(failingClient), cryptoPriceSyncRepository, transactionTemplate),
            configurationService,
        )

        scheduler.syncPrices()

        assertEquals(0, priceBefore.compareTo(currentPrice()))
        assertTrue("Crypto price sync run failed" in output.out)
        assertFalse("Crypto price sync run completed" in output.out)
    }

    @Test
    fun `a run whose ticker request gets a server error is reported as failed once`(output: CapturedOutput) {
        assertReportedAsFailedOnce(output, markets = aResponse().withStatus(500), prices = okJson(GUARD_PRICE))
    }

    @Test
    fun `a run whose ticker request times out is reported as failed once`(output: CapturedOutput) {
        assertReportedAsFailedOnce(output, markets = okJson(GUARD_MARKET).withFixedDelay(DELAY_MILLISECONDS), prices = okJson(GUARD_PRICE))
    }

    @Test
    fun `a run whose price request gets a server error is reported as failed once`(output: CapturedOutput) {
        assertReportedAsFailedOnce(output, markets = okJson(GUARD_MARKET), prices = aResponse().withStatus(500))
    }

    @Test
    fun `a run whose price request times out is reported as failed once`(output: CapturedOutput) {
        assertReportedAsFailedOnce(output, markets = okJson(GUARD_MARKET), prices = okJson(GUARD_PRICE).withFixedDelay(DELAY_MILLISECONDS))
    }

    private fun assertReportedAsFailedOnce(
        output: CapturedOutput,
        markets: ResponseDefinitionBuilder,
        prices: ResponseDefinitionBuilder,
    ) {
        setSyncEnabled(true)
        val priceBefore = currentPrice()
        wireMockServer.stubFor(get(urlPathEqualTo("/coins/markets")).willReturn(markets))
        wireMockServer.stubFor(get(urlPathEqualTo("/simple/price")).willReturn(prices))

        cryptoPriceSyncScheduler.syncPrices()

        assertEquals(0, priceBefore.compareTo(currentPrice()))
        assertEquals(1, output.out.split("Crypto price sync run failed").size - 1)
        assertFalse("Crypto price sync run completed" in output.out)
        assertFalse("Crypto price sync completed" in output.out)
    }

    companion object {
        private const val DELAY_MILLISECONDS = 1500
        private const val GUARD_MARKET = """[{"id":"guard-coin","symbol":"guard"}]"""
        private const val GUARD_PRICE = """{"guard-coin":{"brl":99.99}}"""
        private val wireMockServer = WireMockServer(wireMockConfig().dynamicPort())

        @JvmStatic
        @DynamicPropertySource
        fun properties(registry: DynamicPropertyRegistry) {
            wireMockServer.start()
            registry.add("investlog.coingecko.base-url") { "http://localhost:${wireMockServer.port()}" }
            registry.add("investlog.coingecko.read-timeout") { "500ms" }
        }
    }
}
