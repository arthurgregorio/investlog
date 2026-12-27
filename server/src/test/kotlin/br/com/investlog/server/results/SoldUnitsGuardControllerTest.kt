package br.com.investlog.server.results

import br.com.investlog.server.quantityOf
import br.com.investlog.server.status
import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.assertAmount
import br.com.investlog.server.create
import br.com.investlog.server.createHoldingType
import br.com.investlog.server.createWallet
import br.com.investlog.server.exchange
import br.com.investlog.server.jooq.finances.tables.references.HOLDINGS_OVERVIEW
import br.com.investlog.server.ledger
import org.jooq.DSLContext
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpMethod
import org.springframework.test.web.servlet.client.returnResult
import java.math.BigDecimal
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SoldUnitsGuardControllerTest : BaseIntegrationTest() {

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

    private fun created(uri: String, body: String): UUID =
        UUID.fromString(create<Map<String, Any?>>(uri, body)["id"] as String)

    private fun contributionIdsOf(walletId: UUID): List<Any?> =
        ledger(walletId).filter { row -> row["type"] == "CONTRIBUTION" }.map { row -> row["id"] }

    private fun costBasisOf(holdingId: UUID): BigDecimal =
        dsl.select(HOLDINGS_OVERVIEW.COST_BASIS)
            .from(HOLDINGS_OVERVIEW)
            .where(HOLDINGS_OVERVIEW.EXTERNAL_ID.eq(holdingId))
            .fetchSingle(HOLDINGS_OVERVIEW.COST_BASIS)!!

    private companion object {
        private const val REFUSAL_FOR_LOTS =
            "A quantidade das compras não pode ficar abaixo da quantidade já vendida ou resgatada. Desfaça o resgate antes."
        private const val REFUSAL_FOR_FUNDS =
            "Os aportes não podem ficar abaixo do custo já resgatado do fundo. Desfaça o resgate antes."
    }
}
