package br.com.investlog.server.currencyrates

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.currencyrates.rest.payloads.CurrencyRateResponse
import br.com.investlog.server.registerApproveAndLogin
import org.junit.jupiter.api.Order
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import java.math.BigDecimal
import kotlin.collections.get
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CurrencyRateControllerTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    @Test
    @Order(1)
    fun `returns the seeded currency rates ordered by currency code`() {
        restTestClient.get()
            .uri("/private/v1/currency-rates")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.page.totalElements").isEqualTo(2)
            .jsonPath("$.content[0].currencyCode").isEqualTo("BRL")
            .jsonPath("$.content[1].currencyCode").isEqualTo("USD")
    }

    @Test
    @Order(2)
    fun `updates an existing rate`() {

        val response = restTestClient.put()
            .uri("/private/v1/currency-rates/USD")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"rate":5.50}""")
            .exchange()
            .expectStatus().isOk()
            .returnResult<CurrencyRateResponse>()
            .responseBody

        assertEquals(0, response?.rate?.compareTo(BigDecimal("5.50")))
    }

    @Test
    @Order(3)
    fun `refuses a rate for the base currency with 400 and keeps it at 1`() {
        restTestClient.put()
            .uri("/private/v1/currency-rates/BRL")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"rate":5.60}""")
            .exchange()
            .expectStatus().isBadRequest()
            .expectBody()
            .jsonPath("$.detail").isEqualTo("A moeda base não tem taxa de conversão.")

        val response = restTestClient.get()
            .uri("/private/v1/currency-rates")
            .exchange()
            .expectStatus().isOk()
            .returnResult<Map<String, Any?>>()
            .responseBody

        val content = response?.get("content") as List<*>
        val baseRate = content.map { it as Map<*, *> }.single { it["currencyCode"] == "BRL" }["rate"]
        assertEquals(0, BigDecimal(baseRate.toString()).compareTo(BigDecimal.ONE))
    }

    @Test
    @Order(5)
    fun `rejects a non-positive rate with 400`() {
        restTestClient.put()
            .uri("/private/v1/currency-rates/USD")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"rate":0}""")
            .exchange()
            .expectStatus().isBadRequest()
    }

    @Test
    @Order(6)
    fun `a non-admin approved user can read the shared currency rates`() {
        val cookie = registerApproveAndLogin("currency-rates-reader@example.com", "Senha123")

        val response = restTestClient.get()
            .uri("/private/v1/currency-rates")
            .header("Cookie", cookie)
            .exchange()
            .expectStatus().isOk()
            .returnResult<Map<String, Any?>>()
            .responseBody

        @Suppress("UNCHECKED_CAST")
        val content = response?.get("content") as List<Map<String, Any?>>
        assertTrue(content.any { it["currencyCode"] == "BRL" })
    }

    @Test
    @Order(7)
    fun `a non-admin is forbidden from updating a currency rate`() {
        val cookie = registerApproveAndLogin("currency-rates-writer@example.com", "Senha123")

        restTestClient.put()
            .uri("/private/v1/currency-rates/USD")
            .header("Cookie", cookie)
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"rate":1}""")
            .exchange()
            .expectStatus().isEqualTo(403)
    }
}
