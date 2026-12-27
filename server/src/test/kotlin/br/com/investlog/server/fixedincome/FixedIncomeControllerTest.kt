package br.com.investlog.server.fixedincome

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.auth.rest.payloads.SessionResponse
import br.com.investlog.server.auth.rest.payloads.TotpEnrollResponse
import br.com.investlog.server.fixedincome.rest.payloads.FixedIncomeResponse
import br.com.investlog.server.fixedincome.rest.payloads.IssuerExposureResponse
import br.com.investlog.server.fundholdings.rest.payloads.FundHoldingResponse
import br.com.investlog.server.shared.security.MutableClock
import br.com.investlog.server.typelists.rest.payloads.TypeResponse
import br.com.investlog.server.wallets.rest.payloads.WalletResponse
import dev.samstevens.totp.code.DefaultCodeGenerator
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.MethodOrderer
import org.junit.jupiter.api.Order
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.api.TestMethodOrder
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation::class)
class FixedIncomeControllerTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    private lateinit var fundTypeId: UUID
    private lateinit var walletId: UUID

    @BeforeAll
    fun setup() {
        fundTypeId = post<TypeResponse>("/private/v1/holding-types", """{"name":"Renda fixa","kinds":["FUNDS"]}""").id
    }

    @Test
    @Order(1)
    fun `a user with no fund gets empty totals and the default limit`() {
        val summary = find()

        assertEquals("BRL", summary.currency)
        assertAmount("0", summary.netWorth)
        assertAmount("250000", summary.fgcLimit)
        assertTrue(summary.concentration.enabled)
        assertAmount("10", summary.concentration.limitPercentage)
        assertEquals(0, summary.withIssuer.issuerCount)
        assertEquals(0, summary.maturingIn12Months.fundCount)
        assertNull(summary.maturingIn12Months.nextMaturityDate)
        assertEquals(emptyList(), summary.issuers)
        assertEquals(emptyList(), summary.funds)
    }

    @Test
    @Order(2)
    fun `issuers group ignoring case and report coverage, excess and remaining amounts`() {
        walletId = createWallet("Carteira", "BRL")
        val secondWalletId = createWallet("Segunda", "BRL")
        createFund(walletId, "CDB grande", "200000", "Banco Aurora", "COVERED", "2027-01-15")
        createFund(secondWalletId, "CDB pequeno", "76050", "banco aurora", "COVERED", "2027-12-21")
        createFund(walletId, "Letra", "40000", "Banco Aurora", "NOT_COVERED", "2029-03-15")
        createFund(walletId, "Debênture", "92000", "Copasa", "NOT_COVERED", "2030-09-16")
        createFund(walletId, "Tesouro", "37300", "Tesouro Nacional", "TREASURY", "2027-12-22")
        createFund(walletId, "LCA", "20620", "Banco Serrano", "COVERED", "2026-12-21")
        createFund(walletId, "Sem cobertura informada", "6890", "Taesa", null, null)
        createFund(walletId, "Coberto sem emissor", "300000", null, "COVERED", "2026-12-15")
        createFund(walletId, "Sem valor", null, "Banco Aurora", "COVERED", "2027-02-01")

        val summary = find()

        assertEquals(listOf("Banco Aurora", "Copasa", "Tesouro Nacional", "Banco Serrano", "Taesa"), summary.issuers.map { it.issuer })
        val aurora = summary.issuer("Banco Aurora")
        assertEquals(3, aurora.fundCount)
        assertAmount("276050", aurora.coveredAmount)
        assertAmount("40000", aurora.notCoveredAmount)
        assertAmount("316050", aurora.totalAmount)
        assertAmount("26050", aurora.fgcExcessAmount)
        assertAmount("0", aurora.fgcRemainingAmount)
        val serrano = summary.issuer("Banco Serrano")
        assertAmount("0", serrano.fgcExcessAmount)
        assertAmount("229380", serrano.fgcRemainingAmount)
        val treasury = summary.issuer("Tesouro Nacional")
        assertTrue(treasury.treasury)
        assertAmount("0", treasury.coveredAmount)
        assertNull(treasury.fgcRemainingAmount)
        assertAmount("6890", summary.issuer("Taesa").totalAmount)
        assertNull(summary.issuer("Taesa").fgcRemainingAmount)

        assertAmount("472860", summary.withIssuer.amount)
        assertEquals(5, summary.withIssuer.issuerCount)
        assertEquals(7, summary.withIssuer.fundCount)
        assertAmount("270620", summary.covered.guaranteedAmount)
        assertAmount("26050", summary.covered.excessAmount)
        assertAmount("300000", summary.withoutIssuer.amount)
        assertEquals(1, summary.withoutIssuer.fundCount)
        assertAmount("276050", summary.maturingIn12Months.amount)
        assertEquals(2, summary.maturingIn12Months.fundCount)
        assertEquals(LocalDate.parse("2027-01-15"), summary.maturingIn12Months.nextMaturityDate)
        assertEquals(
            listOf("Coberto sem emissor", "LCA", "CDB grande", "CDB pequeno", "Tesouro", "Letra", "Debênture", "Sem cobertura informada"),
            summary.funds.map { fund -> fund.name },
        )
        assertEquals(25, summary.funds.single { fund -> fund.name == "CDB grande" }.daysToMaturity)
        assertTrue(summary.netWorth > summary.withIssuer.amount)
    }

    @Test
    @Order(3)
    fun `the concentration warning needs a share strictly above an enabled limit`() {
        val netWorth = find().netWorth
        val exactShare = BigDecimal("92000").multiply(BigDecimal("100")).divide(netWorth, 2, RoundingMode.CEILING)

        saveLimit(true, "1")
        assertTrue(find().issuer("Copasa").overConcentration)
        assertFalse(find().issuer("Banco Serrano").overConcentration)

        saveLimit(true, exactShare.toPlainString())
        assertFalse(find().issuer("Copasa").overConcentration)

        saveLimit(false, "1")
        val disabled = find()
        assertFalse(disabled.concentration.enabled)
        assertFalse(disabled.issuer("Copasa").overConcentration)
        assertTrue(disabled.issuer("Copasa").concentrationPercentage!! > BigDecimal.ONE)
    }

    @Test
    @Order(4)
    fun `a limit equal to the share does not warn`() {
        val cookie = registerApproveAndLogin("concentracao@investlog.local", "Sup3rSecret!")
        val ownWalletId = createWallet("Própria", "BRL", cookie)
        createFund(ownWalletId, "Metade A", "500", "Alfa", "NOT_COVERED", null, cookie)
        createFund(ownWalletId, "Metade B", "500", "Beta", "NOT_COVERED", null, cookie)
        val netWorth = find(cookie).netWorth
        val share = BigDecimal("50000").divide(netWorth, 2, RoundingMode.UNNECESSARY)

        saveLimit(true, share.toPlainString(), cookie)
        assertFalse(find(cookie).issuer("Alfa").overConcentration)

        saveLimit(true, share.subtract(BigDecimal("0.01")).toPlainString(), cookie)
        assertTrue(find(cookie).issuer("Alfa").overConcentration)
        assertEquals(listOf("Alfa", "Beta"), find(cookie).issuers.map { issuer -> issuer.issuer })
        assertEquals(2, find(cookie).funds.size)
    }

    @Test
    @Order(5)
    fun `amounts and the FGC ceiling follow the display currency`() {
        put("/private/v1/currency-rates/USD", """{"rate":5}""")
        val dollarWalletId = createWallet("Dólar", "USD")
        createFund(dollarWalletId, "Time deposit", "1000", "Foreign Bank", "NOT_COVERED", null)

        assertAmount("5000", find().issuer("Foreign Bank").totalAmount)

        restTestClient.patch()
            .uri("/private/v1/profile")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"preferredCurrency":"USD"}""")
            .exchange()
            .expectStatus().isOk()
        val inDollars = find()

        assertEquals("USD", inDollars.currency)
        assertAmount("50000", inDollars.fgcLimit)
        assertAmount("1000", inDollars.issuer("Foreign Bank").totalAmount)
        assertAmount("55210", inDollars.issuer("Banco Aurora").coveredAmount)
        assertAmount("5210", inDollars.issuer("Banco Aurora").fgcExcessAmount)
    }

    private fun assertAmount(expected: String, actual: BigDecimal?) {
        assertEquals(BigDecimal(expected).setScale(2), actual?.setScale(2, RoundingMode.HALF_UP))
    }

    private fun FixedIncomeResponse.issuer(name: String): IssuerExposureResponse = issuers.single { issuer -> issuer.issuer == name }

    private fun find(cookie: String? = null): FixedIncomeResponse = restTestClient.get()
        .uri("/private/v1/fixed-income")
        .headers { headers -> cookie?.let { headers.add("Cookie", it) } }
        .exchange()
        .expectStatus().isOk()
        .returnResult<FixedIncomeResponse>()
        .responseBody!!

    private fun saveLimit(enabled: Boolean, limit: String, cookie: String? = null) {
        put(
            "/private/v1/profile/notifications",
            """{"periodicReportFrequency":"DISABLED","monthEndReportEnabled":true,"frozenAlertEnabled":true,
               "frozenAlertMinimumGainPercentage":1,"maturityAlertEnabled":true,"maturityAlertDaysBefore":30,
               "concentrationAlertEnabled":$enabled,"concentrationAlertLimitPercentage":$limit}""",
            cookie,
        )
    }

    private fun put(uri: String, body: String, cookie: String? = null) {
        restTestClient.put()
            .uri(uri)
            .headers { headers -> cookie?.let { headers.add("Cookie", it) } }
            .contentType(MediaType.APPLICATION_JSON)
            .body(body)
            .exchange()
            .expectStatus().isOk()
    }

    private inline fun <reified T : Any> post(uri: String, body: String, cookie: String? = null): T = restTestClient.post()
        .uri(uri)
        .headers { headers -> cookie?.let { headers.add("Cookie", it) } }
        .contentType(MediaType.APPLICATION_JSON)
        .body(body)
        .exchange()
        .expectStatus().isCreated()
        .returnResult<T>()
        .responseBody!!

    private fun createWallet(name: String, currency: String, cookie: String? = null): UUID =
        post<WalletResponse>("/private/v1/wallets", """{"name":"$name","kind":"FUNDS","currency":"$currency"}""", cookie).id

    private fun createFund(
        walletId: UUID,
        name: String,
        currentValue: String?,
        issuer: String?,
        fgcCoverage: String?,
        maturityDate: String?,
        cookie: String? = null,
    ) {
        val optionalFields = listOfNotNull(
            currentValue?.let { value -> """"currentValue":$value,""" },
            issuer?.let { value -> """"issuer":"$value",""" },
            fgcCoverage?.let { value -> """"fgcCoverage":"$value",""" },
            maturityDate?.let { value -> """"maturityDate":"$value",""" },
        ).joinToString("")
        post<FundHoldingResponse>(
            "/private/v1/wallets/$walletId/fund-holdings",
            """{"typeId":"$fundTypeId","name":"$name",$optionalFields
               "contribution":{"contributionDate":"2025-01-10","amount":${currentValue ?: "100"}}}""",
            cookie,
        )
    }

    private fun registerApproveAndLogin(email: String, password: String): String {
        restTestClient.post()
            .uri("/private/v1/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Teste","email":"$email","password":"$password"}""")
            .exchange()
            .expectStatus().isCreated()

        val users = restTestClient.get()
            .uri("/private/v1/users?size=200")
            .exchange()
            .expectStatus().isOk()
            .returnResult<Map<String, Any?>>()
            .responseBody!!["content"] as List<*>
        val targetId = users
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
        fun fixedIncomeSummaryTestClock(): Clock = MutableClock(Instant.parse("2026-12-22T01:30:00Z"))
    }
}
