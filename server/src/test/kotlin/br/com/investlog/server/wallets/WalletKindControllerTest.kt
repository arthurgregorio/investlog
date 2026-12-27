package br.com.investlog.server.wallets

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.typelists.rest.payloads.TypeResponse
import br.com.investlog.server.wallets.rest.payloads.WalletResponse
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class WalletKindControllerTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    lateinit var typeId: UUID
    lateinit var walletIds: Map<String, UUID>

    @BeforeAll
    fun setup() {
        typeId = restTestClient.post()
            .uri("/private/v1/holding-types")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Tipo Geral","kinds":["STOCKS","CRYPTO","FUNDS"]}""")
            .exchange()
            .returnResult<TypeResponse>()
            .responseBody!!
            .id
        walletIds = listOf("stocks", "crypto", "funds").associateWith { kind -> createWallet(kind) }
    }

    @Test
    fun `a stock holding is refused in a wallet of another kind`() {
        assertRefusedIn(
            listOf("crypto", "funds"),
            "stock-holdings",
            """{"typeId":"$typeId","ticker":"PETR4","lot":{"lotDate":"2024-01-10","quantity":1,"price":10}}""",
        )
    }

    @Test
    fun `a crypto holding is refused in a wallet of another kind`() {
        assertRefusedIn(
            listOf("stocks", "funds"),
            "crypto-holdings",
            """{"typeId":"$typeId","ticker":"BTC","lot":{"lotDate":"2024-01-10","quantity":1,"price":10}}""",
        )
    }

    @Test
    fun `a fund holding is refused in a wallet of another kind`() {
        assertRefusedIn(
            listOf("stocks", "crypto"),
            "fund-holdings",
            """{"typeId":"$typeId","name":"Fundo","currentValue":10,"contribution":{"contributionDate":"2024-01-10","amount":10}}""",
        )
    }

    private fun assertRefusedIn(kinds: List<String>, holdingPath: String, body: String) {
        kinds.forEach { kind ->
            val walletId = walletIds.getValue(kind)
            val problem = restTestClient.post()
                .uri("/private/v1/wallets/$walletId/$holdingPath")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .exchange()
                .expectStatus().isBadRequest()
                .returnResult<Map<String, Any?>>()
                .responseBody!!

            assertEquals("Esta carteira não aceita esse tipo de investimento", problem["detail"])
            assertEquals(0, wallet(walletId).holdingCount)
        }
    }

    private fun createWallet(kind: String): UUID = restTestClient.post()
        .uri("/private/v1/wallets")
        .contentType(MediaType.APPLICATION_JSON)
        .body("""{"name":"Tipo $kind","kind":"$kind","currency":"BRL"}""")
        .exchange()
        .returnResult<WalletResponse>()
        .responseBody!!
        .id

    private fun wallet(walletId: UUID): WalletResponse = restTestClient.get()
        .uri("/private/v1/wallets/$walletId")
        .exchange()
        .expectStatus().isOk()
        .returnResult<WalletResponse>()
        .responseBody!!
}
