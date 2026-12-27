package br.com.investlog.server.wallets

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.assertAmount
import br.com.investlog.server.create
import br.com.investlog.server.expectDetail
import br.com.investlog.server.jooq.finances.tables.references.WALLETS
import br.com.investlog.server.typelists.rest.payloads.TypeResponse
import br.com.investlog.server.wallets.rest.payloads.WalletKind
import br.com.investlog.server.wallet
import br.com.investlog.server.wallets.rest.payloads.WalletResponse
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class WalletControllerTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    private fun createWallet(
        name: String = "My Stocks",
        kind: WalletKind = WalletKind.STOCKS,
        currency: String = "BRL"
    ): WalletResponse = create("/private/v1/wallets", """{"name":"$name","kind":"$kind","currency":"$currency"}""")

    @Test
    fun `creates a wallet and returns 201`() {

        val wallet = createWallet()

        assertNotNull(wallet.id)
        assertEquals("My Stocks", wallet.name)
        assertEquals("STOCKS", wallet.kind.text)
        assertEquals("BRL", wallet.currency)
        assertEquals(0, wallet.holdingCount)
    }

    @Test
    fun `lists wallets`() {
        testDsl.truncate(WALLETS).cascade().execute()
        createWallet()

        restTestClient.get()
            .uri("/private/v1/wallets")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.page.totalElements").isEqualTo(1)
            .jsonPath("$.content[0].name").isEqualTo("My Stocks")
    }

    @Test
    fun `renames a wallet`() {

        val wallet = createWallet(name = "Old Name", currency = "USD")

        restTestClient.patch()
            .uri("/private/v1/wallets/${wallet.id}")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"New Name"}""")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.name").isEqualTo("New Name")
    }

    @Test
    fun `deletes a wallet`() {

        val wallet = createWallet("To Delete")

        restTestClient.delete()
            .uri("/private/v1/wallets/${wallet.id}")
            .exchange()
            .expectStatus().isNoContent()

        restTestClient.get()
            .uri("/private/v1/wallets/${wallet.id}/detail")
            .exchange()
            .expectStatus().isNotFound()
    }

    @Test
    fun `returns 400 when kind is missing`() {
        restTestClient.post()
            .uri("/private/v1/wallets")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"X","currency":"BRL"}""")
            .exchange()
            .expectStatus().isBadRequest()
            .expectDetail("Failed to read request")
    }

    @Test
    fun `wallet response includes currentValue and gain computed from its holdings`() {
        val wallet = createWallet("Wallet With Holdings", WalletKind.STOCKS, "BRL")

        val stockTypeId = restTestClient.post()
            .uri("/private/v1/holding-types")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Wallet Gain Test Type","kinds":["STOCKS"]}""")
            .exchange()
            .returnResult<TypeResponse>()
            .responseBody!!
            .id

        restTestClient.post()
            .uri("/private/v1/wallets/${wallet.id}/stock-holdings")
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """{"typeId":"$stockTypeId","ticker":"WGAIN3",
                   "currentPrice":60.00,
                   "lot":{"lotDate":"2025-01-01","quantity":10,"price":50.00}}"""
            )
            .exchange()
            .expectStatus().isCreated()

        val priced = wallet(wallet.id)

        assertAmount("500", priced.totalInvested)
        assertAmount("600", priced.currentValue)
        assertAmount("100", priced.gain)
    }

    @Test
    fun `the reads the client never calls are gone`() {
        val walletId = createWallet("Removed Reads").id

        listOf("", "/stock-holdings", "/crypto-holdings", "/fund-holdings", "/moves").forEach { path ->
            restTestClient.get()
                .uri("/private/v1/wallets/$walletId$path")
                .exchange()
                .expectStatus().isEqualTo(HttpStatus.METHOD_NOT_ALLOWED)
        }
    }

    @Test
    fun `rejects an oversized wallet currency on create`() {
        restTestClient.post()
            .uri("/private/v1/wallets")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"X","kind":"crypto","currency":"${"A".repeat(300)}"}""")
            .exchange()
            .expectStatus().isBadRequest()
            .expectDetail("Código de moeda inválido: use BRL ou USD")
    }

    @Test
    fun `rejects a wallet currency that is not a code of letters on create`() {
        listOf("US", "U\$D", "BR L", "BRL,USD", "12345").forEach { currency ->
            restTestClient.post()
                .uri("/private/v1/wallets")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""{"name":"X","kind":"crypto","currency":"$currency"}""")
                .exchange()
                .expectStatus().isBadRequest()
                .expectDetail("Código de moeda inválido: use BRL ou USD")
        }
    }

    @Test
    fun `refuses a currency without an exchange rate and says which ones work`() {
        listOf("\"EUR\"", "\"XYZ\"", "\"\"").forEach { currency ->
            restTestClient.post()
                .uri("/private/v1/wallets")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""{"name":"Sem cotação","kind":"STOCKS","currency":$currency}""")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.detail").isEqualTo("Código de moeda inválido: use BRL ou USD")
        }
    }

    @Test
    fun `returns 400 when the currency is missing or null`() {
        restTestClient.post()
            .uri("/private/v1/wallets")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"X","kind":"STOCKS"}""")
            .exchange()
            .expectStatus().isBadRequest()
            .expectDetail("Failed to read request")

        restTestClient.post()
            .uri("/private/v1/wallets")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"X","kind":"STOCKS","currency":null}""")
            .exchange()
            .expectStatus().isBadRequest()
            .expectDetail("Failed to read request")
    }

    @Test
    fun `stores a currency typed in lowercase as its code`() {
        assertEquals("USD", createWallet(name = "Minúsculas", currency = "usd").currency)
        assertEquals("BRL", createWallet(name = "Misturadas", currency = "bRl").currency)
    }
}
