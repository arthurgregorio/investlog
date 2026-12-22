package br.com.investlog.server.holdingledger

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.auth.rest.payloads.SessionResponse
import br.com.investlog.server.auth.rest.payloads.TotpEnrollResponse
import br.com.investlog.server.holdingledger.rest.payloads.HoldingLedgerEntryType
import br.com.investlog.server.jooq.finances.enums.IncomeType
import br.com.investlog.server.jooq.finances.tables.references.RESULTS
import br.com.investlog.server.jooq.finances.tables.references.STOCK_INCOME
import br.com.investlog.server.jooq.finances.tables.references.STOCK_LOTS
import br.com.investlog.server.typelists.rest.payloads.TypeResponse
import br.com.investlog.server.wallets.rest.payloads.WalletResponse
import dev.samstevens.totp.code.DefaultCodeGenerator
import org.jooq.DSLContext
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Order
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class HoldingLedgerControllerTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    @Autowired
    lateinit var dsl: DSLContext

    private lateinit var stocksWalletId: UUID
    private lateinit var cryptoWalletId: UUID
    private lateinit var fundsWalletId: UUID
    private lateinit var stockTypeId: UUID
    private lateinit var fundTypeId: UUID

    @BeforeAll
    fun setup() {
        stocksWalletId = createWallet("Ledger Stocks", "stocks")
        cryptoWalletId = createWallet("Ledger Crypto", "crypto")
        fundsWalletId = createWallet("Ledger Funds", "funds")
        stockTypeId = createHoldingType("Ação Histórico", "STOCKS")
        fundTypeId = createHoldingType("Fundo Histórico", "FUNDS")
    }

    @Test
    @Order(1)
    fun `lists purchases and exits newest first with their values`() {
        val holdingId = createStockHolding("HIST3", "2024-01-15", "100", "35.00")
        post(
            "stock",
            stocksWalletId,
            holdingId,
            "withdrawals",
            """{"resultDate":"2024-02-01","quantity":20,"unitPrice":45.00,"fees":1,"taxes":2}""",
        )
        post("stock", stocksWalletId, holdingId, "lots", """{"lotDate":"2024-03-10","quantity":50,"price":40.00}""")

        val entries = restTestClient.ledger(stocksWalletId, "stock", holdingId).content

        assertEquals(listOf("2024-03-10", "2024-02-01", "2024-01-15"), entries.map { it.date.toString() })
        assertEquals(
            listOf(HoldingLedgerEntryType.PURCHASE, HoldingLedgerEntryType.WITHDRAWAL, HoldingLedgerEntryType.PURCHASE),
            entries.map { it.type },
        )

        val purchase = entries.first()
        assertAmount("50", purchase.quantity)
        assertAmount("40", purchase.unitPrice)
        assertAmount("2000", purchase.netAmount)
        assertNull(purchase.grossAmount)
        assertNull(purchase.fees)
        assertNull(purchase.taxes)
        assertNull(purchase.profit)

        val withdrawal = entries[1]
        assertAmount("20", withdrawal.quantity)
        assertAmount("45", withdrawal.unitPrice)
        assertAmount("900", withdrawal.grossAmount)
        assertAmount("1", withdrawal.fees)
        assertAmount("2", withdrawal.taxes)
        assertAmount("897", withdrawal.netAmount)
        assertAmount("197", withdrawal.profit)
    }

    @Test
    @Order(2)
    fun `walking every page returns each entry exactly once, ties included`() {
        val holdingId = createStockHolding("PAGE3", "2024-05-02", "10", "10.00")
        repeat(3) {
            post("stock", stocksWalletId, holdingId, "lots", """{"lotDate":"2024-05-02","quantity":1,"price":10.00}""")
        }
        repeat(2) {
            post(
                "stock",
                stocksWalletId,
                holdingId,
                "withdrawals",
                """{"resultDate":"2024-05-02","quantity":1,"unitPrice":11.00}""",
            )
        }

        repeat(2) {
            post("stock", stocksWalletId, holdingId, "income", """{"incomeDate":"2024-05-02","type":"DIVIDEND","grossAmount":1.00}""")
        }

        val sameInstant = OffsetDateTime.parse("2024-05-02T12:00:00Z")
        val allIds = restTestClient.ledger(stocksWalletId, "stock", holdingId).content.map { it.id }
        dsl.update(STOCK_LOTS).set(STOCK_LOTS.CREATED_AT, sameInstant).where(STOCK_LOTS.EXTERNAL_ID.`in`(allIds)).execute()
        dsl.update(RESULTS).set(RESULTS.CREATED_AT, sameInstant).where(RESULTS.EXTERNAL_ID.`in`(allIds)).execute()

        dsl.update(STOCK_INCOME).set(STOCK_INCOME.CREATED_AT, sameInstant).where(STOCK_INCOME.EXTERNAL_ID.`in`(allIds)).execute()

        val pages = (0..3).map { page ->
            restTestClient.ledger(stocksWalletId, "stock", holdingId, "page=$page&size=2")
        }

        assertEquals(listOf(0, 1, 2, 3), pages.map { it.number })
        assertEquals(listOf(false, false, false, true), pages.map { it.last })
        assertEquals(listOf(2, 2, 2, 2), pages.map { it.content.size })
        val pagedIds = pages.flatMap { page -> page.content.map { it.id } }
        assertEquals(8, pagedIds.toSet().size)
        assertEquals(allIds.toSet(), pagedIds.toSet())
    }

    @Test
    @Order(3)
    fun `the page is a slice with content, number and last and no total`() {
        val holdingId = createStockHolding("SLIC3", "2024-01-15", "10", "10.00")

        restTestClient.get()
            .uri("/private/v1/wallets/$stocksWalletId/stock-holdings/$holdingId/ledger?size=10")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.content.length()").isEqualTo(1)
            .jsonPath("$.number").isEqualTo(0)
            .jsonPath("$.last").isEqualTo(true)
            .jsonPath("$.totalElements").doesNotExist()
            .jsonPath("$.totalPages").doesNotExist()
    }

    @Test
    @Order(4)
    fun `a fund lists contributions and exits without quantity or unit price`() {
        val holdingId = createFundHolding("Fundo Histórico", "4000.00", "4000.00")
        post(
            "fund",
            fundsWalletId,
            holdingId,
            "withdrawals",
            """{"resultDate":"2024-06-01","amount":1000.00,"fees":5,"taxes":10}""",
        )

        val (withdrawal, contribution) = restTestClient.ledger(fundsWalletId, "fund", holdingId).content

        assertEquals(HoldingLedgerEntryType.WITHDRAWAL, withdrawal.type)
        assertNull(withdrawal.quantity)
        assertNull(withdrawal.unitPrice)
        assertAmount("1000", withdrawal.grossAmount)
        assertAmount("985", withdrawal.netAmount)
        assertEquals(HoldingLedgerEntryType.PURCHASE, contribution.type)
        assertNull(contribution.quantity)
        assertNull(contribution.unitPrice)
        assertAmount("4000", contribution.netAmount)
    }

    @Test
    @Order(5)
    fun `a crypto holding lists its lots and a reinvestment keeps its own type`() {
        val holdingId = createCryptoHolding("HST")
        val destinationId = createFundHolding("Fundo Destino", "100.00", "100.00")

        restTestClient.post()
            .uri("/private/v1/reinvestments")
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {
                  "sourceKind":"CRYPTO","sourceHoldingId":"$holdingId",
                  "destinationKind":"FUNDS","destinationHoldingId":"$destinationId",
                  "reinvestmentDate":"2024-06-01","quantity":1,"unitPrice":150.00
                }
                """.trimIndent()
            )
            .exchange()
            .expectStatus().isCreated()

        val entries = restTestClient.ledger(cryptoWalletId, "crypto", holdingId).content

        assertEquals(
            listOf(HoldingLedgerEntryType.REINVESTMENT, HoldingLedgerEntryType.PURCHASE),
            entries.map { it.type },
        )
    }

    @Test
    @Order(6)
    fun `the detail carries the movement count, first purchase date and realized profit`() {
        val holdingId = createStockHolding("FIGS3", "2024-03-10", "10", "10.00")
        post("stock", stocksWalletId, holdingId, "lots", """{"lotDate":"2023-11-05","quantity":10,"price":10.00}""")

        detail("stock", stocksWalletId, holdingId)
            .jsonPath("$.movementCount").isEqualTo(2)
            .jsonPath("$.firstPurchaseDate").isEqualTo("2023-11-05")
            .jsonPath("$.realizedProfit").isEqualTo(null)
            .jsonPath("$.lots").doesNotExist()
            .jsonPath("$.withdrawals").doesNotExist()

        post("stock", stocksWalletId, holdingId, "withdrawals", """{"resultDate":"2024-04-01","quantity":5,"unitPrice":12.00}""")
        post("stock", stocksWalletId, holdingId, "withdrawals", """{"resultDate":"2024-04-02","quantity":15,"unitPrice":9.00}""")

        detail("stock", stocksWalletId, holdingId)
            .jsonPath("$.movementCount").isEqualTo(4)
            .jsonPath("$.realizedProfit").isEqualTo(-5.0)

        assertEquals(4, restTestClient.ledger(stocksWalletId, "stock", holdingId).content.size)
    }

    @Test
    @Order(7)
    fun `a holding without purchases has no first purchase date`() {
        val holdingId = createFundHolding("Fundo Sem Aporte", "100.00", "100.00")
        val contributionId = restTestClient.contributionsOf(fundsWalletId, holdingId).single().id

        restTestClient.delete()
            .uri("/private/v1/wallets/$fundsWalletId/fund-holdings/$holdingId/contributions/$contributionId")
            .exchange()
            .expectStatus().isNoContent()

        detail("fund", fundsWalletId, holdingId)
            .jsonPath("$.movementCount").isEqualTo(0)
            .jsonPath("$.firstPurchaseDate").isEqualTo(null)
            .jsonPath("$.contributions").doesNotExist()
            .jsonPath("$.withdrawals").doesNotExist()

        assertEquals(emptyList(), restTestClient.ledger(fundsWalletId, "fund", holdingId).content)
    }

    @Test
    @Order(8)
    fun `an unknown holding, another kind or another wallet responds 404`() {
        val holdingId = createStockHolding("NOPE3", "2024-01-15", "10", "10.00")
        val otherStocksWalletId = createWallet("Ledger Other Stocks", "stocks")

        assertNotFound("$stocksWalletId/stock-holdings/${UUID.randomUUID()}")
        assertNotFound("$stocksWalletId/crypto-holdings/$holdingId")
        assertNotFound("$stocksWalletId/fund-holdings/$holdingId")
        assertNotFound("$otherStocksWalletId/stock-holdings/$holdingId")
    }

    @Test
    @Order(9)
    fun `another user's holding responds 404`() {
        val holdingId = createStockHolding("MINE3", "2024-01-15", "10", "10.00")

        assertNotFound(
            "$stocksWalletId/stock-holdings/$holdingId",
            registerApproveAndLogin("historico-outro@example.com", "Senha123"),
        )
    }

    @Test
    @Order(10)
    fun `a stock lists its payments and the detail totals them apart from the realized profit`() {
        val holdingId = createStockHolding("PAGA3", "2024-01-15", "10", "10.00")

        detail("stock", stocksWalletId, holdingId)
            .jsonPath("$.incomeTotal").isEqualTo(null)
            .jsonPath("$.lastIncomeType").isEqualTo(null)

        post(
            "stock",
            stocksWalletId,
            holdingId,
            "income",
            """{"incomeDate":"2024-04-01","type":"INTEREST_ON_EQUITY","grossAmount":20.00,"tax":3.00}""",
        )
        post("stock", stocksWalletId, holdingId, "income", """{"incomeDate":"2024-03-01","type":"DIVIDEND","grossAmount":5.00}""")
        post("stock", stocksWalletId, holdingId, "withdrawals", """{"resultDate":"2024-02-01","quantity":10,"unitPrice":11.00}""")

        val entries = restTestClient.ledger(stocksWalletId, "stock", holdingId).content

        assertEquals(
            listOf(
                HoldingLedgerEntryType.INCOME,
                HoldingLedgerEntryType.INCOME,
                HoldingLedgerEntryType.WITHDRAWAL,
                HoldingLedgerEntryType.PURCHASE,
            ),
            entries.map { it.type },
        )

        val payment = entries.first()
        assertEquals(IncomeType.INTEREST_ON_EQUITY, payment.incomeType)
        assertAmount("20", payment.grossAmount)
        assertAmount("3", payment.taxes)
        assertAmount("17", payment.netAmount)
        assertNull(payment.quantity)
        assertNull(payment.unitPrice)
        assertNull(payment.fees)
        assertNull(payment.profit)
        assertNull(entries.last().incomeType)

        detail("stock", stocksWalletId, holdingId)
            .jsonPath("$.movementCount").isEqualTo(4)
            .jsonPath("$.incomeTotal").isEqualTo(22.0)
            .jsonPath("$.lastIncomeType").isEqualTo("INTEREST_ON_EQUITY")
            .jsonPath("$.realizedProfit").isEqualTo(10.0)
            .jsonPath("$.firstPurchaseDate").isEqualTo("2024-01-15")
    }

    @Test
    @Order(11)
    fun `crypto and fund details carry no income figures`() {
        val cryptoHoldingId = createCryptoHolding("NOINC")
        val fundHoldingId = createFundHolding("Fundo Sem Provento", "100.00", "100.00")

        detail("crypto", cryptoWalletId, cryptoHoldingId)
            .jsonPath("$.incomeTotal").doesNotExist()
            .jsonPath("$.lastIncomeType").doesNotExist()
        detail("fund", fundsWalletId, fundHoldingId)
            .jsonPath("$.incomeTotal").doesNotExist()
            .jsonPath("$.lastIncomeType").doesNotExist()
    }

    private fun assertNotFound(path: String, cookie: String? = null) {
        restTestClient.get()
            .uri("/private/v1/wallets/$path/ledger")
            .apply { cookie?.let { header("Cookie", it) } }
            .exchange()
            .expectStatus().isNotFound()
            .expectBody()
            .jsonPath("$.detail").isEqualTo("Investimento não encontrado")
    }

    private fun assertAmount(expected: String, actual: BigDecimal?) =
        assertEquals(0, BigDecimal(expected).compareTo(actual), "expected $expected but was $actual")

    private fun detail(kind: String, walletId: UUID, holdingId: UUID) = restTestClient.get()
        .uri("/private/v1/wallets/$walletId/$kind-holdings/$holdingId")
        .exchange()
        .expectStatus().isOk()
        .expectBody()

    private fun post(kind: String, walletId: UUID, holdingId: UUID, child: String, body: String) {
        restTestClient.post()
            .uri("/private/v1/wallets/$walletId/$kind-holdings/$holdingId/$child")
            .contentType(MediaType.APPLICATION_JSON)
            .body(body)
            .exchange()
            .expectStatus().isCreated()
    }

    private fun createWallet(name: String, kind: String): UUID = restTestClient.post()
        .uri("/private/v1/wallets")
        .contentType(MediaType.APPLICATION_JSON)
        .body("""{"name":"$name","kind":"$kind","currency":"BRL"}""")
        .exchange()
        .returnResult<WalletResponse>()
        .responseBody!!
        .id

    private fun createHoldingType(name: String, kind: String): UUID = restTestClient.post()
        .uri("/private/v1/holding-types")
        .contentType(MediaType.APPLICATION_JSON)
        .body("""{"name":"$name","kinds":["$kind"]}""")
        .exchange()
        .returnResult<TypeResponse>()
        .responseBody!!
        .id

    private fun createStockHolding(ticker: String, date: String, quantity: String, price: String): UUID =
        createHolding(
            "stock",
            stocksWalletId,
            """{"typeId":"$stockTypeId","ticker":"$ticker","currentPrice":$price,
                "lot":{"lotDate":"${LocalDate.parse(date)}","quantity":$quantity,"price":$price}}""",
        )

    private fun createCryptoHolding(ticker: String): UUID =
        createHolding(
            "crypto",
            cryptoWalletId,
            """{"ticker":"$ticker","name":"$ticker","currentPrice":100.00,
                "lot":{"lotDate":"2024-01-15","quantity":2,"price":100.00}}""",
        )

    private fun createFundHolding(name: String, contribution: String, currentValue: String): UUID =
        createHolding(
            "fund",
            fundsWalletId,
            """{"typeId":"$fundTypeId","name":"$name","currentValue":$currentValue,
                "contribution":{"contributionDate":"2024-01-10","amount":$contribution}}""",
        )

    private fun createHolding(kind: String, walletId: UUID, body: String): UUID {
        val response = restTestClient.post()
            .uri("/private/v1/wallets/$walletId/$kind-holdings")
            .contentType(MediaType.APPLICATION_JSON)
            .body(body)
            .exchange()
            .expectStatus().isCreated()
            .returnResult<Map<String, Any?>>()
            .responseBody!!

        return UUID.fromString(response["id"] as String)
    }

    private fun registerApproveAndLogin(email: String, password: String): String {
        restTestClient.post()
            .uri("/private/v1/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Teste","email":"$email","password":"$password"}""")
            .exchange()
            .expectStatus().isCreated()

        val targetId = (
            restTestClient.get()
                .uri("/private/v1/users?size=200")
                .exchange()
                .expectStatus().isOk()
                .returnResult<Map<String, Any?>>()
                .responseBody
                ?.get("content") as List<*>
            )
            .map { it as Map<*, *> }
            .single { it["email"] == email }["id"] as String

        restTestClient.patch()
            .uri("/private/v1/users/$targetId/approve")
            .exchange()
            .expectStatus().isOk()

        val secret = restTestClient.post()
            .uri("/private/v1/auth/totp/enroll")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"$email","password":"$password"}""")
            .exchange()
            .expectStatus().isOk()
            .returnResult<TotpEnrollResponse>()
            .responseBody
            ?.secretKey
            ?: error("Enroll did not return a secret")

        val code = DefaultCodeGenerator().generate(secret, System.currentTimeMillis() / 1000L / 30L)

        return restTestClient.post()
            .uri("/private/v1/auth/totp/verify")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"$email","password":"$password","code":"$code"}""")
            .exchange()
            .expectStatus().isOk()
            .returnResult<SessionResponse>()
            .responseHeaders
            .getFirst("Set-Cookie")
            ?.substringBefore(";")
            ?: error("Verify did not set a session cookie")
    }
}
