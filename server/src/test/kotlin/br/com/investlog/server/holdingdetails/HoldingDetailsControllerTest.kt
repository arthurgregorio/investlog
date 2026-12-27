package br.com.investlog.server.holdingdetails

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.create
import br.com.investlog.server.createHoldingType
import br.com.investlog.server.createWallet
import br.com.investlog.server.exchange
import br.com.investlog.server.get
import br.com.investlog.server.registerApproveAndLogin
import br.com.investlog.server.stockHolding
import br.com.investlog.server.cryptoholdings.rest.payloads.CryptoHoldingResponse
import br.com.investlog.server.expectDetail
import br.com.investlog.server.expectErrors
import br.com.investlog.server.fundholdings.rest.payloads.FundHoldingResponse
import br.com.investlog.server.stockholdings.rest.payloads.StockHoldingResponse
import br.com.investlog.server.strategies.rest.payloads.ClassHoldingResponse
import br.com.investlog.server.strategies.rest.payloads.StrategyResponse
import br.com.investlog.server.strategyClassName
import br.com.investlog.server.typelists.rest.payloads.TypeResponse
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class HoldingDetailsControllerTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    private lateinit var stockWalletId: UUID
    private lateinit var cryptoWalletId: UUID
    private lateinit var fundWalletId: UUID
    private lateinit var stockTypeId: UUID
    private lateinit var otherStockTypeId: UUID
    private lateinit var cryptoTypeId: UUID
    private lateinit var fundTypeId: UUID
    private lateinit var segmentId: UUID
    private lateinit var firstClassId: UUID
    private lateinit var secondClassId: UUID

    @BeforeAll
    fun setup() {
        stockWalletId = createWallet("Detalhes Ações", "STOCKS")
        cryptoWalletId = createWallet("Detalhes Cripto", "CRYPTO")
        fundWalletId = createWallet("Detalhes Fundos", "FUNDS")
        stockTypeId = createHoldingType("Detalhe ON", "STOCKS")
        otherStockTypeId = createHoldingType("Detalhe PN", "STOCKS")
        cryptoTypeId = createHoldingType("Detalhe Token", "CRYPTO")
        fundTypeId = createHoldingType("Detalhe CDB", "FUNDS")
        segmentId = create<TypeResponse>("/private/v1/segments", """{"name":"Detalhe Energia"}""").id
        val strategy = create<StrategyResponse>("/private/v1/strategies", """{"name":"Detalhes"}""")
        val classes = restTestClient.put()
            .uri("/private/v1/strategies/${strategy.id}/classes")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"classes":[{"name":"Primeira","targetPercentage":50},{"name":"Segunda","targetPercentage":50}]}""")
            .exchange()
            .expectStatus().isOk()
            .returnResult<StrategyResponse>()
            .responseBody!!
            .classes
        firstClassId = classes[0].id
        secondClassId = classes[1].id
    }

    @Test
    fun `replaces every detail of a stock and null clears the optional ones`() {
        val stock = createStock("DETA3")

        val changed = restTestClient.updateDetails(
            stockWalletId, "stock", stock.id,
            "name" to "  Nome Novo  ",
            "typeId" to otherStockTypeId,
            "segmentId" to segmentId,
            "strategyClassId" to firstClassId,
        ).expectStatus().isOk().returnResult<StockHoldingResponse>().responseBody!!

        assertEquals("Nome Novo", changed.name)
        assertEquals("DETA3", changed.ticker)
        assertEquals(otherStockTypeId, changed.typeId)
        assertEquals(segmentId, changed.segmentId)
        assertEquals(firstClassId, changed.strategyClassId)

        val cleared = restTestClient.updateDetails(stockWalletId, "stock", stock.id, "segmentId" to null, "strategyClassId" to null)
            .expectStatus().isOk().returnResult<StockHoldingResponse>().responseBody!!

        assertNull(cleared.segmentId)
        assertEquals("Não definida", strategyClassName(cleared.strategyClassId))
    }

    @Test
    fun `replaces every detail of a crypto and null clears its type`() {
        val crypto = createCrypto("DETC")

        val changed = restTestClient.updateDetails(
            cryptoWalletId, "crypto", crypto.id,
            "name" to "Moeda Nova",
            "typeId" to cryptoTypeId,
            "segmentId" to segmentId,
        ).expectStatus().isOk().returnResult<CryptoHoldingResponse>().responseBody!!

        assertEquals("Moeda Nova", changed.name)
        assertEquals(cryptoTypeId, changed.typeId)
        assertEquals(segmentId, changed.segmentId)

        val cleared = restTestClient.updateDetails(cryptoWalletId, "crypto", crypto.id, "typeId" to null, "segmentId" to null)
            .expectStatus().isOk().returnResult<CryptoHoldingResponse>().responseBody!!

        assertNull(cleared.typeId)
        assertNull(cleared.segmentId)
    }

    @Test
    fun `replaces every detail of a fund and null clears maturity, segment and fee rates`() {
        val fund = createFund("Fundo Detalhado")

        val changed = restTestClient.updateDetails(
            fundWalletId, "fund", fund.id,
            "name" to "Fundo Novo",
            "segmentId" to segmentId,
            "maturityDate" to "2030-05-18",
            "administrationFeeRate" to 1.5,
            "performanceFeeRate" to 20,
        ).expectStatus().isOk().returnResult<FundHoldingResponse>().responseBody!!

        assertEquals("Fundo Novo", changed.name)
        assertEquals(LocalDate.parse("2030-05-18"), changed.maturityDate)
        assertEquals(0, BigDecimal("1.5").compareTo(changed.administrationFeeRate))
        assertEquals(0, BigDecimal("20").compareTo(changed.performanceFeeRate))
        assertEquals(0, BigDecimal("1100").compareTo(changed.currentValue))

        val cleared = restTestClient.updateDetails(
            fundWalletId, "fund", fund.id,
            "segmentId" to null,
            "maturityDate" to null,
            "administrationFeeRate" to null,
            "performanceFeeRate" to null,
        ).expectStatus().isOk().returnResult<FundHoldingResponse>().responseBody!!

        assertNull(cleared.segmentId)
        assertNull(cleared.maturityDate)
        assertNull(cleared.administrationFeeRate)
        assertNull(cleared.performanceFeeRate)
    }

    @Test
    fun `refuses a blank or over-long name on edit and accepts 100 characters with spaces around them`() {
        val holdings = listOf(
            Triple(stockWalletId, "stock", createStock("NOME3").id),
            Triple(cryptoWalletId, "crypto", createCrypto("NOMEC").id),
            Triple(fundWalletId, "fund", createFund("Fundo Nome").id),
        )

        holdings.forEach { (walletId, kind, holdingId) ->
            val blankName = if (kind == "fund") "O nome do fundo é obrigatório" else "nome é obrigatório"
            listOf(
                "" to blankName,
                "   " to blankName,
                "a".repeat(101) to "nome deve ter no máximo 100 caracteres",
            ).forEach { (name, error) ->
                restTestClient.updateDetails(walletId, kind, holdingId, "name" to name).expectStatus().isBadRequest()
                    .expectErrors(error)
            }
            restTestClient.updateDetails(walletId, kind, holdingId, "name" to "  ${"a".repeat(100)}  ")
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.name").isEqualTo("a".repeat(100))
        }
    }

    @Test
    fun `refuses an over-long name on create and falls back to the ticker for a blank stock or crypto name`() {
        val longName = "a".repeat(101)

        postStock("LONG3", longName).expectStatus().isBadRequest()
            .expectErrors("nome deve ter no máximo 100 caracteres")
        postCrypto("LONGC", longName).expectStatus().isBadRequest()
            .expectErrors("nome deve ter no máximo 100 caracteres")
        postFund(longName).expectStatus().isBadRequest()
            .expectErrors("nome deve ter no máximo 100 caracteres")
        postFund("   ").expectStatus().isBadRequest()
            .expectErrors("O nome do fundo é obrigatório")

        assertEquals("VAZI3", createStock("VAZI3", "   ").name)
        assertEquals("VAZIC", createCrypto("VAZIC", "").name)
        assertEquals("Aparado", createFund("  Aparado  ").name)
    }

    @Test
    fun `a request with one invalid field changes nothing`() {
        val stock = createStock("ATOM3")
        val fundType = fundTypeId

        listOf(
            "strategyClassId" to UUID.randomUUID(),
            "segmentId" to UUID.randomUUID(),
            "typeId" to UUID.randomUUID(),
        ).forEach { invalid ->
            restTestClient.updateDetails(
                stockWalletId, "stock", stock.id,
                "name" to "Não Deve Gravar",
                "strategyClassId" to firstClassId,
                invalid,
            ).expectStatus().isNotFound()
        }
        restTestClient.updateDetails(stockWalletId, "stock", stock.id, "name" to "Não Deve Gravar", "typeId" to fundType)
            .expectStatus().isBadRequest()
            .expectDetail("Tipo não se aplica a este tipo de carteira")

        assertEquals(stock, findStock(stock.id))
    }

    @Test
    fun `an unchanged class keeps the target percentage and a new one resets it`() {
        val stock = createStock("META3", strategyClassId = firstClassId)
        createStock("META4", strategyClassId = firstClassId)
        putTarget(firstClassId, stock.id, 40)

        restTestClient.updateDetails(stockWalletId, "stock", stock.id, "name" to "Renomeada").expectStatus().isOk()

        assertEquals(0, BigDecimal("40").compareTo(classHolding(firstClassId, stock.id).targetPercentage))

        restTestClient.updateDetails(stockWalletId, "stock", stock.id, "strategyClassId" to secondClassId)
            .expectStatus().isOk()

        assertNull(classHolding(secondClassId, stock.id).targetPercentage)
    }

    @Test
    fun `another user's holding and class are refused`() {
        val stock = createStock("ALHE3")
        val cookie = registerApproveAndLogin("details-other@example.com", "Senha123")
        val otherClassId = restTestClient.get()
            .uri("/private/v1/strategies")
            .header("Cookie", cookie)
            .exchange()
            .expectStatus().isOk()
            .returnResult<List<StrategyResponse>>()
            .responseBody!!
            .single().classes.single().id

        restTestClient.put()
            .uri("/private/v1/wallets/$stockWalletId/stock-holdings/${stock.id}/details")
            .header("Cookie", cookie)
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Invadida","typeId":"$stockTypeId"}""")
            .exchange()
            .expectStatus().isNotFound()
        restTestClient.updateDetails(stockWalletId, "stock", stock.id, "name" to "Invadida", "strategyClassId" to otherClassId)
            .expectStatus().isNotFound()

        assertEquals(stock, findStock(stock.id))
    }

    @Test
    fun `patch cannot change a name or a ticker and still sets the price`() {
        val stock = createStock("PATC3")
        val crypto = createCrypto("PATCC")
        val body = """{"name":"Outro","ticker":"OUTR3","typeId":"$otherStockTypeId","currentPrice":99.00}"""

        patch("/private/v1/wallets/$stockWalletId/stock-holdings/${stock.id}", body)
        patch("/private/v1/wallets/$cryptoWalletId/crypto-holdings/${crypto.id}", body)

        val patchedStock = findStock(stock.id)
        val patchedCrypto = get<CryptoHoldingResponse>("/private/v1/wallets/$cryptoWalletId/crypto-holdings/${crypto.id}")
        assertEquals(Triple(stock.name, stock.ticker, stock.typeId), Triple(patchedStock.name, patchedStock.ticker, patchedStock.typeId))
        assertEquals(Triple(crypto.name, crypto.ticker, crypto.typeId), Triple(patchedCrypto.name, patchedCrypto.ticker, patchedCrypto.typeId))
        assertEquals(0, BigDecimal("99").compareTo(patchedStock.currentPrice))
        assertEquals(0, BigDecimal("99").compareTo(patchedCrypto.currentPrice))
    }

    private fun postStock(ticker: String, name: String, strategyClassId: UUID? = null): RestTestClient.ResponseSpec {
        val strategyClass = strategyClassId?.let { classId -> """"strategyClassId":"$classId",""" }.orEmpty()
        return exchange(
            HttpMethod.POST,
            "/private/v1/wallets/$stockWalletId/stock-holdings",
            """{"typeId":"$stockTypeId","ticker":"$ticker","name":"$name",$strategyClass"lot":{"lotDate":"2024-01-15","quantity":10,"price":9.00}}""",
        )
    }

    private fun postCrypto(ticker: String, name: String): RestTestClient.ResponseSpec = exchange(
        HttpMethod.POST,
        "/private/v1/wallets/$cryptoWalletId/crypto-holdings",
        """{"ticker":"$ticker","name":"$name","lot":{"lotDate":"2024-01-15","quantity":1,"price":90.00}}""",
    )

    private fun postFund(name: String): RestTestClient.ResponseSpec = exchange(
        HttpMethod.POST,
        "/private/v1/wallets/$fundWalletId/fund-holdings",
        """{"typeId":"$fundTypeId","name":"$name","currentValue":1100.00,"contribution":{"contributionDate":"2024-01-10","amount":1000.00}}""",
    )

    private fun createStock(ticker: String, name: String = "Empresa", strategyClassId: UUID? = null): StockHoldingResponse =
        postStock(ticker, name, strategyClassId).expectStatus().isCreated().returnResult<StockHoldingResponse>().responseBody!!

    private fun createCrypto(ticker: String, name: String = "Moeda"): CryptoHoldingResponse =
        postCrypto(ticker, name).expectStatus().isCreated().returnResult<CryptoHoldingResponse>().responseBody!!

    private fun createFund(name: String): FundHoldingResponse =
        postFund(name).expectStatus().isCreated().returnResult<FundHoldingResponse>().responseBody!!

    private fun findStock(holdingId: UUID): StockHoldingResponse = stockHolding(stockWalletId, holdingId)

    private fun classHolding(classId: UUID, holdingId: UUID): ClassHoldingResponse =
        get<List<ClassHoldingResponse>>("/private/v1/strategy-classes/$classId/holdings")
            .single { holding -> holding.id == holdingId }

    private fun putTarget(classId: UUID, holdingId: UUID, targetPercentage: Int) {
        exchange(
            HttpMethod.PUT,
            "/private/v1/strategy-classes/$classId/targets",
            """{"targets":[{"kind":"STOCKS","holdingId":"$holdingId","targetPercentage":$targetPercentage}]}""",
        ).expectStatus().isOk()
    }

    private fun patch(uri: String, body: String) {
        exchange(HttpMethod.PATCH, uri, body).expectStatus().isOk()
    }
}
