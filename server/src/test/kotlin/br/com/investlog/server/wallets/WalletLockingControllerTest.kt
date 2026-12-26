package br.com.investlog.server.wallets

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.fundholdings.rest.payloads.FundHoldingResponse
import br.com.investlog.server.jooq.finances.tables.references.FUND_HOLDINGS
import br.com.investlog.server.jooq.finances.tables.references.HOLDINGS_OVERVIEW
import br.com.investlog.server.stockholdings.rest.payloads.StockHoldingResponse
import br.com.investlog.server.typelists.rest.payloads.TypeResponse
import br.com.investlog.server.wallets.rest.payloads.WalletResponse
import org.jooq.DSLContext
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import java.math.BigDecimal
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class WalletLockingControllerTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    @Autowired
    lateinit var dsl: DSLContext

    lateinit var stockTypeId: UUID
    lateinit var fundTypeId: UUID

    @BeforeAll
    fun setup() {
        stockTypeId = createHoldingType("Trava Ação", "STOCKS")
        fundTypeId = createHoldingType("Trava Fundo", "FUNDS")
        repeat(WARM_UP_ROUNDS) { inParallel(PARALLEL_REQUESTS) { get("/private/v1/wallets") } }
    }

    @Test
    fun `withdrawals sent together never sell more units than the holding has`() {
        val walletId = createWallet("Trava Resgate")
        val holdingId = createStockHolding(walletId, "PETR4", "10", "8")

        val statuses = inParallel(PARALLEL_REQUESTS) {
            post(
                "/private/v1/wallets/$walletId/stock-holdings/$holdingId/withdrawals",
                """{"resultDate":"2024-03-01","quantity":6,"unitPrice":8}""",
            )
        }

        assertEquals(listOf(201) + List(PARALLEL_REQUESTS - 1) { 400 }, statuses.sorted())
        assertAmount("4", quantityOf(holdingId))
    }

    @Test
    fun `reinvestments sent together never exit more units than the origin holding has`() {
        val walletId = createWallet("Trava Reinvestir")
        val originId = createStockHolding(walletId, "VALE3", "10", "8")
        val destinationId = createStockHolding(walletId, "ITUB4", "1", "10")

        val statuses = inParallel(PARALLEL_REQUESTS) {
            post(
                "/private/v1/reinvestments",
                """
                {
                  "sourceKind":"STOCKS","sourceHoldingId":"$originId",
                  "destinationKind":"STOCKS","destinationHoldingId":"$destinationId",
                  "reinvestmentDate":"2024-03-01","quantity":6,"unitPrice":8
                }
                """.trimIndent(),
            )
        }

        assertEquals(listOf(201) + List(PARALLEL_REQUESTS - 1) { 400 }, statuses.sorted())
        assertAmount("4", quantityOf(originId))
    }

    @Test
    fun `transfers sent together never spend the same cash twice`() {
        val originId = createWallet("Trava Origem")
        val destinationId = createWallet("Trava Destino")
        fundCash(originId, "BBAS3", "80")

        val statuses = inParallel(PARALLEL_REQUESTS) { transfer(originId, destinationId, "80") }

        assertEquals(listOf(201) + List(PARALLEL_REQUESTS - 1) { 400 }, statuses.sorted())
        assertAmount("0", cashOf(originId))
        assertAmount("80", cashOf(destinationId))
    }

    @Test
    fun `bank withdrawals sent together never take out the same cash twice`() {
        val walletId = createWallet("Trava Saque")
        fundCash(walletId, "WEGE3", "80")

        val statuses = inParallel(PARALLEL_REQUESTS) {
            post("/private/v1/wallets/$walletId/cash-withdrawals", """{"withdrawalDate":"2024-04-01","amount":80}""")
        }

        assertEquals(listOf(201) + List(PARALLEL_REQUESTS - 1) { 400 }, statuses.sorted())
        assertAmount("0", cashOf(walletId))
    }

    @Test
    fun `opposite transfers between the same two wallets sent together all finish`() {
        val firstId = createWallet("Trava Ida")
        val secondId = createWallet("Trava Volta")
        fundCash(firstId, "SUZB3", "1000")
        fundCash(secondId, "B3SA3", "1000")

        val statuses = (1..DEADLOCK_ROUNDS).flatMap {
            inParallel(PARALLEL_REQUESTS) { index ->
                if (index % 2 == 0) transfer(firstId, secondId, "1") else transfer(secondId, firstId, "1")
            }
        }

        assertEquals(List(DEADLOCK_ROUNDS * PARALLEL_REQUESTS) { 201 }, statuses)
        assertAmount("1000", cashOf(firstId))
        assertAmount("1000", cashOf(secondId))
    }

    @Test
    fun `undoing the same fund withdrawal twice at once gives the value back only once`() {
        val walletId = createWallet("Trava Fundo", "funds")
        val holdingId = createFundHolding(walletId, "Fundo Travado")
        assertEquals(
            201,
            post(
                "/private/v1/wallets/$walletId/fund-holdings/$holdingId/withdrawals",
                """{"resultDate":"2024-03-01","amount":40}""",
            ),
        )
        val resultId = ledger(walletId).first { row -> row["type"] == "WITHDRAWAL" }["id"]

        val statuses = inParallel(PARALLEL_REQUESTS) {
            delete("/private/v1/wallets/$walletId/fund-holdings/$holdingId/withdrawals/$resultId")
        }

        assertEquals(listOf(204) + List(PARALLEL_REQUESTS - 1) { 404 }, statuses.sorted())
        assertAmount(
            "100",
            dsl.select(FUND_HOLDINGS.CURRENT_VALUE)
                .from(FUND_HOLDINGS)
                .where(FUND_HOLDINGS.EXTERNAL_ID.eq(holdingId))
                .fetchSingle(FUND_HOLDINGS.CURRENT_VALUE)!!,
        )
    }

    private fun inParallel(count: Int, request: (Int) -> Int): List<Int> {
        val executor = Executors.newFixedThreadPool(count)
        val start = CountDownLatch(1)

        try {
            val statuses = (0 until count).map { index ->
                executor.submit<Int> {
                    start.await()
                    request(index)
                }
            }
            start.countDown()
            return statuses.map { status -> status.get(60, TimeUnit.SECONDS) }
        } finally {
            executor.shutdownNow()
        }
    }

    private fun post(uri: String, body: String): Int = restTestClient.post()
        .uri(uri)
        .contentType(MediaType.APPLICATION_JSON)
        .body(body)
        .exchange()
        .returnResult<String>()
        .status
        .value()

    private fun get(uri: String): Int = restTestClient.get()
        .uri(uri)
        .exchange()
        .returnResult<String>()
        .status
        .value()

    private fun delete(uri: String): Int = restTestClient.delete()
        .uri(uri)
        .exchange()
        .returnResult<String>()
        .status
        .value()

    private fun transfer(originId: UUID, destinationId: UUID, amount: String): Int = post(
        "/private/v1/wallets/$originId/cash-transfers",
        """{"destinationWalletId":"$destinationId","transferDate":"2024-03-02","amount":$amount}""",
    )

    private fun fundCash(walletId: UUID, ticker: String, amount: String) {
        val holdingId = createStockHolding(walletId, ticker, "1", "1")
        assertEquals(
            201,
            post(
                "/private/v1/wallets/$walletId/stock-holdings/$holdingId/withdrawals",
                """{"resultDate":"2024-03-01","quantity":1,"unitPrice":$amount}""",
            ),
        )
    }

    private fun createHoldingType(name: String, kind: String): UUID = restTestClient.post()
        .uri("/private/v1/holding-types")
        .contentType(MediaType.APPLICATION_JSON)
        .body("""{"name":"$name","kinds":["$kind"]}""")
        .exchange()
        .returnResult<TypeResponse>()
        .responseBody!!
        .id

    private fun createWallet(name: String, kind: String = "stocks"): UUID = restTestClient.post()
        .uri("/private/v1/wallets")
        .contentType(MediaType.APPLICATION_JSON)
        .body("""{"name":"$name","kind":"$kind","currency":"BRL"}""")
        .exchange()
        .returnResult<WalletResponse>()
        .responseBody!!
        .id

    private fun createStockHolding(walletId: UUID, ticker: String, quantity: String, price: String): UUID =
        restTestClient.post()
            .uri("/private/v1/wallets/$walletId/stock-holdings")
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {
                  "typeId":"$stockTypeId",
                  "ticker":"$ticker",
                  "currentPrice":10,
                  "lot":{"lotDate":"2024-01-10","quantity":$quantity,"price":$price}
                }
                """.trimIndent()
            )
            .exchange()
            .expectStatus().isCreated()
            .returnResult<StockHoldingResponse>()
            .responseBody!!
            .id

    private fun createFundHolding(walletId: UUID, name: String): UUID = restTestClient.post()
        .uri("/private/v1/wallets/$walletId/fund-holdings")
        .contentType(MediaType.APPLICATION_JSON)
        .body(
            """
            {
              "typeId":"$fundTypeId",
              "name":"$name",
              "currentValue":100,
              "contribution":{"contributionDate":"2024-01-10","amount":100}
            }
            """.trimIndent()
        )
        .exchange()
        .expectStatus().isCreated()
        .returnResult<FundHoldingResponse>()
        .responseBody!!
        .id

    private fun quantityOf(holdingId: UUID): BigDecimal =
        dsl.select(HOLDINGS_OVERVIEW.QUANTITY)
            .from(HOLDINGS_OVERVIEW)
            .where(HOLDINGS_OVERVIEW.EXTERNAL_ID.eq(holdingId))
            .fetchSingle(HOLDINGS_OVERVIEW.QUANTITY)!!

    private fun cashOf(walletId: UUID): BigDecimal = restTestClient.get()
        .uri("/private/v1/wallets/$walletId")
        .exchange()
        .expectStatus().isOk()
        .returnResult<WalletResponse>()
        .responseBody!!
        .cash

    private fun ledger(walletId: UUID): List<Map<*, *>> {
        val body = restTestClient.get()
            .uri("/private/v1/wallets/$walletId/ledger?size=100")
            .exchange()
            .expectStatus().isOk()
            .returnResult<Map<String, Any?>>()
            .responseBody!!

        return (body["content"] as List<*>).map { row -> row as Map<*, *> }
    }

    private fun assertAmount(expected: String, actual: BigDecimal) {
        assertEquals(0, BigDecimal(expected).compareTo(actual), "expected $expected but was $actual")
    }

    private companion object {
        private const val PARALLEL_REQUESTS = 6
        private const val DEADLOCK_ROUNDS = 10
        private const val WARM_UP_ROUNDS = 3
    }
}
