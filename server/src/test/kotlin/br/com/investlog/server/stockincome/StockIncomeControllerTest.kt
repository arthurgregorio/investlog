package br.com.investlog.server.stockincome

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.auth.rest.payloads.SessionResponse
import br.com.investlog.server.auth.rest.payloads.TotpEnrollResponse
import br.com.investlog.server.jooq.finances.tables.references.STOCK_INCOME
import br.com.investlog.server.jooq.finances.tables.references.WALLETS
import br.com.investlog.server.notifications.repositories.PerformanceReportRepository
import br.com.investlog.server.overview.rest.payloads.MonthSummaryResponse
import br.com.investlog.server.overview.rest.payloads.PortfolioSummaryResponse
import br.com.investlog.server.results.rest.payloads.ResultSummaryResponse
import br.com.investlog.server.stockholdings.rest.payloads.StockHoldingResponse
import br.com.investlog.server.typelists.rest.payloads.TypeResponse
import br.com.investlog.server.wallets.rest.payloads.WalletResponse
import dev.samstevens.totp.code.DefaultCodeGenerator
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
import kotlin.test.assertNotNull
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
        assertAmount("45", walletAfter.cash)
        assertAmount((walletBefore.currentValue!! + BigDecimal("45")).toPlainString(), walletAfter.currentValue)
        assertAmount(walletBefore.gain!!.toPlainString(), walletAfter.gain)
        assertAmount((overviewBefore.realizedProfit + BigDecimal("45")).toPlainString(), overview().realizedProfit)
        assertAmount(overviewBefore.ownMoney.toPlainString(), overview().ownMoney)
    }

    @Test
    fun `a later purchase spends the payment first and an older payment reclassifies it`() {
        val walletId = createWallet("Provento Caixa")
        val holdingId = createStock(walletId, "VALE3", "2024-01-10", "10", "30")
        pay(walletId, holdingId, "2025-03-01", "DIVIDEND", "100")
        addLot(walletId, holdingId, "2025-06-01", "5", "40")

        val purchase = purchaseOn(walletId, "2025-06-01")
        assertAmount("100", purchase["cashUsed"])
        assertAmount("100", purchase["newMoney"])

        pay(walletId, holdingId, "2025-04-01", "INTEREST_ON_EQUITY", "70", "10.50")

        val reclassified = purchaseOn(walletId, "2025-06-01")
        assertAmount("159.50", reclassified["cashUsed"])
        assertAmount("40.50", reclassified["newMoney"])
        assertAmount("0", wallet(walletId).cash)
        assertCapitalAddsUp()
    }

    @Test
    fun `own money plus realized profit matches cost plus cash through create, edit and delete in dollars`() {
        val walletId = createWallet("Provento Dólar", "USD")
        val holdingId = createStock(walletId, "KO", "2024-01-10", "10", "40")
        val profitBefore = overview().realizedProfit

        pay(walletId, holdingId, "2025-01-10", "DIVIDEND", "20", "6")
        assertCapitalAddsUp()
        assertAmount((profitBefore + BigDecimal("70")).toPlainString(), overview().realizedProfit)

        addLot(walletId, holdingId, "2025-02-01", "1", "30")
        assertCapitalAddsUp()

        val incomeId = incomesOf(holdingId).single()["id"]
        send(HttpMethod.PUT, incomeUri(walletId, holdingId, incomeId), payment("2025-01-10", "DISTRIBUTION", "8"))
            .expectStatus().isNoContent()
        assertEquals("DISTRIBUTION", incomesOf(holdingId).single()["type"])
        assertAmount("8", incomesOf(holdingId).single()["netAmount"])
        assertAmount("0", incomesOf(holdingId).single()["tax"])
        assertCapitalAddsUp()

        send(HttpMethod.DELETE, incomeUri(walletId, holdingId, incomeId)).expectStatus().isNoContent()
        assertTrue(incomesOf(holdingId).isEmpty())
        assertAmount("0", wallet(walletId).cash)
        assertAmount(profitBefore.toPlainString(), overview().realizedProfit)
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
            send(HttpMethod.PUT, incomeUri(walletId, holdingId, incomeId), payment("2025-03-01", "DIVIDEND", "79.99")),
            send(HttpMethod.PUT, incomeUri(walletId, holdingId, incomeId), payment("2025-03-06", "DIVIDEND", "100")),
            send(HttpMethod.DELETE, incomeUri(walletId, holdingId, incomeId)),
        ).forEach { response ->
            val problem = response.expectStatus().isEqualTo(409).returnResult<Map<String, Any?>>().responseBody!!
            assertEquals(expected, problem["detail"])
        }

        val income = incomesOf(holdingId).single()
        assertEquals("2025-03-01", income["incomeDate"])
        assertAmount("100", income["grossAmount"])
        assertAmount("20", wallet(walletId).cash)

        send(HttpMethod.PUT, incomeUri(walletId, holdingId, incomeId), payment("2025-03-01", "DIVIDEND", "80"))
            .expectStatus().isNoContent()
    }

    @Test
    fun `frozen and fully sold stocks take payments and sold ones are listed as completed`() {
        val walletId = createWallet("Provento Vendido")
        val frozenId = createStock(walletId, "BBAS3", "2024-01-10", "10", "20")
        val soldId = createStock(walletId, "ABEV3", "2024-01-10", "10", "10")
        send(HttpMethod.PATCH, "/private/v1/wallets/$walletId/stock-holdings/$frozenId", """{"frozen":true}""")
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
            payment("2026-10-01", "DIVIDEND", "0"),
            payment("2026-10-01", "DIVIDEND", "-1"),
            payment("2026-10-01", "DIVIDEND", "10", "-1"),
            """{"type":"DIVIDEND","grossAmount":10}""",
            """{"incomeDate":"2026-10-01","grossAmount":10}""",
            """{"incomeDate":"2026-10-01","type":"DIVIDEND"}""",
            """{"incomeDate":"2026-10-01","type":"BONUS","grossAmount":10}""",
        ).forEach { body -> post(uri, body).expectStatus().isBadRequest() }

        assertTrue(incomesOf(holdingId).isEmpty())

        post(uri, payment("2026-10-30", "DIVIDEND", "10", "9.99")).expectStatus().isCreated()
        val incomeId = incomesOf(holdingId).single()["id"]
        send(HttpMethod.PUT, incomeUri(walletId, holdingId, incomeId), payment("2026-10-31", "DIVIDEND", "10"))
            .expectStatus().isBadRequest()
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
            val problem = send(HttpMethod.DELETE, uri)
                .expectStatus().isNotFound()
                .returnResult<Map<String, Any?>>()
                .responseBody!!
            assertEquals("Provento não encontrado", problem["detail"])
            send(HttpMethod.PUT, uri, body).expectStatus().isNotFound()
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
        post("/private/v1/income", """{}""").expectStatus().isBadRequest()
        post("/private/v1/income", batch(*payments.toTypedArray())).expectStatus().isBadRequest()
        assertAmount("0", wallet(walletId).cash)

        post("/private/v1/income", batch(*payments.drop(1).toTypedArray())).expectStatus().isCreated()
        assertAmount("100", wallet(walletId).cash)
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
        assertAmount("17", row["amount"])
        assertAmount("3", row["tax"])
        assertAmount("17", row["cashBalance"])
        assertNull(row["quantity"])
        val exit = ledger(walletId).single { entry -> entry["type"] == "WITHDRAWAL" }
        assertNull(exit["incomeType"])
        assertNull(exit["tax"])

        dsl.update(WALLETS).set(WALLETS.CASH_RECONCILED, false).where(WALLETS.EXTERNAL_ID.eq(walletId)).execute()
        val entry = getList("/private/v1/cash-reconciliation").single { item -> item["walletName"] == "Provento Extrato" }
        assertAmount("57", entry["cash"])
        val sources = (entry["sources"] as List<*>).map { source -> source as Map<*, *> }
        assertEquals(listOf("INCOME", "WITHDRAWAL"), sources.map { source -> source["type"] })
        assertEquals(listOf("INTEREST_ON_EQUITY", null), sources.map { source -> source["incomeType"] })
        assertEquals(row["id"], sources.first()["resultId"])
        assertAmount("17", sources.first()["amount"])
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
        assertAmount("35", summary.totalIncome)
        assertAmount("80", summary.totalProfit)
        assertAmount("20", summary.totalTaxes)
        assertAmount("200", summary.totalWithdrawn)
        assertAmount("195", summary.totalNetReceived)
        assertAmount("0", summary.totalFees)
        assertEquals(1, summary.exitCount)

        val monthAfter = month()
        assertAmount((monthBefore.income + BigDecimal("30")).toPlainString(), monthAfter.income)
        assertAmount((monthBefore.realizedProfit + BigDecimal("30")).toPlainString(), monthAfter.realizedProfit)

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
        assertAmount("15", merged["quantity"])
        assertAmount("200", merged["costBasis"])
        assertAmount("50", wallet(originId).cash)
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
        assertAmount("11", merged["quantity"])
        assertAmount("160", merged["costBasis"])
        assertAmount("90", wallet(originId).cash)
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
        assertAmount("0", wallet(originId).cash)
        assertAmount("30", wallet(destinationId).cash)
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

        send(HttpMethod.DELETE, "/private/v1/wallets/$walletId/stock-holdings/$holdingId").expectStatus().isNoContent()

        assertEquals(before - 1, dsl.fetchCount(STOCK_INCOME))
    }

    private fun createWallet(name: String, currency: String = "BRL"): UUID = post(
        "/private/v1/wallets",
        """{"name":"$name","kind":"stocks","currency":"$currency"}""",
    )
        .returnResult<WalletResponse>()
        .responseBody!!
        .id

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
        post("/private/v1/wallets/$walletId/stock-holdings", stockBody(ticker, lotDate, quantity, price))
            .expectStatus().isCreated()
            .returnResult<StockHoldingResponse>()
            .responseBody!!
            .id

    private fun addLot(walletId: UUID, holdingId: UUID, lotDate: String, quantity: String, price: String) {
        post(
            "/private/v1/wallets/$walletId/stock-holdings/$holdingId/lots",
            """{"lotDate":"$lotDate","quantity":$quantity,"price":$price}""",
        ).expectStatus().isCreated()
    }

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

    private fun post(uri: String, body: String) = send(HttpMethod.POST, uri, body)

    private fun send(method: HttpMethod, uri: String, body: String? = null): RestTestClient.ResponseSpec {
        val request = restTestClient.method(method).uri(uri)
        return if (body == null) request.exchange() else request.contentType(MediaType.APPLICATION_JSON).body(body).exchange()
    }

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

    private fun ledger(walletId: UUID): List<Map<*, *>> = getList("/private/v1/wallets/$walletId/ledger?size=100", "content")

    private fun purchaseOn(walletId: UUID, date: String): Map<*, *> =
        ledger(walletId).single { row -> row["type"] == "PURCHASE" && row["date"] == date }

    private fun holdingRow(walletId: UUID): Map<*, *> =
        getList("/private/v1/holdings?walletId=$walletId", "content").single()

    private fun wallet(walletId: UUID): WalletResponse = restTestClient.get()
        .uri("/private/v1/wallets/$walletId")
        .exchange()
        .expectStatus().isOk()
        .returnResult<WalletResponse>()
        .responseBody!!

    private fun overview(): PortfolioSummaryResponse = restTestClient.get()
        .uri("/private/v1/overview")
        .exchange()
        .expectStatus().isOk()
        .returnResult<PortfolioSummaryResponse>()
        .responseBody!!

    private fun month(): MonthSummaryResponse = restTestClient.get()
        .uri("/private/v1/overview/month")
        .exchange()
        .expectStatus().isOk()
        .returnResult<MonthSummaryResponse>()
        .responseBody!!

    private fun assertCapitalAddsUp() {
        val summary = overview()
        assertEquals(
            (summary.totalCostBasis + summary.totalCash).setScale(2, RoundingMode.HALF_UP),
            (summary.ownMoney + summary.realizedProfit).setScale(2, RoundingMode.HALF_UP),
        )
    }

    private fun assertAmount(expected: String, actual: Any?) {
        assertNotNull(actual)
        assertEquals(
            BigDecimal(expected).setScale(8, RoundingMode.HALF_UP),
            BigDecimal(actual.toString()).setScale(8, RoundingMode.HALF_UP),
        )
    }

    private fun registerApproveAndLogin(email: String, password: String): String {
        post("/private/v1/auth/register", """{"name":"Teste","email":"$email","password":"$password"}""")
            .expectStatus().isCreated()

        val targetId = getList("/private/v1/users?size=200", "content")
            .single { user -> user["email"] == email }["id"] as String

        send(HttpMethod.PATCH, "/private/v1/users/$targetId/approve").expectStatus().isOk()

        val secret = post("/private/v1/auth/totp/enroll", """{"email":"$email","password":"$password"}""")
            .expectStatus().isOk()
            .returnResult<TotpEnrollResponse>()
            .responseBody
            ?.secretKey
            ?: error("Enroll did not return a secret")

        val code = DefaultCodeGenerator().generate(secret, System.currentTimeMillis() / 1000L / 30L)

        return post("/private/v1/auth/totp/verify", """{"email":"$email","password":"$password","code":"$code"}""")
            .expectStatus().isOk()
            .returnResult<SessionResponse>()
            .responseHeaders
            .getFirst("Set-Cookie")
            ?.substringBefore(";")
            ?: error("Verify did not set a session cookie")
    }
}
