package br.com.investlog.server.stockincome

import br.com.investlog.server.month
import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.addStockLot
import br.com.investlog.server.assertAmountAtScale8
import br.com.investlog.server.createWallet
import br.com.investlog.server.exchange
import br.com.investlog.server.expectDetail
import br.com.investlog.server.expectErrors
import br.com.investlog.server.get
import br.com.investlog.server.jooq.finances.tables.references.STOCK_INCOME
import br.com.investlog.server.jooq.finances.tables.references.WALLETS
import br.com.investlog.server.ledger
import br.com.investlog.server.notifications.repositories.PerformanceReportRepository
import br.com.investlog.server.overview
import br.com.investlog.server.postStockHolding
import br.com.investlog.server.registerApproveAndLogin
import br.com.investlog.server.results.rest.payloads.ResultSummaryResponse
import br.com.investlog.server.stockholdings.rest.payloads.StockHoldingResponse
import br.com.investlog.server.typelists.rest.payloads.TypeResponse
import br.com.investlog.server.wallet
import br.com.investlog.server.wallets.rest.payloads.WalletResponse
import org.jooq.DSLContext
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class StockIncomeControllerTest : BaseIntegrationTest() {

    @TestConfiguration
    class FixedClockConfiguration {

        @Bean
        @Primary
        fun stockIncomeTestClock(): Clock = Clock.fixed(Instant.parse("2026-10-31T01:00:00Z"), ZoneOffset.UTC)
    }

    @Autowired
    lateinit var restTestClient: RestTestClient

    @Autowired
    lateinit var dsl: DSLContext

    @Autowired
    lateinit var performanceReportRepository: PerformanceReportRepository

    lateinit var stockTypeId: UUID

    @BeforeAll
    fun setup() {
        stockTypeId = restTestClient.post()
            .uri("/private/v1/holding-types")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Proventos Ação","kinds":["STOCKS"]}""")
            .exchange()
            .returnResult<TypeResponse>()
            .responseBody!!
            .id

        restTestClient.put()
            .uri("/private/v1/currency-rates/USD")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"rate":5.00}""")
            .exchange()
            .expectStatus().isOk()
    }

    @Test
    fun `a payment raises cash and realized profit without touching the position`() {
        val walletId = createWallet("Provento Posição")
        val holdingId = createStock(walletId, "PETR4", "2024-01-10", "10", "30")
        val holdingBefore = holdingRow(walletId)
        val walletBefore = wallet(walletId)
        val overviewBefore = overview()

        pay(walletId, holdingId, "2026-10-01", "DIVIDEND", "50", "5")

        val holdingAfter = holdingRow(walletId)
        listOf("quantity", "costBasis", "gain", "gainPct").forEach { field ->
            assertEquals(holdingBefore[field], holdingAfter[field], field)
        }
        val walletAfter = wallet(walletId)
        assertAmountAtScale8("45", walletAfter.cash)
        assertAmountAtScale8((walletBefore.currentValue!! + BigDecimal("45")).toPlainString(), walletAfter.currentValue)
        assertAmountAtScale8(walletBefore.gain!!.toPlainString(), walletAfter.gain)
        assertAmountAtScale8((overviewBefore.realizedProfit + BigDecimal("45")).toPlainString(), overview().realizedProfit)
        assertAmountAtScale8(overviewBefore.ownMoney.toPlainString(), overview().ownMoney)
    }

    @Test
    fun `a later purchase spends the payment first and an older payment reclassifies it`() {
        val walletId = createWallet("Provento Caixa")
        val holdingId = createStock(walletId, "VALE3", "2024-01-10", "10", "30")
        pay(walletId, holdingId, "2025-03-01", "DIVIDEND", "100")
        addStockLot(walletId, holdingId, "2025-06-01", "5", "40")

        val purchase = purchaseOn(walletId, "2025-06-01")
        assertAmountAtScale8("100", purchase["cashUsed"])
        assertAmountAtScale8("100", purchase["newMoney"])

        pay(walletId, holdingId, "2025-04-01", "INTEREST_ON_EQUITY", "70", "10.50")

        val reclassified = purchaseOn(walletId, "2025-06-01")
        assertAmountAtScale8("159.50", reclassified["cashUsed"])
        assertAmountAtScale8("40.50", reclassified["newMoney"])
        assertAmountAtScale8("0", wallet(walletId).cash)
        assertCapitalAddsUp()
    }

    @Test
    fun `own money plus realized profit matches cost plus cash through create, edit and delete in dollars`() {
        val walletId = createWallet("Provento Dólar", "USD")
        val holdingId = createStock(walletId, "KO", "2024-01-10", "10", "40")
        val profitBefore = overview().realizedProfit

        pay(walletId, holdingId, "2025-01-10", "DIVIDEND", "20", "6")
        assertCapitalAddsUp()
        assertAmountAtScale8((profitBefore + BigDecimal("70")).toPlainString(), overview().realizedProfit)

        addStockLot(walletId, holdingId, "2025-02-01", "1", "30")
        assertCapitalAddsUp()

        val incomeId = incomesOf(holdingId).single()["id"]
        exchange(HttpMethod.PUT, incomeUri(walletId, holdingId, incomeId), payment("2025-01-10", "DISTRIBUTION", "8"))
            .expectStatus().isNoContent()
        assertEquals("DISTRIBUTION", incomesOf(holdingId).single()["type"])
        assertAmountAtScale8("8", incomesOf(holdingId).single()["netAmount"])
        assertAmountAtScale8("0", incomesOf(holdingId).single()["tax"])
        assertCapitalAddsUp()

        exchange(HttpMethod.DELETE, incomeUri(walletId, holdingId, incomeId)).expectStatus().isNoContent()
        assertTrue(incomesOf(holdingId).isEmpty())
        assertAmountAtScale8("0", wallet(walletId).cash)
        assertAmountAtScale8(profitBefore.toPlainString(), overview().realizedProfit)
        assertCapitalAddsUp()
    }

    @Test
    fun `editing or deleting a payment whose cash already left is refused and nothing changes`() {
        val walletId = createWallet("Provento Usado")
        val holdingId = createStock(walletId, "ITSA4", "2024-01-10", "10", "10")
        pay(walletId, holdingId, "2025-03-01", "DIVIDEND", "100")
        post(
            "/private/v1/wallets/$walletId/cash-withdrawals",
            """{"withdrawalDate":"2025-03-05","amount":80}""",
        ).expectStatus().isCreated()
        val incomeId = incomesOf(holdingId).single()["id"]
        val expected = "O caixa deste provento já saiu da carteira em 05/03/2025. " +
            "Exclua a transferência ou o saque antes de alterar ou remover o provento."

        listOf(
            exchange(HttpMethod.PUT, incomeUri(walletId, holdingId, incomeId), payment("2025-03-01", "DIVIDEND", "79.99")),
            exchange(HttpMethod.PUT, incomeUri(walletId, holdingId, incomeId), payment("2025-03-06", "DIVIDEND", "100")),
            exchange(HttpMethod.DELETE, incomeUri(walletId, holdingId, incomeId)),
        ).forEach { response ->
            val problem = response.expectStatus().isEqualTo(409).returnResult<Map<String, Any?>>().responseBody!!
            assertEquals(expected, problem["detail"])
        }

        val income = incomesOf(holdingId).single()
        assertEquals("2025-03-01", income["incomeDate"])
        assertAmountAtScale8("100", income["grossAmount"])
        assertAmountAtScale8("20", wallet(walletId).cash)

        exchange(HttpMethod.PUT, incomeUri(walletId, holdingId, incomeId), payment("2025-03-01", "DIVIDEND", "80"))
            .expectStatus().isNoContent()
    }

    @Test
    fun `frozen and fully sold stocks take payments and sold ones are listed as completed`() {
        val walletId = createWallet("Provento Vendido")
        val frozenId = createStock(walletId, "BBAS3", "2024-01-10", "10", "20")
        val soldId = createStock(walletId, "ABEV3", "2024-01-10", "10", "10")
        exchange(HttpMethod.PATCH, "/private/v1/wallets/$walletId/stock-holdings/$frozenId", """{"frozen":true}""")
            .expectStatus().is2xxSuccessful()
        post(
            "/private/v1/wallets/$walletId/stock-holdings/$soldId/withdrawals",
            """{"resultDate":"2024-05-01","quantity":10,"unitPrice":12}""",
        ).expectStatus().isCreated()

        pay(walletId, frozenId, "2024-06-01", "DIVIDEND", "3")
        pay(walletId, soldId, "2024-06-01", "DIVIDEND", "4")

        val listed = getList("/private/v1/income/holdings").filter { holding -> holding["walletName"] == "Provento Vendido" }
        assertEquals(listOf("ABEV3", "BBAS3"), listed.map { holding -> holding["ticker"] })
        assertEquals(listOf("COMPLETED", "ACTIVE"), listed.map { holding -> holding["status"] })
        val sold = listed.first()
        assertEquals(soldId.toString(), sold["id"])
        assertEquals(walletId.toString(), sold["walletId"])
        assertEquals("BRL", sold["walletCurrency"])
        assertEquals("Holding ABEV3", sold["name"])
        assertEquals("COMPLETED", incomesOf(soldId).single()["holdingStatus"])
    }

    @Test
    fun `a payment in the future, without its fields or with a tax not below the gross amount is refused`() {
        val walletId = createWallet("Provento Inválido")
        val holdingId = createStock(walletId, "WEGE3", "2024-01-10", "10", "30")
        val uri = incomeUri(walletId, holdingId)

        val future = post(uri, payment("2026-10-31", "DIVIDEND", "10"))
            .expectStatus().isBadRequest()
            .returnResult<Map<String, Any?>>()
            .responseBody!!
        assertEquals("A data não pode ser futura", future["detail"])

        val tax = post(uri, payment("2026-10-30", "DIVIDEND", "10", "10"))
            .expectStatus().isBadRequest()
            .returnResult<Map<String, Any?>>()
            .responseBody!!
        assertEquals(listOf("Os impostos precisam ser menores que o valor bruto"), tax["errors"])

        listOf(
            payment("2026-10-01", "DIVIDEND", "0") to "O valor bruto deve ser maior que zero",
            payment("2026-10-01", "DIVIDEND", "-1") to "O valor bruto deve ser maior que zero",
            payment("2026-10-01", "DIVIDEND", "10", "-1") to "Os impostos não podem ser negativos",
            """{"type":"DIVIDEND","grossAmount":10}""" to "A data do provento é obrigatória",
            """{"incomeDate":"2026-10-01","grossAmount":10}""" to "O tipo do provento é obrigatório",
            """{"incomeDate":"2026-10-01","type":"DIVIDEND"}""" to "O valor bruto é obrigatório",
        ).forEach { (body, error) -> post(uri, body).expectStatus().isBadRequest().expectErrors(error) }
        post(uri, """{"incomeDate":"2026-10-01","type":"BONUS","grossAmount":10}""").expectStatus().isBadRequest()
            .expectDetail("Failed to read request")

        assertTrue(incomesOf(holdingId).isEmpty())

        post(uri, payment("2026-10-30", "DIVIDEND", "10", "9.99")).expectStatus().isCreated()
        val incomeId = incomesOf(holdingId).single()["id"]
        exchange(HttpMethod.PUT, incomeUri(walletId, holdingId, incomeId), payment("2026-10-31", "DIVIDEND", "10"))
            .expectStatus().isBadRequest()
            .expectDetail("A data não pode ser futura")
    }

    @Test
    fun `someone else's or a missing wallet, stock or payment is not found`() {
        val walletId = createWallet("Provento Dono")
        val holdingId = createStock(walletId, "RENT3", "2024-01-10", "10", "30")
        val otherHoldingId = createStock(walletId, "LREN3", "2024-01-10", "10", "30")
        pay(walletId, holdingId, "2025-01-01", "DIVIDEND", "10")
        val incomeId = incomesOf(holdingId).single()["id"]
        val cookie = registerApproveAndLogin("provento-outro@example.com", "Senha123")
        val body = payment("2025-01-01", "DIVIDEND", "10")

        listOf(
            incomeUri(walletId, holdingId),
            incomeUri(UUID.randomUUID(), holdingId),
            incomeUri(walletId, UUID.randomUUID()),
        ).forEachIndexed { index, uri ->
            val request = restTestClient.post().uri(uri).contentType(MediaType.APPLICATION_JSON)
            if (index == 0) request.header("Cookie", cookie)
            val problem = request.body(body).exchange()
                .expectStatus().isNotFound()
                .returnResult<Map<String, Any?>>()
                .responseBody!!
            assertEquals("Investimento não encontrado", problem["detail"])
        }

        listOf(
            incomeUri(walletId, otherHoldingId, incomeId),
            incomeUri(walletId, holdingId, UUID.randomUUID()),
        ).forEach { uri ->
            val problem = exchange(HttpMethod.DELETE, uri)
                .expectStatus().isNotFound()
                .returnResult<Map<String, Any?>>()
                .responseBody!!
            assertEquals("Provento não encontrado", problem["detail"])
            exchange(HttpMethod.PUT, uri, body).expectStatus().isNotFound()
        }

        restTestClient.get()
            .uri("/private/v1/income")
            .header("Cookie", cookie)
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.page.totalElements").isEqualTo(0)
        restTestClient.get()
            .uri("/private/v1/income/holdings")
            .header("Cookie", cookie)
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.length()").isEqualTo(0)
    }

    @Test
    fun `a user without the admin role records and deletes a payment`() {
        val cookie = registerApproveAndLogin("provento-comum@example.com", "Senha123")
        val walletId = restTestClient.post()
            .uri("/private/v1/wallets")
            .header("Cookie", cookie)
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Carteira Comum","kind":"stocks","currency":"BRL"}""")
            .exchange()
            .returnResult<WalletResponse>()
            .responseBody!!
            .id
        val holdingId = restTestClient.post()
            .uri("/private/v1/wallets/$walletId/stock-holdings")
            .header("Cookie", cookie)
            .contentType(MediaType.APPLICATION_JSON)
            .body(stockBody("TAEE11", "2024-01-10", "10", "30"))
            .exchange()
            .expectStatus().isCreated()
            .returnResult<StockHoldingResponse>()
            .responseBody!!
            .id

        restTestClient.post()
            .uri("/private/v1/income")
            .header("Cookie", cookie)
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"payments":[{"holdingId":"$holdingId","incomeDate":"2025-01-01","type":"DIVIDEND","grossAmount":5}]}""")
            .exchange()
            .expectStatus().isCreated()

        val content = restTestClient.get()
            .uri("/private/v1/income")
            .header("Cookie", cookie)
            .exchange()
            .returnResult<Map<String, Any?>>()
            .responseBody!!["content"] as List<*>
        val incomeId = (content.single() as Map<*, *>)["id"]

        restTestClient.delete()
            .uri(incomeUri(walletId, holdingId, incomeId))
            .header("Cookie", cookie)
            .exchange()
            .expectStatus().isNoContent()
    }

    @Test
    fun `a batch with wrong lines saves nothing and reports every one of them`() {
        val walletId = createWallet("Provento Lote")
        val holdingId = createStock(walletId, "SUZB3", "2024-01-10", "10", "30")
        val good = line(holdingId, "2025-01-01", "DIVIDEND", "10")

        val problem = post(
            "/private/v1/income",
            batch(
                good,
                line(holdingId, "2026-10-31", "DIVIDEND", "10"),
                line(UUID.randomUUID(), "2025-01-01", "DIVIDEND", "10"),
                line(holdingId, "2025-01-01", "DIVIDEND", "10", "10"),
                line(holdingId, "2025-01-01", "DIVIDEND", "0"),
                """{"holdingId":"$holdingId","type":"DIVIDEND","grossAmount":1}""",
                "null",
            ),
        )
            .expectStatus().isBadRequest()
            .returnResult<Map<String, Any?>>()
            .responseBody!!

        assertEquals("Há proventos com erro. Nada foi salvo.", problem["detail"])
        assertEquals(
            listOf(
                1 to "A data não pode ser futura",
                2 to "Este investimento não existe mais",
                3 to "Os impostos precisam ser menores que o valor bruto",
                4 to "O valor bruto deve ser maior que zero",
                5 to "A data do provento é obrigatória",
                6 to "Este investimento não existe mais",
            ),
            (problem["lineErrors"] as List<*>).map { error -> error as Map<*, *> }
                .map { error -> error["index"] to error["message"] },
        )
        assertTrue(incomesOf(holdingId).isEmpty())
    }

    @Test
    fun `a batch takes from one to a hundred payments`() {
        val walletId = createWallet("Provento Cem")
        val holdingId = createStock(walletId, "EGIE3", "2024-01-10", "10", "30")
        val payments = List(101) { line(holdingId, "2025-01-01", "DIVIDEND", "1") }

        post("/private/v1/income", """{"payments":[]}""").expectStatus().isBadRequest()
            .expectErrors("Informe de 1 a 100 proventos")
        post("/private/v1/income", """{}""").expectStatus().isBadRequest()
            .expectErrors("Informe ao menos um provento")
        post("/private/v1/income", batch(*payments.toTypedArray())).expectStatus().isBadRequest()
            .expectErrors("Informe de 1 a 100 proventos")
        assertAmountAtScale8("0", wallet(walletId).cash)

        post("/private/v1/income", batch(*payments.drop(1).toTypedArray())).expectStatus().isCreated()
        assertAmountAtScale8("100", wallet(walletId).cash)
    }

    @Test
    fun `payments are paged newest first with their holding and wallet`() {
        val walletId = createWallet("Provento Lista")
        val holdingId = createStock(walletId, "CPLE6", "2024-01-10", "10", "30")
        pay(walletId, holdingId, "2000-01-02", "DIVIDEND", "1")
        pay(walletId, holdingId, "2000-01-03", "DIVIDEND", "2")
        pay(walletId, holdingId, "2000-01-03", "DISTRIBUTION", "3")

        val total = getList("/private/v1/income?size=2000", "content").size
        val page = getList("/private/v1/income?size=1&page=${total - 1}", "content").single()
        assertEquals("2000-01-02", page["incomeDate"])

        val mine = incomesOf(holdingId)
        assertEquals(listOf("3", "2", "1"), mine.map { income -> BigDecimal(income["grossAmount"].toString()).toInt().toString() })
        val newest = mine.first()
        assertEquals("CPLE6", newest["ticker"])
        assertEquals("Holding CPLE6", newest["holdingName"])
        assertEquals("ACTIVE", newest["holdingStatus"])
        assertEquals(walletId.toString(), newest["walletId"])
        assertEquals("Provento Lista", newest["walletName"])
        assertEquals("BRL", newest["walletCurrency"])
    }

    @Test
    fun `payments show in the ledger and among the wallet's cash sources`() {
        val walletId = createWallet("Provento Extrato")
        val holdingId = createStock(walletId, "B3SA3", "2024-01-10", "10", "30")
        post(
            "/private/v1/wallets/$walletId/stock-holdings/$holdingId/withdrawals",
            """{"resultDate":"2025-05-01","quantity":1,"unitPrice":40}""",
        ).expectStatus().isCreated()
        pay(walletId, holdingId, "2025-04-01", "INTEREST_ON_EQUITY", "20", "3")

        val row = ledger(walletId).single { entry -> entry["type"] == "INCOME" }
        assertEquals("2025-04-01", row["date"])
        assertEquals("STOCKS", row["kind"])
        assertEquals(holdingId.toString(), row["holdingId"])
        assertEquals("Holding B3SA3", row["holdingName"])
        assertEquals("B3SA3", row["ticker"])
        assertEquals("INTEREST_ON_EQUITY", row["incomeType"])
        assertAmountAtScale8("17", row["amount"])
        assertAmountAtScale8("3", row["tax"])
        assertAmountAtScale8("17", row["cashBalance"])
        assertNull(row["quantity"])
        val exit = ledger(walletId).single { entry -> entry["type"] == "WITHDRAWAL" }
        assertNull(exit["incomeType"])
        assertNull(exit["tax"])

        dsl.update(WALLETS).set(WALLETS.CASH_RECONCILED, false).where(WALLETS.EXTERNAL_ID.eq(walletId)).execute()
        val entry = getList("/private/v1/cash-reconciliation").single { item -> item["walletName"] == "Provento Extrato" }
        assertAmountAtScale8("57", entry["cash"])
        val sources = (entry["sources"] as List<*>).map { source -> source as Map<*, *> }
        assertEquals(listOf("INCOME", "WITHDRAWAL"), sources.map { source -> source["type"] })
        assertEquals(listOf("INTEREST_ON_EQUITY", null), sources.map { source -> source["incomeType"] })
        assertEquals(row["id"], sources.first()["resultId"])
        assertAmountAtScale8("17", sources.first()["amount"])
    }

    @Test
    fun `payments count in the results summary, the month and the performance report`() {
        val walletId = createWallet("Provento Totais", "USD")
        val holdingId = createStock(walletId, "PEP", "2018-01-10", "10", "30")
        val summaryUri = "/private/v1/results/summary?from=2018-02-01&to=2018-02-28"
        val monthBefore = month()

        pay(walletId, holdingId, "2018-02-10", "DIVIDEND", "10", "3")
        pay(walletId, holdingId, "2018-03-10", "DIVIDEND", "100")
        pay(walletId, holdingId, "2026-10-10", "DIVIDEND", "8", "2")
        post(
            "/private/v1/wallets/$walletId/stock-holdings/$holdingId/withdrawals",
            """{"resultDate":"2018-02-15","quantity":1,"unitPrice":40,"taxes":1}""",
        ).expectStatus().isCreated()

        val summary = restTestClient.get()
            .uri(summaryUri)
            .exchange()
            .expectStatus().isOk()
            .returnResult<ResultSummaryResponse>()
            .responseBody!!
        assertAmountAtScale8("35", summary.totalIncome)
        assertAmountAtScale8("80", summary.totalProfit)
        assertAmountAtScale8("20", summary.totalTaxes)
        assertAmountAtScale8("200", summary.totalWithdrawn)
        assertAmountAtScale8("195", summary.totalNetReceived)
        assertAmountAtScale8("0", summary.totalFees)
        assertEquals(1, summary.exitCount)

        val monthAfter = month()
        assertAmountAtScale8((monthBefore.income + BigDecimal("30")).toPlainString(), monthAfter.income)
        assertAmountAtScale8((monthBefore.realizedProfit + BigDecimal("30")).toPlainString(), monthAfter.realizedProfit)

        val userId = dsl.select(WALLETS.USER_ID).from(WALLETS).where(WALLETS.EXTERNAL_ID.eq(walletId)).fetchSingle().value1()!!
        val profits = performanceReportRepository.findRealizedProfits(userId, LocalDate.parse("2018-01-31"), LocalDate.parse("2018-02-28"))
        assertEquals(listOf("7", "9"), profits.map { profit -> profit.profit.toInt().toString() }.sorted())
    }

    @Test
    fun `moving a whole stock into a wallet with the same ticker keeps every payment on the origin`() {
        val originId = createWallet("Provento Mover Origem")
        val destinationId = createWallet("Provento Mover Destino")
        val holdingId = createStock(originId, "MULT3", "2024-01-10", "10", "10")
        createStock(destinationId, "MULT3", "2024-01-11", "5", "20")
        pay(originId, holdingId, "2025-01-10", "DIVIDEND", "30")
        pay(originId, holdingId, "2025-02-10", "DIVIDEND", "20")

        move(originId, destinationId, holdingId).expectStatus().isCreated()

        assertEquals(2, incomesOf(holdingId).size)
        assertEquals("COMPLETED", incomesOf(holdingId).first()["holdingStatus"])
        assertEquals("Provento Mover Origem", incomesOf(holdingId).first()["walletName"])
        val merged = holdingRow(destinationId)
        assertAmountAtScale8("15", merged["quantity"])
        assertAmountAtScale8("200", merged["costBasis"])
        assertAmountAtScale8("50", wallet(originId).cash)
        assertCapitalAddsUp()
    }

    @Test
    fun `moving a sold-in-part stock with payments keeps them and its cost`() {
        val originId = createWallet("Provento Parcial Origem")
        val destinationId = createWallet("Provento Parcial Destino")
        val holdingId = createStock(originId, "CSAN3", "2024-01-10", "10", "10")
        createStock(destinationId, "CSAN3", "2024-01-11", "5", "20")
        post(
            "/private/v1/wallets/$originId/stock-holdings/$holdingId/withdrawals",
            """{"resultDate":"2024-05-01","quantity":4,"unitPrice":15}""",
        ).expectStatus().isCreated()
        pay(originId, holdingId, "2025-01-10", "DIVIDEND", "30")

        move(originId, destinationId, holdingId).expectStatus().isCreated()

        assertEquals(1, incomesOf(holdingId).size)
        val merged = holdingRow(destinationId)
        assertAmountAtScale8("11", merged["quantity"])
        assertAmountAtScale8("160", merged["costBasis"])
        assertAmountAtScale8("90", wallet(originId).cash)
        assertCapitalAddsUp()
    }

    @Test
    fun `moving a whole stock into a wallet without it carries the payments and their cash`() {
        val originId = createWallet("Provento Levar Origem")
        val destinationId = createWallet("Provento Levar Destino")
        val holdingId = createStock(originId, "HYPE3", "2024-01-10", "10", "10")
        pay(originId, holdingId, "2025-01-10", "DIVIDEND", "30")

        move(originId, destinationId, holdingId).expectStatus().isCreated()

        assertEquals("Provento Levar Destino", incomesOf(holdingId).single()["walletName"])
        assertAmountAtScale8("0", wallet(originId).cash)
        assertAmountAtScale8("30", wallet(destinationId).cash)
        assertCapitalAddsUp()
    }

    @Test
    fun `a move is refused when the payment cash already left the origin`() {
        val originId = createWallet("Provento Preso Origem")
        val destinationId = createWallet("Provento Preso Destino")
        val holdingId = createStock(originId, "RADL3", "2024-01-10", "10", "10")
        pay(originId, holdingId, "2025-01-10", "DIVIDEND", "30")
        post(
            "/private/v1/wallets/$originId/cash-withdrawals",
            """{"withdrawalDate":"2025-01-12","amount":30}""",
        ).expectStatus().isCreated()

        val problem = move(originId, destinationId, holdingId)
            .expectStatus().isBadRequest()
            .returnResult<Map<String, Any?>>()
            .responseBody!!

        assertEquals(
            "O caixa dos resgates e proventos desse investimento já saiu da carteira de origem em " +
                "12/01/2025. Exclua a transferência ou o saque antes de mover.",
            problem["detail"],
        )
        assertEquals("Provento Preso Origem", incomesOf(holdingId).single()["walletName"])
    }

    @Test
    fun `deleting a stock removes its payments`() {
        val walletId = createWallet("Provento Apagar")
        val holdingId = createStock(walletId, "VIVT3", "2024-01-10", "10", "10")
        pay(walletId, holdingId, "2025-01-10", "DIVIDEND", "30")
        val before = dsl.fetchCount(STOCK_INCOME)

        exchange(HttpMethod.DELETE, "/private/v1/wallets/$walletId/stock-holdings/$holdingId").expectStatus().isNoContent()

        assertEquals(before - 1, dsl.fetchCount(STOCK_INCOME))
    }

    private fun createWallet(name: String, currency: String = "BRL"): UUID = createWallet(name, "stocks", currency)

    private fun stockBody(ticker: String, lotDate: String, quantity: String, price: String) =
        """
        {
          "typeId":"$stockTypeId",
          "ticker":"$ticker",
          "name":"Holding $ticker",
          "currentPrice":50,
          "lot":{"lotDate":"$lotDate","quantity":$quantity,"price":$price}
        }
        """.trimIndent()

    private fun createStock(walletId: UUID, ticker: String, lotDate: String, quantity: String, price: String): UUID =
        postStockHolding(walletId, stockTypeId, ticker, lotDate, quantity, price, "50", "Holding $ticker").id

    private fun payment(date: String, type: String, grossAmount: String, tax: String? = null) =
        """{"incomeDate":"$date","type":"$type","grossAmount":$grossAmount${tax?.let { ""","tax":$it""" }.orEmpty()}}"""

    private fun line(holdingId: UUID, date: String, type: String, grossAmount: String, tax: String? = null) =
        """{"holdingId":"$holdingId",${payment(date, type, grossAmount, tax).removePrefix("{")}"""

    private fun batch(vararg lines: String) = """{"payments":[${lines.joinToString(",")}]}"""

    private fun incomeUri(walletId: UUID, holdingId: UUID, incomeId: Any? = null) =
        "/private/v1/wallets/$walletId/stock-holdings/$holdingId/income" + incomeId?.let { "/$it" }.orEmpty()

    private fun pay(walletId: UUID, holdingId: UUID, date: String, type: String, grossAmount: String, tax: String? = null) {
        post(incomeUri(walletId, holdingId), payment(date, type, grossAmount, tax)).expectStatus().isCreated()
    }

    private fun move(originId: UUID, destinationId: UUID, holdingId: UUID) = post(
        "/private/v1/wallets/$originId/moves",
        """{"destinationWalletId":"$destinationId","items":[{"holdingId":"$holdingId"}]}""",
    )

    private fun post(uri: String, body: String) = exchange(HttpMethod.POST, uri, body)

    private fun getList(uri: String, key: String? = null): List<Map<*, *>> {
        val spec = restTestClient.get().uri(uri).exchange().expectStatus().isOk()
        val items = if (key == null) {
            spec.returnResult<List<Map<String, Any?>>>().responseBody!!
        } else {
            spec.returnResult<Map<String, Any?>>().responseBody!![key] as List<*>
        }
        return items.map { item -> item as Map<*, *> }
    }

    private fun incomesOf(holdingId: UUID): List<Map<*, *>> =
        getList("/private/v1/income?size=2000", "content").filter { income -> income["holdingId"] == holdingId.toString() }

    private fun purchaseOn(walletId: UUID, date: String): Map<*, *> =
        ledger(walletId).single { row -> row["type"] == "PURCHASE" && row["date"] == date }

    private fun holdingRow(walletId: UUID): Map<*, *> =
        getList("/private/v1/holdings?walletId=$walletId", "content").single()

    private fun assertCapitalAddsUp() {
        val summary = overview()
        assertEquals(
            (summary.totalCostBasis + summary.totalCash).setScale(2, RoundingMode.HALF_UP),
            (summary.ownMoney + summary.realizedProfit).setScale(2, RoundingMode.HALF_UP),
        )
    }
}
