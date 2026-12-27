package br.com.investlog.server

import br.com.investlog.server.auth.rest.payloads.SessionResponse
import br.com.investlog.server.auth.rest.payloads.TotpEnrollResponse
import br.com.investlog.server.currencyrates.rest.payloads.CurrencyCode
import br.com.investlog.server.cryptoholdings.rest.payloads.CryptoHoldingResponse
import br.com.investlog.server.fundholdings.rest.payloads.FundHoldingResponse
import br.com.investlog.server.jooq.finances.tables.references.CURRENCY_RATES
import br.com.investlog.server.jooq.finances.tables.references.HOLDINGS_OVERVIEW
import br.com.investlog.server.jooq.system.tables.references.USERS
import br.com.investlog.server.overview.rest.payloads.MonthSummaryResponse
import br.com.investlog.server.overview.rest.payloads.PortfolioSummaryResponse
import br.com.investlog.server.overview.rest.payloads.SeriesPointResponse
import br.com.investlog.server.shared.security.CurrentUser
import br.com.investlog.server.stockholdings.rest.payloads.StockHoldingResponse
import br.com.investlog.server.strategies.rest.payloads.StrategyResponse
import br.com.investlog.server.typelists.rest.payloads.HoldingTypeResponse
import br.com.investlog.server.typelists.rest.payloads.TypeResponse
import br.com.investlog.server.wallets.rest.payloads.WalletResponse
import org.springframework.data.domain.PageRequest
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import java.math.BigDecimal
import java.util.UUID
import kotlin.test.assertEquals

fun BaseIntegrationTest.exchange(
    method: HttpMethod,
    uri: String,
    body: String? = null,
    cookie: String? = null,
): RestTestClient.ResponseSpec {
    val request = apiClient.method(method).uri(uri)
    cookie?.let { request.header("Cookie", it) }

    return if (body == null) {
        request.exchange()
    } else {
        request.contentType(MediaType.APPLICATION_JSON).body(body).exchange()
    }
}

fun RestTestClient.ResponseSpec.expectDetail(detail: String) {
    expectBody().jsonPath("$.detail").isEqualTo(detail)
}

fun RestTestClient.ResponseSpec.expectErrors(vararg errors: String) {
    val problem = returnResult<Map<String, Any?>>().responseBody!!

    assertEquals(errors.sorted(), (problem["errors"] as List<*>).map { error -> error.toString() }.sorted())
}

fun BaseIntegrationTest.post(uri: String, body: String) {
    exchange(HttpMethod.POST, uri, body).expectStatus().isCreated()
}

internal inline fun <reified T : Any> BaseIntegrationTest.get(uri: String): T =
    exchange(HttpMethod.GET, uri).expectStatus().isOk().returnResult<T>().responseBody!!

internal inline fun <reified T : Any> BaseIntegrationTest.create(uri: String, body: String, cookie: String? = null): T =
    exchange(HttpMethod.POST, uri, body, cookie).expectStatus().isCreated().returnResult<T>().responseBody!!

fun BaseIntegrationTest.createWallet(
    name: String,
    kind: String = "stocks",
    currency: String = "BRL",
    cookie: String? = null,
): UUID = create<WalletResponse>(
    "/private/v1/wallets",
    """{"name":"$name","kind":"$kind","currency":"$currency"}""",
    cookie,
).id

fun BaseIntegrationTest.postHoldingType(name: String, kind: String): HoldingTypeResponse =
    create("/private/v1/holding-types", """{"name":"$name","kinds":["$kind"]}""")

fun BaseIntegrationTest.createHoldingType(name: String, kind: String): UUID =
    create<TypeResponse>("/private/v1/holding-types", """{"name":"$name","kinds":["$kind"]}""").id

fun BaseIntegrationTest.postSegment(name: String): TypeResponse =
    create("/private/v1/segments", """{"name":"$name"}""")

fun BaseIntegrationTest.postStockHolding(
    walletId: UUID,
    typeId: UUID,
    ticker: String,
    lotDate: String,
    quantity: String,
    price: String,
    currentPrice: String?,
    name: String? = null,
    segmentId: UUID? = null,
    cookie: String? = null,
): StockHoldingResponse = create(
    "/private/v1/wallets/$walletId/stock-holdings",
    jsonObject(
        "typeId" to typeId.quoted(),
        "segmentId" to segmentId?.quoted(),
        "ticker" to ticker.quoted(),
        "name" to name?.quoted(),
        "currentPrice" to currentPrice,
        "lot" to lotJson(lotDate, quantity, price),
    ),
    cookie,
)

fun BaseIntegrationTest.postCryptoHolding(
    walletId: UUID,
    ticker: String,
    lotDate: String,
    quantity: String,
    price: String,
    currentPrice: String?,
    name: String? = null,
    segmentId: UUID? = null,
    cookie: String? = null,
): CryptoHoldingResponse = create(
    "/private/v1/wallets/$walletId/crypto-holdings",
    jsonObject(
        "segmentId" to segmentId?.quoted(),
        "ticker" to ticker.quoted(),
        "name" to name?.quoted(),
        "currentPrice" to currentPrice,
        "lot" to lotJson(lotDate, quantity, price),
    ),
    cookie,
)

fun BaseIntegrationTest.postFundHolding(
    walletId: UUID,
    typeId: UUID,
    name: String,
    contributionDate: String,
    amount: String,
    currentValue: String?,
    maturityDate: String? = null,
    strategyClassId: UUID? = null,
    cookie: String? = null,
): FundHoldingResponse = create(
    "/private/v1/wallets/$walletId/fund-holdings",
    jsonObject(
        "typeId" to typeId.quoted(),
        "name" to name.quoted(),
        "maturityDate" to maturityDate?.quoted(),
        "strategyClassId" to strategyClassId?.quoted(),
        "currentValue" to currentValue,
        "contribution" to """{"contributionDate":"$contributionDate","amount":$amount}""",
    ),
    cookie,
)

fun BaseIntegrationTest.createFundHolding(
    walletId: UUID,
    typeId: UUID,
    name: String,
    contribution: String,
    currentValue: String,
): UUID = postFundHolding(walletId, typeId, name, "2024-01-10", contribution, currentValue).id

fun BaseIntegrationTest.postPricedStockHolding(
    walletId: UUID,
    typeId: UUID,
    ticker: String,
    price: BigDecimal,
): StockHoldingResponse =
    postStockHolding(walletId, typeId, ticker, "2024-01-15", "100", "$price", currentPrice = "$price", name = ticker)

fun BaseIntegrationTest.postPricedCryptoHolding(walletId: UUID, ticker: String, price: BigDecimal): CryptoHoldingResponse =
    postCryptoHolding(walletId, ticker, "2024-01-15", "1", "$price", currentPrice = "$price", name = ticker)

fun BaseIntegrationTest.addStockLot(walletId: UUID, holdingId: UUID, lotDate: String, quantity: String, price: String) =
    post("/private/v1/wallets/$walletId/stock-holdings/$holdingId/lots", lotJson(lotDate, quantity, price))

fun BaseIntegrationTest.stockHolding(walletId: UUID, holdingId: UUID): StockHoldingResponse =
    get("/private/v1/wallets/$walletId/stock-holdings/$holdingId")

fun BaseIntegrationTest.cryptoHolding(walletId: UUID, holdingId: UUID): CryptoHoldingResponse =
    get("/private/v1/wallets/$walletId/crypto-holdings/$holdingId")

fun BaseIntegrationTest.fundHolding(walletId: UUID, holdingId: UUID): FundHoldingResponse =
    get("/private/v1/wallets/$walletId/fund-holdings/$holdingId")

private data class WalletPage(val content: List<WalletResponse>)

fun BaseIntegrationTest.wallet(walletId: UUID): WalletResponse =
    get<WalletPage>("/private/v1/wallets?size=2000").content.single { wallet -> wallet.id == walletId }

fun BaseIntegrationTest.ledger(walletId: UUID): List<Map<*, *>> {
    val body = get<Map<String, Any?>>("/private/v1/wallets/$walletId/ledger?size=100")

    return (body["content"] as List<*>).map { row -> row as Map<*, *> }
}

fun BaseIntegrationTest.freeze(holdingUri: String) {
    exchange(HttpMethod.PATCH, holdingUri, """{"frozen":true}""").expectStatus().isOk()
}

fun BaseIntegrationTest.overview(): PortfolioSummaryResponse = get("/private/v1/overview")

fun BaseIntegrationTest.overviewSeries(): List<SeriesPointResponse> = get("/private/v1/overview/series")

fun BaseIntegrationTest.month(): MonthSummaryResponse = get("/private/v1/overview/month")

fun BaseIntegrationTest.cashOf(walletId: UUID): BigDecimal = wallet(walletId).cash

fun BaseIntegrationTest.status(method: HttpMethod, uri: String, body: String? = null): Int =
    exchange(method, uri, body).returnResult<String>().status.value()

fun BaseIntegrationTest.profileStatus(cookie: String): Int =
    exchange(HttpMethod.GET, "/private/v1/profile", cookie = cookie).returnResult<String>().status.value()

fun BaseIntegrationTest.withdrawFromFund(walletId: UUID, holdingId: UUID, amount: String) =
    post(
        "/private/v1/wallets/$walletId/fund-holdings/$holdingId/withdrawals",
        """{"resultDate":"2024-06-01","amount":$amount}""",
    )

fun BaseIntegrationTest.quantityOf(holdingId: UUID): BigDecimal =
    testDsl.select(HOLDINGS_OVERVIEW.QUANTITY)
        .from(HOLDINGS_OVERVIEW)
        .where(HOLDINGS_OVERVIEW.EXTERNAL_ID.eq(holdingId))
        .fetchSingle(HOLDINGS_OVERVIEW.QUANTITY)!!

fun BaseIntegrationTest.setUsdRate(rate: String) {
    testDsl.update(CURRENCY_RATES)
        .set(CURRENCY_RATES.RATE, BigDecimal(rate))
        .where(CURRENCY_RATES.CURRENCY_CODE.eq("USD"))
        .execute()
}

fun BaseIntegrationTest.usdRate(): BigDecimal =
    testCurrencyRates.findAll(PageRequest.of(0, 10)).content
        .single { it.currencyCode == CurrencyCode.USD }
        .rate

fun BaseIntegrationTest.createUser(email: String, status: CurrentUser.Status): Long {
    val userId = testUsers.createLocalUser(name = email.substringBefore("@"), email = email, passwordHash = "hash").id

    testDsl.update(USERS).set(USERS.STATUS, status.name).where(USERS.ID.eq(userId)).execute()

    return userId
}

fun BaseIntegrationTest.findStrategies(): List<StrategyResponse> = get("/private/v1/strategies")

fun BaseIntegrationTest.strategyClassName(strategyClassId: UUID): String =
    findStrategies().flatMap { strategy -> strategy.classes }.single { strategyClass -> strategyClass.id == strategyClassId }.name

fun BaseIntegrationTest.setConfiguration(key: String, value: String) {
    exchange(HttpMethod.PATCH, "/private/v1/configurations/$key", """{"value":"$value"}""").expectStatus().isOk()
}

fun BaseIntegrationTest.registerApproveAndLogin(email: String, password: String): String {
    post("/private/v1/auth/register", """{"name":"Teste","email":"$email","password":"$password"}""")

    val users = get<Map<String, Any?>>("/private/v1/users?size=200")["content"] as List<*>
    val userId = users.map { user -> user as Map<*, *> }.single { user -> user["email"] == email }["id"] as String

    exchange(HttpMethod.PATCH, "/private/v1/users/$userId/approve").expectStatus().isOk()

    return enrollAndLogin(email, password)
}

fun BaseIntegrationTest.enrollAndLogin(email: String, password: String): String {
    val secret = exchange(
        HttpMethod.POST,
        "/private/v1/auth/totp/enroll",
        """{"email":"$email","password":"$password"}""",
    )
        .expectStatus().isOk()
        .returnResult<TotpEnrollResponse>()
        .responseBody
        ?.secretKey
        ?: error("Enroll did not return a secret")

    return exchange(
        HttpMethod.POST,
        "/private/v1/auth/totp/verify",
        """{"email":"$email","password":"$password","code":"${currentTotpCode(secret)}"}""",
    )
        .expectStatus().isOk()
        .returnResult<SessionResponse>()
        .responseHeaders
        .getFirst("Set-Cookie")
        ?.substringBefore(";")
        ?: error("Verify did not set a session cookie")
}

private fun lotJson(lotDate: String, quantity: String, price: String) =
    """{"lotDate":"$lotDate","quantity":$quantity,"price":$price}"""

private fun Any.quoted() = "\"$this\""

private fun jsonObject(vararg fields: Pair<String, String?>): String = fields
    .filter { (_, value) -> value != null }
    .joinToString(",", "{", "}") { (name, value) -> "\"$name\":$value" }
