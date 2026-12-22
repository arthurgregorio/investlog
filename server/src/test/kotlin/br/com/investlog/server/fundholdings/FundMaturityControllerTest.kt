package br.com.investlog.server.fundholdings

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.fundholdings.rest.payloads.FundHoldingResponse
import br.com.investlog.server.holdingledger.exitsOf
import br.com.investlog.server.holdingsoverview.rest.payloads.HoldingRowResponse
import br.com.investlog.server.shared.security.MutableClock
import br.com.investlog.server.strategies.rest.payloads.ClassHoldingResponse
import br.com.investlog.server.strategies.rest.payloads.ContributionPlanResponse
import br.com.investlog.server.strategies.rest.payloads.StrategyAllocationResponse
import br.com.investlog.server.strategies.rest.payloads.StrategyResponse
import br.com.investlog.server.typelists.rest.payloads.TypeResponse
import br.com.investlog.server.wallets.rest.payloads.WalletResponse
import org.apache.pdfbox.Loader
import org.apache.pdfbox.text.PDFTextStripper
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class FundMaturityControllerTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    private lateinit var fundTypeId: UUID

    private data class Maturity(val maturityDate: LocalDate?, val daysToMaturity: Int?)

    @BeforeAll
    fun setup() {
        fundTypeId = createType("CDB", "FUNDS")
    }

    @Test
    fun `a fund is created with or without a maturity date and counts the days from Sao Paulo's today`() {
        val walletId = createWallet("Criação", "FUNDS")

        val nearMaturity = createFund(walletId, "Perto", "2027-01-15")
        val dueToday = createFund(walletId, "Hoje", "2026-12-21")
        val overdue = createFund(walletId, "Vencido", "2026-12-10")
        val undated = createFund(walletId, "Sem data", null)

        assertEquals(Maturity(LocalDate.parse("2027-01-15"), 25), nearMaturity.maturity())
        assertEquals(Maturity(LocalDate.parse("2026-12-21"), 0), dueToday.maturity())
        assertEquals(Maturity(LocalDate.parse("2026-12-10"), -11), overdue.maturity())
        assertEquals(Maturity(null, null), undated.maturity())
        assertEquals(overdue, findFund(walletId, overdue.id))
    }

    @Test
    fun `the maturity date is changed and cleared through its own endpoint and kept by the holding patch`() {
        val walletId = createWallet("Edição", "FUNDS")
        val fund = createFund(walletId, "Editável", null)

        assertEquals(Maturity(LocalDate.parse("2026-12-31"), 10), putMaturityDate(walletId, fund.id, "\"2026-12-31\"").maturity())

        restTestClient.patch()
            .uri("/private/v1/wallets/$walletId/fund-holdings/${fund.id}")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"currentValue":1200.00}""")
            .exchange()
            .expectStatus().isOk()
        assertEquals(Maturity(LocalDate.parse("2026-12-31"), 10), findFund(walletId, fund.id).maturity())

        assertEquals(Maturity(null, null), putMaturityDate(walletId, fund.id, "null").maturity())
        assertEquals(Maturity(null, null), findFund(walletId, fund.id).maturity())
    }

    @Test
    fun `changing the maturity date of an unknown fund is a 404`() {
        val walletId = createWallet("Desconhecido", "FUNDS")

        restTestClient.put()
            .uri("/private/v1/wallets/$walletId/fund-holdings/${UUID.randomUUID()}/maturity-date")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"maturityDate":"2027-05-18"}""")
            .exchange()
            .expectStatus().isNotFound()
    }

    @Test
    fun `sorting by asset orders same-named funds by maturity date in both directions, undated last`() {
        val walletId = createWallet("Ordenação", "FUNDS")
        createFund(walletId, "CDB 118% CDI", null)
        createFund(walletId, "CDB 118% CDI", "2029-05-18")
        createFund(walletId, "Tesouro Selic", "2027-03-01")
        createFund(walletId, "CDB 118% CDI", "2027-05-18")

        val twins = listOf("CDB 118% CDI" to "2027-05-18", "CDB 118% CDI" to "2029-05-18", "CDB 118% CDI" to null)
        val treasury = "Tesouro Selic" to "2027-03-01"

        assertEquals(twins + treasury, holdings(walletId, "asset,asc").map { row -> row.name to row.maturityDate?.toString() })
        assertEquals(listOf(treasury) + twins, holdings(walletId, "asset,desc").map { row -> row.name to row.maturityDate?.toString() })
    }

    @Test
    fun `the holdings list and the report carry the maturity, null for stocks and crypto`() {
        val fundWalletId = createWallet("Lista Fundos", "FUNDS")
        val stockWalletId = createWallet("Lista Ações", "STOCKS")
        val cryptoWalletId = createWallet("Lista Cripto", "CRYPTO")
        createFund(fundWalletId, "LCI 92% CDI", "2026-12-10")
        createStock(stockWalletId, null)
        createCrypto(cryptoWalletId)

        val overdue = Maturity(LocalDate.parse("2026-12-10"), -11)
        val none = Maturity(null, null)

        assertEquals(listOf(overdue), holdings(fundWalletId, "asset,asc").map { row -> row.maturity() })
        assertEquals(listOf(overdue), report(fundWalletId).map { row -> row.maturity() })
        listOf(stockWalletId, cryptoWalletId).forEach { walletId ->
            assertEquals(listOf(none), holdings(walletId, "asset,asc").map { row -> row.maturity() })
            assertEquals(listOf(none), report(walletId).map { row -> row.maturity() })
        }
    }

    @Test
    fun `the report and its PDF keep same-named funds apart by maturity and merge the ones that share it`() {
        val walletId = createWallet("Relatório", "FUNDS")
        listOf("2029-05-18", "2027-05-18", "2027-05-18", "2026-12-10", null, null).forEach { maturityDate ->
            createFund(walletId, "CDB Relatório", maturityDate)
        }

        assertEquals(
            mapOf("2026-12-10" to "1000.00", "2027-05-18" to "2000.00", "2029-05-18" to "1000.00", null to "2000.00"),
            report(walletId).associate { row -> row.maturityDate?.toString() to row.costBasis.setScale(2).toPlainString() },
        )

        val pdf = restTestClient.get()
            .uri("/private/v1/holdings/report/pdf?walletId=$walletId")
            .exchange()
            .expectStatus().isOk()
            .returnResult<ByteArray>()
            .responseBody!!
        val fundLines = Loader.loadPDF(pdf)
            .use { document -> PDFTextStripper().apply { sortByPosition = true }.getText(document) }
            .lines()
            .filter { line -> line.startsWith("CDB Relatório") }

        assertEquals(4, fundLines.size)
        assertContains(fundLines[0], "CDB Relatório · vencido em 10/12/2026 1.000,00")
        assertContains(fundLines[1], "CDB Relatório · vence em 18/05/2027 2.000,00")
        assertContains(fundLines[2], "CDB Relatório · vence em 18/05/2029 1.000,00")
        assertContains(fundLines[3], "CDB Relatório 2.000,00")
    }

    @Test
    fun `an overdue fund still accepts contributions and a withdrawal`() {
        val walletId = createWallet("Vencidos", "FUNDS")
        val fund = createFund(walletId, "LCI Vencida", "2026-12-10")

        restTestClient.post()
            .uri("/private/v1/wallets/$walletId/fund-holdings/${fund.id}/contributions")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"contributionDate":"2026-12-15","amount":100.00}""")
            .exchange()
            .expectStatus().isCreated()

        restTestClient.post()
            .uri("/private/v1/wallets/$walletId/fund-holdings/${fund.id}/withdrawals")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"resultDate":"2026-12-20","amount":400.00}""")
            .exchange()
            .expectStatus().isCreated()

        assertEquals(1, restTestClient.exitsOf(walletId, "fund", fund.id).size)
        assertEquals(-11, holdings(walletId, "asset,asc").single().daysToMaturity)
    }

    @Test
    fun `the strategy holdings, the allocation and the contribution plan carry the maturity`() {
        val strategy = createStrategy()
        val fundClassId = strategy.classes.single { strategyClass -> strategyClass.name == "Renda fixa" }.id
        val stockClassId = strategy.classes.single { strategyClass -> strategyClass.name == "Ações" }.id
        val fundWalletId = createWallet("Estratégia Fundos", "FUNDS")
        createFund(fundWalletId, "CDB Vencido", "2026-12-10", fundClassId)
        val frozen = createFund(fundWalletId, "CDB Congelado", "2027-01-15", fundClassId)
        createStock(createWallet("Estratégia Ações", "STOCKS"), stockClassId)
        restTestClient.patch()
            .uri("/private/v1/wallets/$fundWalletId/fund-holdings/${frozen.id}")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"frozen":true}""")
            .exchange()
            .expectStatus().isOk()

        val expected = mapOf(
            "CDB Vencido" to Maturity(LocalDate.parse("2026-12-10"), -11),
            "CDB Congelado" to Maturity(LocalDate.parse("2027-01-15"), 25),
            "Empresa" to Maturity(null, null),
        )

        val classHoldings = listOf(fundClassId, stockClassId).flatMap { classId ->
            get<List<ClassHoldingResponse>>("/private/v1/strategy-classes/$classId/holdings")
        }
        assertEquals(expected, classHoldings.associate { holding -> holding.name to Maturity(holding.maturityDate, holding.daysToMaturity) })

        val allocation = get<StrategyAllocationResponse>("/private/v1/strategies/${strategy.id}/allocation")
        assertEquals(
            expected,
            allocation.classes.flatMap { strategyClass -> strategyClass.holdings }
                .associate { holding -> holding.name to Maturity(holding.maturityDate, holding.daysToMaturity) },
        )

        val plan = get<ContributionPlanResponse>("/private/v1/strategies/${strategy.id}/contribution-plan?amount=5000")
        val receiving = plan.classes.flatMap { strategyClass -> strategyClass.holdings }
            .associate { holding -> holding.name to Maturity(holding.maturityDate, holding.daysToMaturity) }
        val leftOut = plan.leftOut.associate { holding -> holding.name to Maturity(holding.maturityDate, holding.daysToMaturity) }
        assertContains(receiving, "CDB Vencido")
        assertContains(leftOut, "CDB Congelado")
        assertEquals(expected, receiving + leftOut)
    }

    @Test
    fun `an invalid maturity date is rejected`() {
        val walletId = createWallet("Inválido", "FUNDS")
        val fund = createFund(walletId, "Data inválida", null)

        restTestClient.put()
            .uri("/private/v1/wallets/$walletId/fund-holdings/${fund.id}/maturity-date")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"maturityDate":"2027-02-30"}""")
            .exchange()
            .expectStatus().isBadRequest()

        assertNull(findFund(walletId, fund.id).maturityDate)
    }

    private fun FundHoldingResponse.maturity() = Maturity(maturityDate, daysToMaturity)

    private fun HoldingRowResponse.maturity() = Maturity(maturityDate, daysToMaturity)

    private data class HoldingsPage(val content: List<HoldingRowResponse>)

    private fun holdings(walletId: UUID, sort: String): List<HoldingRowResponse> =
        get<HoldingsPage>("/private/v1/holdings?walletId=$walletId&sort=$sort").content

    private fun report(walletId: UUID): List<HoldingRowResponse> = get("/private/v1/holdings/report?walletId=$walletId")

    private fun findFund(walletId: UUID, holdingId: UUID): FundHoldingResponse =
        get("/private/v1/wallets/$walletId/fund-holdings/$holdingId")

    private inline fun <reified T : Any> get(uri: String): T = restTestClient.get()
        .uri(uri)
        .exchange()
        .expectStatus().isOk()
        .returnResult<T>()
        .responseBody!!

    private inline fun <reified T : Any> post(uri: String, body: String): T = restTestClient.post()
        .uri(uri)
        .contentType(MediaType.APPLICATION_JSON)
        .body(body)
        .exchange()
        .expectStatus().isCreated()
        .returnResult<T>()
        .responseBody!!

    private fun putMaturityDate(walletId: UUID, holdingId: UUID, maturityDate: String): FundHoldingResponse = restTestClient.put()
        .uri("/private/v1/wallets/$walletId/fund-holdings/$holdingId/maturity-date")
        .contentType(MediaType.APPLICATION_JSON)
        .body("""{"maturityDate":$maturityDate}""")
        .exchange()
        .expectStatus().isOk()
        .returnResult<FundHoldingResponse>()
        .responseBody!!

    private fun createType(name: String, kind: String): UUID =
        post<TypeResponse>("/private/v1/holding-types", """{"name":"$name","kinds":["$kind"]}""").id

    private fun createWallet(name: String, kind: String): UUID =
        post<WalletResponse>("/private/v1/wallets", """{"name":"Vencimento $name","kind":"$kind","currency":"BRL"}""").id

    private fun createStrategy(): StrategyResponse {
        val strategy = post<StrategyResponse>("/private/v1/strategies", """{"name":"Vencimentos"}""")
        return restTestClient.put()
            .uri("/private/v1/strategies/${strategy.id}/classes")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"classes":[{"name":"Renda fixa","targetPercentage":50},{"name":"Ações","targetPercentage":50}]}""")
            .exchange()
            .expectStatus().isOk()
            .returnResult<StrategyResponse>()
            .responseBody!!
    }

    private fun createFund(walletId: UUID, name: String, maturityDate: String?, strategyClassId: UUID? = null): FundHoldingResponse {
        val optionalFields = listOfNotNull(
            maturityDate?.let { date -> """"maturityDate":"$date",""" },
            strategyClassId?.let { classId -> """"strategyClassId":"$classId",""" },
        ).joinToString("")
        return post(
            "/private/v1/wallets/$walletId/fund-holdings",
            """{"typeId":"$fundTypeId","name":"$name",$optionalFields"currentValue":1100.00,
               "contribution":{"contributionDate":"2025-01-10","amount":1000.00}}""",
        )
    }

    private fun createStock(walletId: UUID, strategyClassId: UUID?) {
        val typeId = createType("Ação $walletId", "STOCKS")
        val classField = strategyClassId?.let { classId -> """"strategyClassId":"$classId",""" }.orEmpty()
        post<Any>(
            "/private/v1/wallets/$walletId/stock-holdings",
            """{"typeId":"$typeId","ticker":"VENC3","name":"Empresa",$classField"currentPrice":10.00,
               "lot":{"lotDate":"2025-01-15","quantity":10,"price":9.00}}""",
        )
    }

    private fun createCrypto(walletId: UUID) {
        post<Any>(
            "/private/v1/wallets/$walletId/crypto-holdings",
            """{"ticker":"BTC","name":"Bitcoin","currentPrice":100.00,"lot":{"lotDate":"2025-01-15","quantity":1,"price":90.00}}""",
        )
    }

    @TestConfiguration
    class FixedClockConfiguration {

        @Bean
        @Primary
        fun maturityTestClock(): Clock = MutableClock(Instant.parse("2026-12-22T01:30:00Z"))
    }
}
