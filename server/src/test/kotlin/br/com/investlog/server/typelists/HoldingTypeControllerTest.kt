package br.com.investlog.server.typelists

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.create
import br.com.investlog.server.createWallet
import br.com.investlog.server.expectErrors
import br.com.investlog.server.postStockHolding
import br.com.investlog.server.registerApproveAndLogin
import br.com.investlog.server.typelists.rest.payloads.HoldingTypeResponse
import br.com.investlog.server.wallets.rest.payloads.WalletKind
import org.junit.jupiter.api.Nested
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HoldingTypeControllerTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    @Nested
    inner class OnTheSeededTypes {

        @Test
        fun `lists the stock and fund types carried over plus the seeded crypto type`() {
            restTestClient.get()
                .uri("/private/v1/holding-types")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.page.totalElements").isEqualTo(7)
                .jsonPath("$.page.size").isEqualTo(20)

            restTestClient.get()
                .uri("/private/v1/holding-types?kind=CRYPTO")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.page.totalElements").isEqualTo(1)
                .jsonPath("$.content[0].name").isEqualTo("Cripto")
                .jsonPath("$.content[0].kinds[0]").isEqualTo("CRYPTO")
        }

        @Test
        fun `filters by kind`() {
            val funds = listContent("/private/v1/holding-types?kind=FUNDS&size=200")

            assertEquals(3, funds.size)
            assertTrue(funds.all { holdingType -> holdingType["kinds"] == listOf("FUNDS") })
        }
    }

    @Test
    fun `creates a type for several kinds and returns them in kind order`() {
        val response = createHoldingType("Ações Globais", """["FUNDS","STOCKS"]""")

        assertEquals("Ações Globais", response.name)
        assertEquals(listOf(WalletKind.STOCKS, WalletKind.FUNDS), response.kinds)
        assertEquals(0, response.usageCount)
        val multiKindTypeId = response.id

        val stocks = listContent("/private/v1/holding-types?kind=STOCKS&size=200")
        val funds = listContent("/private/v1/holding-types?kind=FUNDS&size=200")
        val crypto = listContent("/private/v1/holding-types?kind=CRYPTO&size=200")
        assertTrue(stocks.any { holdingType -> holdingType["id"] == multiKindTypeId.toString() })
        assertTrue(funds.any { holdingType -> holdingType["id"] == multiKindTypeId.toString() })
        assertTrue(crypto.none { holdingType -> holdingType["id"] == multiKindTypeId.toString() })
    }

    @Test
    fun `rejects a type without kinds with 400`() {
        val target = createHoldingType("Tipo Sem Espécies", """["STOCKS"]""")

        restTestClient.post()
            .uri("/private/v1/holding-types")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Sem Tipos","kinds":[]}""")
            .exchange()
            .expectStatus().isBadRequest()
            .expectErrors("kinds deve ter ao menos um tipo de carteira")

        restTestClient.post()
            .uri("/private/v1/holding-types")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Sem Tipos"}""")
            .exchange()
            .expectStatus().isBadRequest()
            .expectErrors("kinds deve ter ao menos um tipo de carteira")

        restTestClient.put()
            .uri("/private/v1/holding-types/${target.id}")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Tipo Sem Espécies","kinds":[]}""")
            .exchange()
            .expectStatus().isBadRequest()
            .expectErrors("kinds deve ter ao menos um tipo de carteira")
    }

    @Test
    fun `rejects a blank name with 400`() {
        restTestClient.post()
            .uri("/private/v1/holding-types")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"","kinds":["STOCKS"]}""")
            .exchange()
            .expectStatus().isBadRequest()
            .expectErrors("name não pode estar em branco")
    }

    @Test
    fun `rejects a duplicate name with 409`() {
        createHoldingType("Tipo Duplicado", """["FUNDS","STOCKS"]""")

        restTestClient.post()
            .uri("/private/v1/holding-types")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Tipo Duplicado","kinds":["CRYPTO"]}""")
            .exchange()
            .expectStatus().isEqualTo(HttpStatus.CONFLICT)
    }

    @Test
    fun `renames a type and changes its kinds`() {
        val original = createHoldingType("Tipo Para Renomear", """["STOCKS"]""")

        val renamed = restTestClient.put()
            .uri("/private/v1/holding-types/${original.id}")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Tipo Renomeado","kinds":["CRYPTO","FUNDS"]}""")
            .exchange()
            .expectStatus().isOk()
            .returnResult<HoldingTypeResponse>()
            .responseBody!!

        assertEquals(original.id, renamed.id)
        assertEquals("Tipo Renomeado", renamed.name)
        assertEquals(listOf(WalletKind.CRYPTO, WalletKind.FUNDS), renamed.kinds)
    }

    @Test
    fun `returns 404 when renaming or deleting an unknown id`() {
        restTestClient.put()
            .uri("/private/v1/holding-types/${UUID.randomUUID()}")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Não Importa","kinds":["STOCKS"]}""")
            .exchange()
            .expectStatus().isNotFound()

        restTestClient.delete()
            .uri("/private/v1/holding-types/${UUID.randomUUID()}")
            .exchange()
            .expectStatus().isNotFound()
    }

    @Test
    fun `removing a kind still used by a holding is rejected with 409 while an unused kind can go`() {
        val multiKindTypeId = createHoldingType("Tipo Em Uso Parcial", """["FUNDS","STOCKS"]""").id
        val walletId = createWallet("Wallet Tipo Multi", "stocks")
        createStockHolding(walletId, multiKindTypeId, "MULT3")

        val listed = listContent("/private/v1/holding-types?size=200")
            .single { holdingType -> holdingType["id"] == multiKindTypeId.toString() }
        assertEquals(1, listed["usageCount"])

        restTestClient.put()
            .uri("/private/v1/holding-types/$multiKindTypeId")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Tipo Em Uso Parcial","kinds":["FUNDS"]}""")
            .exchange()
            .expectStatus().isEqualTo(HttpStatus.CONFLICT)

        val narrowed = restTestClient.put()
            .uri("/private/v1/holding-types/$multiKindTypeId")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Tipo Em Uso Parcial","kinds":["STOCKS"]}""")
            .exchange()
            .expectStatus().isOk()
            .returnResult<HoldingTypeResponse>()
            .responseBody!!

        assertEquals(listOf(WalletKind.STOCKS), narrowed.kinds)
        assertEquals(1, narrowed.usageCount)
    }

    @Test
    fun `rejects deleting a type that is in use`() {
        val usedTypeId = createHoldingType("Tipo Em Uso", """["STOCKS"]""").id
        createStockHolding(createWallet("Wallet Tipo Em Uso", "stocks"), usedTypeId, "USED3")

        restTestClient.delete()
            .uri("/private/v1/holding-types/$usedTypeId")
            .exchange()
            .expectStatus().isEqualTo(HttpStatus.CONFLICT)
    }

    @Test
    fun `deletes an unused type`() {
        val unused = createHoldingType("Tipo Descartável", """["CRYPTO"]""")

        restTestClient.delete()
            .uri("/private/v1/holding-types/${unused.id}")
            .exchange()
            .expectStatus().isNoContent()

        assertTrue(listContent("/private/v1/holding-types?size=200").none { holdingType -> holdingType["id"] == unused.id.toString() })
    }

    @Test
    fun `a non-admin reads the global list but is forbidden from writing it`() {
        val protectedTypeId = createHoldingType("Tipo Protegido", """["STOCKS"]""").id
        val cookie = registerApproveAndLogin("holding-types-reader@example.com", "Senha123")

        restTestClient.get()
            .uri("/private/v1/holding-types?kind=STOCKS")
            .header("Cookie", cookie)
            .exchange()
            .expectStatus().isOk()

        restTestClient.post()
            .uri("/private/v1/holding-types")
            .header("Cookie", cookie)
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Tentativa Não Admin","kinds":["STOCKS"]}""")
            .exchange()
            .expectStatus().isEqualTo(403)

        restTestClient.put()
            .uri("/private/v1/holding-types/$protectedTypeId")
            .header("Cookie", cookie)
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Tentativa Não Admin","kinds":["STOCKS"]}""")
            .exchange()
            .expectStatus().isEqualTo(403)

        restTestClient.delete()
            .uri("/private/v1/holding-types/$protectedTypeId")
            .header("Cookie", cookie)
            .exchange()
            .expectStatus().isEqualTo(403)
    }

    private fun createHoldingType(name: String, kinds: String): HoldingTypeResponse =
        create("/private/v1/holding-types", """{"name":"$name","kinds":$kinds}""")

    private fun createStockHolding(walletId: UUID, typeId: UUID, ticker: String) {
        postStockHolding(walletId, typeId, ticker, "2024-01-15", "10", "10.00", currentPrice = "10.00")
    }

    private fun listContent(uri: String): List<Map<String, Any?>> {
        val listResponse = restTestClient.get()
            .uri(uri)
            .exchange()
            .expectStatus().isOk()
            .returnResult<Map<String, Any?>>()
            .responseBody

        @Suppress("UNCHECKED_CAST")
        return listResponse?.get("content") as List<Map<String, Any?>>
    }
}
