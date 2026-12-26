package br.com.investlog.server.results

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.jooq.finances.tables.references.HOLDINGS_OVERVIEW
import br.com.investlog.server.typelists.rest.payloads.TypeResponse
import br.com.investlog.server.wallets.rest.payloads.WalletResponse
import org.jooq.DSLContext
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import java.math.BigDecimal
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SoldUnitsGuardControllerTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    @Autowired
    lateinit var dsl: DSLContext

    lateinit var stockTypeId: UUID
    lateinit var cryptoTypeId: UUID
    lateinit var fundTypeId: UUID

    @BeforeAll
    fun setup() {
        stockTypeId = createHoldingType("Vendido Ação", "STOCKS")
        cryptoTypeId = createHoldingType("Vendido Cripto", "CRYPTO")
        fundTypeId = createHoldingType("Vendido Fundo", "FUNDS")
    }

    @Test
    fun `deleting a stock lot that was sold is refused and one that was not is allowed`() {
        assertSoldLotIsKept("stocks", "stock-holdings", stockTypeId, "PETR4")
    }

    @Test
    fun `deleting a crypto lot that was sold is refused and one that was not is allowed`() {
        assertSoldLotIsKept("crypto", "crypto-holdings", cryptoTypeId, "BTC")
    }

    @Test
    fun `a fund contribution cannot be deleted or reduced below the cost already withdrawn`() {
        val walletId = createWallet("Vendido Fundo", "funds")
        val base = "/private/v1/wallets/$walletId/fund-holdings"
        val holdingId = created(
            base,
            """{"typeId":"$fundTypeId","name":"Fundo Vendido","currentValue":100,"contribution":{"contributionDate":"2024-01-10","amount":100}}""",
        )
        assertEquals(201, status(HttpMethod.POST, "$base/$holdingId/withdrawals", """{"resultDate":"2024-03-01","amount":80}"""))
        val contributionId = contributionIdsOf(walletId).single()

        assertEquals(REFUSAL_FOR_FUNDS, refused(HttpMethod.DELETE, "$base/$holdingId/contributions/$contributionId"))
        assertEquals(
            REFUSAL_FOR_FUNDS,
            refused(
                HttpMethod.PATCH,
                "$base/$holdingId/contributions/$contributionId",
                """{"contributionDate":"2024-01-10","amount":79}""",
            ),
        )
        assertAmount("20", costBasisOf(holdingId))

        assertEquals(
            200,
            status(
                HttpMethod.PATCH,
                "$base/$holdingId/contributions/$contributionId",
                """{"contributionDate":"2024-01-11","amount":80}""",
            ),
        )
        val spareId = created("$base/$holdingId/contributions", """{"contributionDate":"2024-04-01","amount":30}""")
        assertEquals(204, status(HttpMethod.DELETE, "$base/$holdingId/contributions/$spareId"))
        assertAmount("0", costBasisOf(holdingId))
    }

    private fun assertSoldLotIsKept(kind: String, holdingPath: String, typeId: UUID, ticker: String) {
        val walletId = createWallet("Vendido $ticker", kind)
        val base = "/private/v1/wallets/$walletId/$holdingPath"
        val holdingId = created(
            base,
            """{"typeId":"$typeId","ticker":"$ticker","currentPrice":10,"lot":{"lotDate":"2024-01-10","quantity":10,"price":10}}""",
        )
        assertEquals(
            201,
            status(HttpMethod.POST, "$base/$holdingId/withdrawals", """{"resultDate":"2024-03-01","quantity":8,"unitPrice":10}"""),
        )
        val lotId = ledger(walletId).single { row -> row["type"] == "PURCHASE" }["id"]

        assertEquals(REFUSAL_FOR_LOTS, refused(HttpMethod.DELETE, "$base/$holdingId/lots/$lotId"))
        assertAmount("2", quantityOf(holdingId))
        assertAmount("20", costBasisOf(holdingId))

        val spareId = created("$base/$holdingId/lots", """{"lotDate":"2024-04-01","quantity":3,"price":10}""")
        assertEquals(204, status(HttpMethod.DELETE, "$base/$holdingId/lots/$spareId"))
        assertAmount("2", quantityOf(holdingId))
    }

    private fun refused(method: HttpMethod, uri: String, body: String? = null): String {
        val problem = exchange(method, uri, body)
            .expectStatus().isBadRequest()
            .returnResult<Map<String, Any?>>()
            .responseBody!!

        return problem["detail"] as String
    }

    private fun status(method: HttpMethod, uri: String, body: String? = null): Int =
        exchange(method, uri, body).returnResult<String>().status.value()

    private fun exchange(method: HttpMethod, uri: String, body: String?): RestTestClient.ResponseSpec {
        val request = restTestClient.method(method).uri(uri)

        return if (body == null) {
            request.exchange()
        } else {
            request.contentType(MediaType.APPLICATION_JSON).body(body).exchange()
        }
    }

    private fun created(uri: String, body: String): UUID {
        val response = exchange(HttpMethod.POST, uri, body)
            .expectStatus().isCreated()
            .returnResult<Map<String, Any?>>()
            .responseBody!!

        return UUID.fromString(response["id"] as String)
    }

    private fun createHoldingType(name: String, kind: String): UUID = restTestClient.post()
        .uri("/private/v1/holding-types")
        .contentType(MediaType.APPLICATION_JSON)
        .body("""{"name":"$name","kinds":["$kind"]}""")
        .exchange()
        .returnResult<TypeResponse>()
        .responseBody!!
        .id

    private fun createWallet(name: String, kind: String): UUID = restTestClient.post()
        .uri("/private/v1/wallets")
        .contentType(MediaType.APPLICATION_JSON)
        .body("""{"name":"$name","kind":"$kind","currency":"BRL"}""")
        .exchange()
        .returnResult<WalletResponse>()
        .responseBody!!
        .id

    private fun contributionIdsOf(walletId: UUID): List<Any?> =
        ledger(walletId).filter { row -> row["type"] == "CONTRIBUTION" }.map { row -> row["id"] }

    private fun ledger(walletId: UUID): List<Map<*, *>> {
        val body = restTestClient.get()
            .uri("/private/v1/wallets/$walletId/ledger?size=100")
            .exchange()
            .expectStatus().isOk()
            .returnResult<Map<String, Any?>>()
            .responseBody!!

        return (body["content"] as List<*>).map { row -> row as Map<*, *> }
    }

    private fun quantityOf(holdingId: UUID): BigDecimal =
        dsl.select(HOLDINGS_OVERVIEW.QUANTITY)
            .from(HOLDINGS_OVERVIEW)
            .where(HOLDINGS_OVERVIEW.EXTERNAL_ID.eq(holdingId))
            .fetchSingle(HOLDINGS_OVERVIEW.QUANTITY)!!

    private fun costBasisOf(holdingId: UUID): BigDecimal =
        dsl.select(HOLDINGS_OVERVIEW.COST_BASIS)
            .from(HOLDINGS_OVERVIEW)
            .where(HOLDINGS_OVERVIEW.EXTERNAL_ID.eq(holdingId))
            .fetchSingle(HOLDINGS_OVERVIEW.COST_BASIS)!!

    private fun assertAmount(expected: String, actual: BigDecimal) {
        assertEquals(0, BigDecimal(expected).compareTo(actual), "expected $expected but was $actual")
    }

    private companion object {
        private const val REFUSAL_FOR_LOTS =
            "A quantidade das compras não pode ficar abaixo da quantidade já vendida ou resgatada. Desfaça o resgate antes."
        private const val REFUSAL_FOR_FUNDS =
            "Os aportes não podem ficar abaixo do custo já resgatado do fundo. Desfaça o resgate antes."
    }
}
