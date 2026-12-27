package br.com.investlog.server.fundholdings

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.auth.rest.payloads.SessionResponse
import br.com.investlog.server.auth.rest.payloads.TotpEnrollResponse
import br.com.investlog.server.fundholdings.rest.payloads.FgcCoverage
import br.com.investlog.server.fundholdings.rest.payloads.FundHoldingResponse
import br.com.investlog.server.fundholdings.rest.payloads.FundLiquidity
import br.com.investlog.server.holdingdetails.updateDetails
import br.com.investlog.server.holdingledger.exitsOf
import br.com.investlog.server.holdingsoverview.rest.payloads.HoldingRowResponse
import br.com.investlog.server.shared.security.MutableClock
import br.com.investlog.server.typelists.rest.payloads.TypeResponse
import br.com.investlog.server.wallets.rest.payloads.WalletResponse
import dev.samstevens.totp.code.DefaultCodeGenerator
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
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class FundFixedIncomeControllerTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    @Autowired
    lateinit var clock: Clock

    private lateinit var fundTypeId: UUID

    private data class Attributes(val issuer: String?, val liquidity: FundLiquidity?, val fgcCoverage: FgcCoverage?)

    @BeforeAll
    fun setup() {
        fundTypeId = post<TypeResponse>("/private/v1/holding-types", """{"name":"CDB renda fixa","kinds":["FUNDS"]}""").id
    }

    @Test
    fun `a fund is created with the three attributes, trimmed, or without any of them`() {
        val walletId = createWallet("Criação")

        val complete = createFund(walletId, "Completo", """"issuer":"  Banco Aurora  ","liquidity":"DAILY","fgcCoverage":"COVERED",""")
        val blank = createFund(walletId, "Em branco", """"issuer":"   ",""")
        val bare = createFund(walletId, "Sem atributos")

        assertEquals(Attributes("Banco Aurora", FundLiquidity.DAILY, FgcCoverage.COVERED), complete.attributes())
        assertEquals(Attributes(null, null, null), blank.attributes())
        assertEquals(Attributes(null, null, null), bare.attributes())
        assertEquals(complete, findFund(walletId, complete.id))
    }

    @Test
    fun `the details request changes and clears the three attributes`() {
        val walletId = createWallet("Edição")
        val fund = createFund(walletId, "Editável")

        restTestClient.updateDetails(
            walletId, "fund", fund.id,
            "issuer" to " Copasa ", "liquidity" to "AT_MATURITY", "fgcCoverage" to "NOT_COVERED",
        ).expectStatus().isOk()
        assertEquals(
            Attributes("Copasa", FundLiquidity.AT_MATURITY, FgcCoverage.NOT_COVERED),
            findFund(walletId, fund.id).attributes(),
        )

        restTestClient.updateDetails(walletId, "fund", fund.id, "issuer" to "  ", "liquidity" to null, "fgcCoverage" to null)
            .expectStatus().isOk()
        assertEquals(Attributes(null, null, null), findFund(walletId, fund.id).attributes())
    }

    @Test
    fun `an issuer longer than 100 characters is rejected on both requests`() {
        val walletId = createWallet("Limite")
        val fund = createFund(walletId, "No limite", """"issuer":"${"a".repeat(100)}",""")
        val tooLong = "a".repeat(101)

        restTestClient.post()
            .uri("/private/v1/wallets/$walletId/fund-holdings")
            .contentType(MediaType.APPLICATION_JSON)
            .body(fundBody("Longo", """"issuer":"$tooLong","""))
            .exchange()
            .expectStatus().isBadRequest()
        restTestClient.updateDetails(walletId, "fund", fund.id, "issuer" to tooLong)
            .expectStatus().isBadRequest()

        assertEquals("a".repeat(100), findFund(walletId, fund.id).issuer)
    }

    @Test
    fun `the holdings list carries the attributes and the report only the issuer`() {
        val walletId = createWallet("Listagem")
        createFund(walletId, "CDB Listado", """"issuer":"Banco Serrano","liquidity":"DAILY","fgcCoverage":"TREASURY",""")
        val stockWalletId = createWallet("Listagem Ações", "STOCKS")
        createStock(stockWalletId, "RFIX3")

        val listed = holdings(walletId).single()
        assertEquals(Attributes("Banco Serrano", FundLiquidity.DAILY, FgcCoverage.TREASURY), listed.attributes())
        assertEquals(0, listed.daysSinceValueUpdate)

        val reported = report(walletId).single()
        assertEquals(Attributes("Banco Serrano", null, null), reported.attributes())
        assertNull(reported.valueUpdatedOn)
        assertNull(reported.daysSinceValueUpdate)

        val stock = holdings(stockWalletId).single()
        assertEquals(Attributes(null, null, null), stock.attributes())
        assertNull(stock.valueUpdatedOn)
        assertNull(stock.daysSinceValueUpdate)
    }

    @Test
    fun `the issuers endpoint lists the caller's distinct issuers sorted`() {
        val otherCookie = registerApproveAndLogin("emissores@investlog.local", "Sup3rSecret!")
        val otherWalletId = restTestClient.post()
            .uri("/private/v1/wallets")
            .header("Cookie", otherCookie)
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"De outra pessoa","kind":"FUNDS","currency":"BRL"}""")
            .exchange()
            .expectStatus().isCreated()
            .returnResult<WalletResponse>()
            .responseBody!!
            .id
        restTestClient.post()
            .uri("/private/v1/wallets/$otherWalletId/fund-holdings")
            .header("Cookie", otherCookie)
            .contentType(MediaType.APPLICATION_JSON)
            .body(fundBody("Fundo alheio", """"issuer":"Banco Alheio","""))
            .exchange()
            .expectStatus().isCreated()
        val walletId = createWallet("Emissores")
        listOf("Zeta Sugestão", "Alfa Sugestão", "Alfa Sugestão").forEachIndexed { index, issuer ->
            createFund(walletId, "Sugestão $index", """"issuer":"$issuer",""")
        }

        val issuers = get<List<String>>("/private/v1/holdings/issuers")

        assertEquals(listOf("Alfa Sugestão", "Zeta Sugestão"), issuers.filter { issuer -> issuer.endsWith("Sugestão") })
        assertEquals(false, "Banco Alheio" in issuers)
        assertEquals(
            listOf("Banco Alheio"),
            restTestClient.get()
                .uri("/private/v1/holdings/issuers")
                .header("Cookie", otherCookie)
                .exchange()
                .expectStatus().isOk()
                .returnResult<List<String>>()
                .responseBody,
        )
    }

    @Test
    fun `only updating the current value moves the value date`() {
        val walletId = createWallet("Data do valor")
        val destinationWalletId = createWallet("Data do valor destino")
        val fund = createFund(walletId, "CDB Datado")
        val source = createFund(walletId, "CDB Origem")
        val addedOn = today()
        assertEquals(addedOn, fund.valueUpdatedOn)
        assertEquals(0, fund.daysSinceValueUpdate)

        advanceDays(40)
        patch(walletId, fund.id, """{"frozen":true}""")
        patch(walletId, fund.id, """{"frozen":false}""")
        restTestClient.updateDetails(walletId, "fund", fund.id, "name" to "CDB Renomeado", "issuer" to "Banco Aurora")
            .expectStatus().isOk()
        post<Any>("/private/v1/wallets/$walletId/fund-holdings/${fund.id}/contributions", """{"contributionDate":"2025-02-01","amount":100}""")
        postCreated(
            "/private/v1/reinvestments",
            """{"sourceKind":"FUNDS","sourceHoldingId":"${source.id}","destinationKind":"FUNDS",
               "destinationHoldingId":"${fund.id}","reinvestmentDate":"2025-03-01","amount":50}""",
        )
        postCreated("/private/v1/wallets/$walletId/fund-holdings/${fund.id}/withdrawals", """{"resultDate":"2025-04-01","amount":100}""")
        val resultId = restTestClient.exitsOf(walletId, "fund", fund.id).single().id
        restTestClient.delete()
            .uri("/private/v1/wallets/$walletId/fund-holdings/${fund.id}/withdrawals/$resultId")
            .exchange()
            .expectStatus().isNoContent()

        assertEquals(addedOn, findFund(walletId, fund.id).valueUpdatedOn)
        assertEquals(40, findFund(walletId, fund.id).daysSinceValueUpdate)

        postCreated("/private/v1/wallets/$walletId/moves", """{"destinationWalletId":"$destinationWalletId","items":[{"holdingId":"${fund.id}"}]}""")
        assertEquals(addedOn, findFund(destinationWalletId, fund.id).valueUpdatedOn)

        val currentValue = findFund(destinationWalletId, fund.id).currentValue
        val updated = patch(destinationWalletId, fund.id, """{"currentValue":$currentValue}""")

        assertEquals(today(), updated.valueUpdatedOn)
        assertEquals(0, updated.daysSinceValueUpdate)
    }

    private fun today(): LocalDate = LocalDate.ofInstant(clock.instant(), ZoneId.of("America/Sao_Paulo"))

    private fun advanceDays(days: Long) = (clock as MutableClock).advance(Duration.ofDays(days))

    private fun FundHoldingResponse.attributes() = Attributes(issuer, liquidity, fgcCoverage)

    private fun HoldingRowResponse.attributes() = Attributes(issuer, liquidity, fgcCoverage)

    private data class HoldingsPage(val content: List<HoldingRowResponse>)


    private fun holdings(walletId: UUID): List<HoldingRowResponse> =
        get<HoldingsPage>("/private/v1/holdings?walletId=$walletId").content

    private fun report(walletId: UUID): List<HoldingRowResponse> = get("/private/v1/holdings/report?walletId=$walletId")

    private fun findFund(walletId: UUID, holdingId: UUID): FundHoldingResponse =
        get("/private/v1/wallets/$walletId/fund-holdings/$holdingId")

    private fun patch(walletId: UUID, holdingId: UUID, body: String): FundHoldingResponse = restTestClient.patch()
        .uri("/private/v1/wallets/$walletId/fund-holdings/$holdingId")
        .contentType(MediaType.APPLICATION_JSON)
        .body(body)
        .exchange()
        .expectStatus().isOk()
        .returnResult<FundHoldingResponse>()
        .responseBody!!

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

    private fun postCreated(uri: String, body: String) {
        restTestClient.post()
            .uri(uri)
            .contentType(MediaType.APPLICATION_JSON)
            .body(body)
            .exchange()
            .expectStatus().isCreated()
    }

    private fun createWallet(name: String, kind: String = "FUNDS"): UUID =
        post<WalletResponse>("/private/v1/wallets", """{"name":"Renda fixa $name","kind":"$kind","currency":"BRL"}""").id

    private fun fundBody(name: String, extraFields: String = "") =
        """{"typeId":"$fundTypeId","name":"$name",$extraFields"currentValue":1100.00,
           "contribution":{"contributionDate":"2025-01-10","amount":1000.00}}"""

    private fun createFund(walletId: UUID, name: String, extraFields: String = ""): FundHoldingResponse =
        post("/private/v1/wallets/$walletId/fund-holdings", fundBody(name, extraFields))

    private fun createStock(walletId: UUID, ticker: String) {
        val typeId = post<TypeResponse>("/private/v1/holding-types", """{"name":"Ação $ticker","kinds":["STOCKS"]}""").id
        postCreated(
            "/private/v1/wallets/$walletId/stock-holdings",
            """{"typeId":"$typeId","ticker":"$ticker","name":"Empresa $ticker","currentPrice":10.00,
               "lot":{"lotDate":"2025-01-15","quantity":10,"price":9.00}}""",
        )
    }

    private fun registerApproveAndLogin(email: String, password: String): String {
        postCreated("/private/v1/auth/register", """{"name":"Teste","email":"$email","password":"$password"}""")

        val targetId = (get<Map<String, Any?>>("/private/v1/users?size=200")["content"] as List<*>)
            .map { user -> user as Map<*, *> }
            .single { user -> user["email"] == email }["id"] as String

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
            .responseBody!!
            .secretKey

        val code = DefaultCodeGenerator().generate(secret, System.currentTimeMillis() / 1000L / 30L)

        return restTestClient.post()
            .uri("/private/v1/auth/totp/verify")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"$email","password":"$password","code":"$code"}""")
            .exchange()
            .expectStatus().isOk()
            .returnResult<SessionResponse>()
            .responseHeaders
            .getFirst("Set-Cookie")!!
            .substringBefore(";")
    }

    @TestConfiguration
    class FixedClockConfiguration {

        @Bean
        @Primary
        fun fixedIncomeTestClock(): Clock = MutableClock(Instant.parse("2026-12-22T01:30:00Z"))
    }
}
