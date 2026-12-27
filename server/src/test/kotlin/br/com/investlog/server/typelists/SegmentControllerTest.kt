package br.com.investlog.server.typelists

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.expectErrors
import br.com.investlog.server.get
import br.com.investlog.server.jooq.finances.tables.references.SEGMENTS
import br.com.investlog.server.postSegment
import br.com.investlog.server.registerApproveAndLogin
import br.com.investlog.server.typelists.rest.payloads.TypeResponse
import br.com.investlog.server.wallets.rest.payloads.WalletResponse
import org.junit.jupiter.api.BeforeEach
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import java.util.UUID
import kotlin.collections.get
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SegmentControllerTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    @BeforeEach
    fun removeEverySegment() {
        testDsl.truncate(SEGMENTS).cascade().execute()
    }

    @Test
    fun `returns no segments initially`() {
        restTestClient.get()
            .uri("/private/v1/segments")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.page.totalElements").isEqualTo(0)
            .jsonPath("$.page.size").isEqualTo(20)
            .jsonPath("$.content").isArray()
    }

    @Test
    fun `creates a segment`() {
        val response = restTestClient.post()
            .uri("/private/v1/segments")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Tecnologia"}""")
            .exchange()
            .expectStatus().isCreated()
            .returnResult<TypeResponse>()
            .responseBody

        assertEquals("Tecnologia", response?.name)
    }

    @Test
    fun `lists the created segment`() {
        postSegment("Tecnologia")

        restTestClient.get()
            .uri("/private/v1/segments")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.page.totalElements").isEqualTo(1)
            .jsonPath("$.content[0].name").isEqualTo("Tecnologia")
    }

    @Test
    fun `rejects a duplicate name with 409`() {
        postSegment("Tecnologia")

        restTestClient.post()
            .uri("/private/v1/segments")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Tecnologia"}""")
            .exchange()
            .expectStatus().isEqualTo(HttpStatus.CONFLICT)
    }

    @Test
    fun `rejects a blank name with 400`() {
        restTestClient.post()
            .uri("/private/v1/segments")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":""}""")
            .exchange()
            .expectStatus().isBadRequest()
            .expectErrors("name não pode estar em branco")
    }

    @Test
    fun `deletes the created segment`() {
        val createdId = postSegment("Tecnologia").id

        restTestClient.delete()
            .uri("/private/v1/segments/$createdId")
            .exchange()
            .expectStatus().isNoContent()

        val remaining = get<Map<String, Any?>>("/private/v1/segments?size=200")["content"] as List<*>
        assertFalse(remaining.any { segment -> (segment as Map<*, *>)["id"] == createdId.toString() })
    }

    @Test
    fun `returns 404 when deleting an unknown id`() {
        restTestClient.delete()
            .uri("/private/v1/segments/${UUID.randomUUID()}")
            .exchange()
            .expectStatus().isNotFound()
    }

    @Test
    fun `admin creates a global segment visible to any approved user`() {
        postSegment("Segmento Compartilhado")

        val cookie = registerApproveAndLogin("segments-reader@example.com", "Senha123")

        val listResponse = restTestClient.get()
            .uri("/private/v1/segments?size=200")
            .header("Cookie", cookie)
            .exchange()
            .expectStatus().isOk()
            .returnResult<Map<String, Any?>>()
            .responseBody

        @Suppress("UNCHECKED_CAST")
        val content = listResponse?.get("content") as List<Map<String, Any?>>
        assertTrue(content.any { it["name"] == "Segmento Compartilhado" })
    }

    @Test
    fun `a non-admin is forbidden from creating or deleting a segment`() {
        val sharedSegmentId = postSegment("Segmento Compartilhado").id
        val cookie = registerApproveAndLogin("segments-writer@example.com", "Senha123")

        restTestClient.post()
            .uri("/private/v1/segments")
            .header("Cookie", cookie)
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Tentativa Não Admin"}""")
            .exchange()
            .expectStatus().isEqualTo(403)

        restTestClient.delete()
            .uri("/private/v1/segments/$sharedSegmentId")
            .header("Cookie", cookie)
            .exchange()
            .expectStatus().isEqualTo(403)
    }

    @Test
    fun `renames a segment`() {
        val original = restTestClient.post()
            .uri("/private/v1/segments")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Segmento Para Renomear"}""")
            .exchange()
            .expectStatus().isCreated()
            .returnResult<TypeResponse>()
            .responseBody!!

        val renamed = restTestClient.put()
            .uri("/private/v1/segments/${original.id}")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Segmento Renomeado"}""")
            .exchange()
            .expectStatus().isOk()
            .returnResult<TypeResponse>()
            .responseBody!!

        assertEquals(original.id, renamed.id)
        assertEquals("Segmento Renomeado", renamed.name)
        assertEquals(0, renamed.usageCount)
    }

    @Test
    fun `returns 404 when renaming an unknown id`() {
        restTestClient.put()
            .uri("/private/v1/segments/${UUID.randomUUID()}")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Não Importa"}""")
            .exchange()
            .expectStatus().isNotFound()
    }

    @Test
    fun `a non-admin is forbidden from renaming a segment`() {
        val sharedSegmentId = postSegment("Segmento Compartilhado").id
        val cookie = registerApproveAndLogin("segments-renamer@example.com", "Senha123")

        restTestClient.put()
            .uri("/private/v1/segments/$sharedSegmentId")
            .header("Cookie", cookie)
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Tentativa Não Admin"}""")
            .exchange()
            .expectStatus().isEqualTo(403)
    }

    @Test
    fun `rejects deleting a segment that is in use`() {
        val inUseSegment = restTestClient.post()
            .uri("/private/v1/segments")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Segmento Em Uso"}""")
            .exchange()
            .expectStatus().isCreated()
            .returnResult<TypeResponse>()
            .responseBody!!

        val walletId = restTestClient.post()
            .uri("/private/v1/wallets")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Wallet Segmento Em Uso","kind":"stocks","currency":"BRL"}""")
            .exchange()
            .expectStatus().isCreated()
            .returnResult<WalletResponse>()
            .responseBody!!
            .id

        restTestClient.post()
            .uri("/private/v1/wallets/$walletId/stock-holdings")
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {
                  "typeId":"${firstTypeId("STOCKS")}",
                  "segmentId":"${inUseSegment.id}",
                  "ticker":"TESTE4",
                  "name":"Teste",
                  "currentPrice":10.00,
                  "lot":{"lotDate":"2024-01-15","quantity":10,"price":10.00}
                }
                """.trimIndent()
            )
            .exchange()
            .expectStatus().isCreated()

        val fundWalletId = restTestClient.post()
            .uri("/private/v1/wallets")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Wallet Fundo Segmento Em Uso","kind":"funds","currency":"BRL"}""")
            .exchange()
            .expectStatus().isCreated()
            .returnResult<WalletResponse>()
            .responseBody!!
            .id

        restTestClient.post()
            .uri("/private/v1/wallets/$fundWalletId/fund-holdings")
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {
                  "typeId":"${firstTypeId("FUNDS")}",
                  "segmentId":"${inUseSegment.id}",
                  "name":"Fundo Segmentado",
                  "contribution":{"contributionDate":"2024-01-15","amount":100.00}
                }
                """.trimIndent()
            )
            .exchange()
            .expectStatus().isCreated()

        val listResponse = restTestClient.get()
            .uri("/private/v1/segments?size=200")
            .exchange()
            .expectStatus().isOk()
            .returnResult<Map<String, Any?>>()
            .responseBody

        @Suppress("UNCHECKED_CAST")
        val content = listResponse?.get("content") as List<Map<String, Any?>>
        assertEquals(2, content.single { it["id"] == inUseSegment.id.toString() }["usageCount"])

        restTestClient.delete()
            .uri("/private/v1/segments/${inUseSegment.id}")
            .exchange()
            .expectStatus().isEqualTo(HttpStatus.CONFLICT)
    }

    private fun firstTypeId(kind: String): String {
        val listResponse = restTestClient.get()
            .uri("/private/v1/holding-types?kind=$kind")
            .exchange()
            .expectStatus().isOk()
            .returnResult<Map<String, Any?>>()
            .responseBody

        @Suppress("UNCHECKED_CAST")
        val content = listResponse?.get("content") as List<Map<String, Any?>>
        return content.first()["id"] as String
    }
}
