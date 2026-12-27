package br.com.investlog.server.strategies

import br.com.investlog.server.create
import br.com.investlog.server.createHoldingType
import br.com.investlog.server.createWallet
import br.com.investlog.server.findStrategies
import br.com.investlog.server.strategyClassName
import br.com.investlog.server.get
import br.com.investlog.server.holdingdetails.putDetails
import br.com.investlog.server.holdingdetails.updateDetails
import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.cryptoholdings.rest.payloads.CryptoHoldingResponse
import br.com.investlog.server.expectDetail
import br.com.investlog.server.expectErrors
import br.com.investlog.server.fundholdings.rest.payloads.FundHoldingResponse
import br.com.investlog.server.jooq.finances.tables.references.STRATEGIES
import br.com.investlog.server.jooq.finances.tables.references.WALLETS
import br.com.investlog.server.registerApproveAndLogin
import br.com.investlog.server.stockholdings.rest.payloads.StockHoldingResponse
import br.com.investlog.server.strategies.rest.payloads.ClassHoldingResponse
import br.com.investlog.server.strategies.rest.payloads.StrategyResponse
import br.com.investlog.server.strategies.rest.payloads.StrategyAllocationResponse
import br.com.investlog.server.get
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import java.math.BigDecimal
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class StrategyControllerTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    private lateinit var stockWalletId: UUID
    private lateinit var cryptoWalletId: UUID
    private lateinit var fundWalletId: UUID
    private lateinit var stockTypeId: UUID
    private lateinit var fundTypeId: UUID

    private lateinit var longTermId: UUID
    private lateinit var brazilClassId: UUID
    private lateinit var abroadClassId: UUID
    private lateinit var petr4: StockHoldingResponse
    private lateinit var vale3: StockHoldingResponse
    private lateinit var itub4: StockHoldingResponse

    @BeforeAll
    fun setup() {
        stockTypeId = createHoldingType("Ação Estratégia", "STOCKS")
        fundTypeId = createHoldingType("Fundo Estratégia", "FUNDS")
    }

    @BeforeEach
    fun startFromAnEmptyPortfolio() {
        testDsl.truncate(WALLETS).cascade().execute()
        testDsl.deleteFrom(STRATEGIES).where(STRATEGIES.IS_DEFAULT.eq(false)).execute()
        stockWalletId = createWallet("Ações Estratégia", "stocks")
        cryptoWalletId = createWallet("Cripto Estratégia", "crypto")
        fundWalletId = createWallet("Fundos Estratégia", "funds")
    }

    @Test
    fun `every user starts with Sem estrategia and its Nao definida class`() {
        val strategies = findStrategies()

        val default = strategies.single()
        assertEquals("Sem estratégia", default.name)
        assertTrue(default.default)
        assertEquals(listOf("Não definida"), default.classes.map { strategyClass -> strategyClass.name })
        assertNull(default.classes.single().targetPercentage)
        assertTrue(default.classes.single().default)
    }

    @Test
    fun `a new holding lands in Nao definida`() {
        petr4 = createStock("PETR4")

        assertEquals("Sem estratégia", petr4.strategyName)
        assertEquals("Não definida", strategyClassName(petr4.strategyClassId))
        assertEquals(1, findStrategies().single { strategy -> strategy.default }.holdingCount)
    }

    @Test
    fun `creates a strategy with no classes and refuses a duplicate name`() {
        val created = restTestClient.post()
            .uri("/private/v1/strategies")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"  Longo prazo  "}""")
            .exchange()
            .expectStatus().isCreated()
            .returnResult<StrategyResponse>()
            .responseBody!!

        assertEquals("Longo prazo", created.name)
        assertEquals(false, created.default)
        assertTrue(created.classes.isEmpty())

        restTestClient.post()
            .uri("/private/v1/strategies")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Longo prazo"}""")
            .exchange()
            .expectStatus().isEqualTo(HttpStatus.CONFLICT)

        restTestClient.post()
            .uri("/private/v1/strategies")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":""}""")
            .exchange()
            .expectStatus().isBadRequest()
            .expectErrors("O nome da estratégia é obrigatório")
    }

    @Test
    fun `the default strategy cannot be renamed, deleted or given classes`() {
        val defaultId = findStrategies().single { strategy -> strategy.default }.id

        restTestClient.patch()
            .uri("/private/v1/strategies/$defaultId")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Outra"}""")
            .exchange()
            .expectStatus().isBadRequest()
            .expectDetail("A estratégia padrão não pode ser renomeada")

        restTestClient.delete()
            .uri("/private/v1/strategies/$defaultId")
            .exchange()
            .expectStatus().isBadRequest()
            .expectDetail("A estratégia padrão não pode ser excluída")

        putClasses(defaultId, """[{"name":"Ações","targetPercentage":100}]""").expectStatus().isBadRequest()
            .expectDetail("A estratégia padrão não tem classes editáveis")
    }

    @Test
    fun `refuses class targets that do not add up to 100, repeated names and unknown classes`() {
        longTermId = createStrategy()

        putClasses(longTermId, """[{"name":"Ações Brasil","targetPercentage":55},{"name":"Exterior","targetPercentage":40}]""")
            .expectStatus().isBadRequest()
            .expectBody()
            .jsonPath("$.detail").isEqualTo("As metas das classes precisam somar 100% (soma: 95%)")

        putClasses(longTermId, """[{"name":"Exterior","targetPercentage":50},{"name":"exterior","targetPercentage":50}]""")
            .expectStatus().isBadRequest()
            .expectDetail("Há classes com o mesmo nome: Exterior")

        putClasses(longTermId, """[{"id":"${UUID.randomUUID()}","name":"Exterior","targetPercentage":100}]""")
            .expectStatus().isNotFound()

        putClasses(longTermId, "[]").expectStatus().isBadRequest()
            .expectDetail("As metas das classes precisam somar 100% (soma: 0%)")

        putClasses(longTermId, """[{"name":" ","targetPercentage":100}]""")
            .expectStatus().isBadRequest()
            .expectBody()
            .jsonPath("$.title").isEqualTo("Erro de validação")
            .jsonPath("$.errors").isEqualTo(listOf("O nome da classe é obrigatório"))
    }

    @Test
    fun `saves classes whose targets add up to 100 in the order given`() {
        longTermId = createStrategy()

        val strategy = putClasses(longTermId, """[{"name":"Ações Brasil","targetPercentage":60},{"name":"Exterior","targetPercentage":40}]""")
            .expectStatus().isOk()
            .returnResult<StrategyResponse>()
            .responseBody!!

        assertEquals(listOf("Ações Brasil", "Exterior"), strategy.classes.map { strategyClass -> strategyClass.name })
        assertEquals(listOf(0, 1), strategy.classes.map { strategyClass -> strategyClass.position })
        assertEquals(0, BigDecimal("60").compareTo(strategy.classes[0].targetPercentage))
    }

    @Test
    fun `a holding can be created straight into a class of any kind`() {
        createLongTermStrategy()

        vale3 = createStock("VALE3", brazilClassId)
        assertEquals("Longo prazo", vale3.strategyName)
        assertEquals("Ações Brasil", strategyClassName(vale3.strategyClassId))

        val bitcoin = createBitcoin(abroadClassId)
        assertEquals("Exterior", strategyClassName(bitcoin.strategyClassId))

        val fund = createFund(abroadClassId)
        assertEquals("Exterior", strategyClassName(fund.strategyClassId))

        restTestClient.post()
            .uri("/private/v1/wallets/$stockWalletId/stock-holdings")
            .contentType(MediaType.APPLICATION_JSON)
            .body(stockBody("WEGE3", UUID.randomUUID()))
            .exchange()
            .expectStatus().isNotFound()
    }

    @Test
    fun `moves one holding through its details request, for every kind`() {
        createLongTermStrategy()
        petr4 = createStock("PETR4")
        createBitcoin(abroadClassId)
        createFund(abroadClassId)

        petr4 = restTestClient.updateDetails(stockWalletId, "stock", petr4.id, "strategyClassId" to brazilClassId)
            .expectStatus().isOk()
            .returnResult<StockHoldingResponse>()
            .responseBody!!
        assertEquals("Ações Brasil", strategyClassName(petr4.strategyClassId))

        val bitcoinId = classHoldings(abroadClassId).single { holding -> holding.kind == "CRYPTO" }.id
        restTestClient.updateDetails(cryptoWalletId, "crypto", bitcoinId, "strategyClassId" to brazilClassId)
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.strategyClassId").isEqualTo(brazilClassId.toString())

        val fundId = classHoldings(abroadClassId).single { holding -> holding.kind == "FUNDS" }.id
        restTestClient.updateDetails(fundWalletId, "fund", fundId, "strategyClassId" to brazilClassId)
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.strategyClassId").isEqualTo(brazilClassId.toString())

        listOf("stock" to stockWalletId, "crypto" to cryptoWalletId, "fund" to fundWalletId).forEach { (kind, walletId) ->
            restTestClient.putDetails(
                walletId,
                kind,
                UUID.randomUUID(),
                mapOf("name" to "Ativo", "typeId" to fundTypeId, "strategyClassId" to brazilClassId),
            )
                .expectStatus().isNotFound()
        }
    }

    @Test
    fun `moves many holdings at once and lists a class's holdings`() {
        createLongTermStrategy()
        createStock("PETR4", brazilClassId)
        createStock("VALE3", brazilClassId)
        createBitcoin(brazilClassId)
        createFund(brazilClassId)
        itub4 = createStock("ITUB4")
        val crypto = classHoldings(brazilClassId).single { holding -> holding.kind == "CRYPTO" }
        val fund = classHoldings(brazilClassId).single { holding -> holding.kind == "FUNDS" }

        restTestClient.post()
            .uri("/private/v1/strategy-classes/$abroadClassId/holdings")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"holdings":[{"kind":"STOCKS","id":"${itub4.id}"},{"kind":"CRYPTO","id":"${crypto.id}"},{"kind":"FUNDS","id":"${fund.id}"}]}""")
            .exchange()
            .expectStatus().isNoContent()

        assertEquals(setOf("ITUB4", "BTC", "Tesouro IPCA+"), classHoldings(abroadClassId).map { holding -> holding.ticker ?: holding.name }.toSet())
        assertEquals(setOf("PETR4", "VALE3"), classHoldings(brazilClassId).map { holding -> holding.ticker }.toSet())

        restTestClient.post()
            .uri("/private/v1/strategy-classes/$abroadClassId/holdings")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"holdings":[{"kind":"STOCKS","id":"${UUID.randomUUID()}"}]}""")
            .exchange()
            .expectStatus().isNotFound()

        restTestClient.post()
            .uri("/private/v1/strategy-classes/$abroadClassId/holdings")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"holdings":[]}""")
            .exchange()
            .expectStatus().isBadRequest()
            .expectErrors("Selecione ao menos um investimento")
    }

    @Test
    fun `typed holding targets leave the rest to the blanks`() {
        createLongTermStrategy()
        petr4 = createStock("PETR4", brazilClassId)
        createStock("VALE3", brazilClassId)

        val holdings = putTargets(brazilClassId, """[{"kind":"STOCKS","holdingId":"${petr4.id}","targetPercentage":30}]""")
            .expectStatus().isOk()
            .returnResult<List<ClassHoldingResponse>>()
            .responseBody!!

        val petr4Target = holdings.single { holding -> holding.ticker == "PETR4" }
        val vale3Target = holdings.single { holding -> holding.ticker == "VALE3" }
        assertEquals(0, BigDecimal("30").compareTo(petr4Target.targetPercentage))
        assertNull(vale3Target.targetPercentage)
        val allocation = get<StrategyAllocationResponse>("/private/v1/strategies/$longTermId/allocation")
        val vale3Allocation = allocation.classes.single { strategyClass -> strategyClass.id == brazilClassId }
            .holdings.single { holding -> holding.ticker == "VALE3" }
        assertEquals(0, BigDecimal("70").compareTo(vale3Allocation.targetPercentage))

        val brazil = findStrategies().single { strategy -> strategy.id == longTermId }.classes.single { strategyClass -> strategyClass.id == brazilClassId }
        assertEquals(2, brazil.holdingCount)
        assertEquals(1, brazil.typedCount)
        assertEquals(0, BigDecimal("30").compareTo(brazil.typedPercentageSum))
        assertEquals(0, BigDecimal("70").compareTo(brazil.blankSharePercentage))
    }

    @Test
    fun `refuses holding targets over 100, a fully typed class off 100, Nao definida and holdings outside the class`() {
        createLongTermStrategy()
        petr4 = createStock("PETR4", brazilClassId)
        vale3 = createStock("VALE3", brazilClassId)
        itub4 = createStock("ITUB4", abroadClassId)

        putTargets(brazilClassId, """[{"kind":"STOCKS","holdingId":"${petr4.id}","targetPercentage":60},{"kind":"STOCKS","holdingId":"${vale3.id}","targetPercentage":60}]""")
            .expectStatus().isBadRequest()
            .expectDetail("As metas dos investimentos passam de 100% da classe (soma: 120%)")

        putTargets(brazilClassId, """[{"kind":"STOCKS","holdingId":"${petr4.id}","targetPercentage":30},{"kind":"STOCKS","holdingId":"${vale3.id}","targetPercentage":30}]""")
            .expectStatus().isBadRequest()
            .expectDetail("Quando todos os investimentos têm meta, elas precisam somar 100% da classe (soma: 60%)")

        putTargets(brazilClassId, """[{"kind":"STOCKS","holdingId":"${itub4.id}","targetPercentage":30}]""")
            .expectStatus().isNotFound()

        val undefinedClassId = findStrategies().single { strategy -> strategy.default }.classes.single().id
        putTargets(undefinedClassId, "[]").expectStatus().isBadRequest()
            .expectDetail("Não definida não tem metas")

        putTargets(brazilClassId, """[{"kind":"STOCKS","holdingId":"${petr4.id}","targetPercentage":101}]""")
            .expectStatus().isBadRequest()
            .expectBody()
            .jsonPath("$.title").isEqualTo("Erro de validação")
            .jsonPath("$.errors").isEqualTo(listOf("A meta deve estar entre 0 e 100"))
    }

    @Test
    fun `the holdings list carries each holding's strategy and class`() {
        createLongTermStrategy()
        createStock("VALE3", brazilClassId)

        restTestClient.get()
            .uri("/private/v1/holdings?kind=STOCKS&size=50")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.content[?(@.ticker == 'VALE3')].strategyName").isEqualTo("Longo prazo")
            .jsonPath("$.content[?(@.ticker == 'VALE3')].strategyClassId").isEqualTo(brazilClassId.toString())
    }

    @Test
    fun `removing a class sends its holdings back to Nao definida while renamed classes keep theirs`() {
        createPortfolioAcrossClasses()

        val strategy = putClasses(longTermId, """[{"id":"$brazilClassId","name":"Exterior","targetPercentage":100}]""")
            .expectStatus().isOk()
            .returnResult<StrategyResponse>()
            .responseBody!!

        assertEquals(listOf("Exterior"), strategy.classes.map { strategyClass -> strategyClass.name })
        assertEquals(brazilClassId, strategy.classes.single().id)
        assertEquals(2, strategy.classes.single().holdingCount)

        val undefined = findStrategies().single { strategy -> strategy.default }.classes.single()
        assertEquals(3, undefined.holdingCount)
        assertEquals(setOf("ITUB4", "BTC", "Tesouro IPCA+"), classHoldings(undefined.id).map { holding -> holding.ticker ?: holding.name }.toSet())
    }

    @Test
    fun `renames a strategy and deleting it returns its holdings to Nao definida without targets`() {
        createPortfolioAcrossClasses()

        restTestClient.patch()
            .uri("/private/v1/strategies/$longTermId")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Aposentadoria"}""")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.name").isEqualTo("Aposentadoria")

        restTestClient.delete()
            .uri("/private/v1/strategies/$longTermId")
            .exchange()
            .expectStatus().isNoContent()

        val strategies = findStrategies()
        assertEquals(listOf("Sem estratégia"), strategies.map { strategy -> strategy.name })
        val undefinedHoldings = classHoldings(strategies.single().classes.single().id)
        assertEquals(5, undefinedHoldings.size)
        assertTrue(undefinedHoldings.all { holding -> holding.targetPercentage == null })

        restTestClient.delete()
            .uri("/private/v1/strategies/$longTermId")
            .exchange()
            .expectStatus().isNotFound()
    }

    @Test
    fun `another user gets their own default strategy and cannot reach this user's classes`() {
        petr4 = createStock("PETR4")
        val cookie = registerApproveAndLogin("strategies-reader@example.com", "Senha123")
        val undefinedClassId = findStrategies().single().classes.single().id

        val otherStrategies = restTestClient.get()
            .uri("/private/v1/strategies")
            .header("Cookie", cookie)
            .exchange()
            .expectStatus().isOk()
            .returnResult<List<StrategyResponse>>()
            .responseBody!!
        assertEquals(listOf("Sem estratégia"), otherStrategies.map { strategy -> strategy.name })
        assertTrue(otherStrategies.single().classes.single().id != undefinedClassId)

        restTestClient.get()
            .uri("/private/v1/strategy-classes/$undefinedClassId/holdings")
            .header("Cookie", cookie)
            .exchange()
            .expectStatus().isNotFound()

        restTestClient.post()
            .uri("/private/v1/strategy-classes/${otherStrategies.single().classes.single().id}/holdings")
            .header("Cookie", cookie)
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"holdings":[{"kind":"STOCKS","id":"${petr4.id}"}]}""")
            .exchange()
            .expectStatus().isNotFound()
    }

    private fun createStrategy(): UUID =
        create<StrategyResponse>("/private/v1/strategies", """{"name":"Longo prazo"}""").id

    private fun createLongTermStrategy() {
        longTermId = createStrategy()

        val strategy = putClasses(longTermId, """[{"name":"Ações Brasil","targetPercentage":60},{"name":"Exterior","targetPercentage":40}]""")
            .expectStatus().isOk()
            .returnResult<StrategyResponse>()
            .responseBody!!

        brazilClassId = strategy.classes[0].id
        abroadClassId = strategy.classes[1].id
    }

    private fun createPortfolioAcrossClasses() {
        createLongTermStrategy()
        petr4 = createStock("PETR4", brazilClassId)
        createStock("VALE3", brazilClassId)
        createStock("ITUB4", abroadClassId)
        createBitcoin(abroadClassId)
        createFund(abroadClassId)
        putTargets(brazilClassId, """[{"kind":"STOCKS","holdingId":"${petr4.id}","targetPercentage":30}]""")
            .expectStatus().isOk()
    }

    private fun createBitcoin(strategyClassId: UUID): CryptoHoldingResponse = create(
        "/private/v1/wallets/$cryptoWalletId/crypto-holdings",
        """{"ticker":"BTC","strategyClassId":"$strategyClassId","lot":{"lotDate":"2024-01-01","quantity":0.5,"price":42000.00}}""",
    )

    private fun createFund(strategyClassId: UUID): FundHoldingResponse = create(
        "/private/v1/wallets/$fundWalletId/fund-holdings",
        """{"typeId":"$fundTypeId","name":"Tesouro IPCA+","strategyClassId":"$strategyClassId","contribution":{"contributionDate":"2024-01-10","amount":5000.00}}""",
    )

    private fun classHoldings(classId: UUID): List<ClassHoldingResponse> =
        get("/private/v1/strategy-classes/$classId/holdings")

    private fun putClasses(strategyId: UUID, classes: String) =
        restTestClient.put()
            .uri("/private/v1/strategies/$strategyId/classes")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"classes":$classes}""")
            .exchange()

    private fun putTargets(classId: UUID, targets: String) =
        restTestClient.put()
            .uri("/private/v1/strategy-classes/$classId/targets")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"targets":$targets}""")
            .exchange()

    private fun stockBody(ticker: String, strategyClassId: UUID?): String {
        val strategyClass = strategyClassId?.let { classId -> ""","strategyClassId":"$classId"""" } ?: ""
        return """{"typeId":"$stockTypeId","ticker":"$ticker","currentPrice":38.50$strategyClass,"lot":{"lotDate":"2024-01-15","quantity":100,"price":35.00}}"""
    }

    private fun createStock(ticker: String, strategyClassId: UUID? = null): StockHoldingResponse =
        create("/private/v1/wallets/$stockWalletId/stock-holdings", stockBody(ticker, strategyClassId))
}
