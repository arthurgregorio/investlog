package br.com.investlog.server.cryptopricesync

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.classpathResource
import br.com.investlog.server.cryptoHolding
import br.com.investlog.server.cryptoholdings.rest.payloads.CryptoHoldingResponse
import br.com.investlog.server.postCryptoHolding
import br.com.investlog.server.registerApproveAndLogin
import br.com.investlog.server.wallets.rest.payloads.WalletResponse
import com.github.tomakehurst.wiremock.WireMockServer
import com.github.tomakehurst.wiremock.client.WireMock.equalTo
import com.github.tomakehurst.wiremock.client.WireMock.get
import com.github.tomakehurst.wiremock.client.WireMock.okJson
import com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo
import com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Order
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import java.math.BigDecimal
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CryptoPriceSyncControllerTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    lateinit var walletId: UUID

    @BeforeAll
    fun setup() {
        walletId = restTestClient.post()
            .uri("/private/v1/wallets")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Force Sync Wallet","kind":"crypto","currency":"BRL"}""")
            .exchange()
            .returnResult<WalletResponse>()
            .responseBody!!
            .id

        wireMockServer.stubFor(
            get(urlPathEqualTo("/coins/markets"))
                .withQueryParam("vs_currency", equalTo("usd"))
                .withQueryParam("symbols", equalTo("btc"))
                .withQueryParam("order", equalTo("market_cap_desc"))
                .willReturn(okJson(classpathResource("coingecko/markets-btc-response.json")))
        )
        wireMockServer.stubFor(
            get(urlPathEqualTo("/simple/price"))
                .withQueryParam("ids", equalTo("bitcoin"))
                .withQueryParam("vs_currencies", equalTo("brl"))
                .willReturn(okJson(classpathResource("coingecko/simple-price-response.json")))
        )
    }

    @AfterAll
    fun tearDown() {
        wireMockServer.stop()
    }

    private fun createHolding(ticker: String, currentPrice: BigDecimal): CryptoHoldingResponse =
        postCryptoHolding(walletId, ticker, "2024-01-15", "1", "$currentPrice", currentPrice = "$currentPrice", name = ticker)

    private fun fetchHolding(holdingId: UUID): CryptoHoldingResponse = cryptoHolding(walletId, holdingId)

    @Test
    @Order(1)
    fun `admin forces a sync run even when the toggle is disabled`() {
        restTestClient.patch()
            .uri("/private/v1/configurations/crypto_price_sync_enabled")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"value":"false"}""")
            .exchange()
            .expectStatus().isOk()

        val holding = createHolding("BTC", BigDecimal("300000.00"))

        restTestClient.post()
            .uri("/private/v1/crypto-price-sync")
            .exchange()
            .expectStatus().isNoContent()

        assertEquals(BigDecimal("329117"), fetchHolding(holding.id).currentPrice)
    }

    @Test
    @Order(2)
    fun `a non-admin is forbidden from forcing a sync run`() {
        val cookie = registerApproveAndLogin("crypto-force-sync-writer@example.com", "Senha123")

        restTestClient.post()
            .uri("/private/v1/crypto-price-sync")
            .header("Cookie", cookie)
            .exchange()
            .expectStatus().isEqualTo(403)
    }

    companion object {
        private val wireMockServer = WireMockServer(wireMockConfig().dynamicPort())

        @JvmStatic
        @DynamicPropertySource
        fun properties(registry: DynamicPropertyRegistry) {
            wireMockServer.start()
            registry.add("investlog.coingecko.base-url") { "http://localhost:${wireMockServer.port()}" }
        }
    }
}
