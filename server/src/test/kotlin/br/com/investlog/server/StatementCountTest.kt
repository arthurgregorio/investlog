package br.com.investlog.server

import br.com.investlog.server.auth.rest.payloads.SessionResponse
import br.com.investlog.server.auth.rest.payloads.TotpEnrollResponse
import br.com.investlog.server.fundholdings.rest.payloads.FundHoldingResponse
import br.com.investlog.server.shared.security.UserRepository
import br.com.investlog.server.stockholdings.rest.payloads.StockHoldingResponse
import br.com.investlog.server.strategies.rest.payloads.StrategyResponse
import br.com.investlog.server.typelists.rest.payloads.TypeResponse
import br.com.investlog.server.wallets.rest.payloads.WalletResponse
import br.com.investlog.server.walletsnapshots.services.WalletSnapshotService
import dev.samstevens.totp.code.DefaultCodeGenerator
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import java.time.LocalDate
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@Import(StatementCountingConfiguration::class)
class StatementCountTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    @Autowired
    lateinit var statementCounter: StatementCounter

    @Autowired
    lateinit var walletSnapshotService: WalletSnapshotService

    @Autowired
    lateinit var userRepository: UserRepository

    lateinit var stockTypeId: UUID
    lateinit var fundTypeId: UUID

    private var sequence = 0

    @BeforeAll
    fun setup() {
        stockTypeId = createHoldingType("Contagem Ação", "STOCKS")
        fundTypeId = createHoldingType("Contagem Fundo", "FUNDS")
    }

    @Test
    fun `moving more stock holdings runs no more statements`() {
        assertEquals(statementsToMoveStocks(groups = 1), statementsToMoveStocks(groups = 5))
    }

    @Test
    fun `moving more fund holdings runs no more statements`() {
        assertEquals(statementsToMoveFunds(groups = 1), statementsToMoveFunds(groups = 5))
    }

    @Test
    fun `registering a hundred payments runs no more statements than registering two`() {
        val walletId = createWallet("stocks")
        val holdingId = createStock(walletId, nextName())

        fun statementsFor(lines: Int): Int {
            val payments = (1..lines).joinToString(",") {
                """{"holdingId":"$holdingId","incomeDate":"2024-02-01","type":"DIVIDEND","grossAmount":1}"""
            }
            return statementCounter.statementsDuring {
                post("/private/v1/income", """{"payments":[$payments]}""").expectStatus().isCreated()
            }.size
        }

        assertEquals(statementsFor(2), statementsFor(100))
    }

    @Test
    fun `assigning holdings and saving their targets runs no more statements for more holdings`() {
        val walletId = createWallet("stocks")

        fun statementsFor(holdingCount: Int): Pair<Int, Int> {
            val classId = createClasses(listOf("Ações d'Ouro")).classes.single { strategyClass -> !strategyClass.default }.id
            val holdingIds = (1..holdingCount).map { createStock(walletId, nextName()) }
            val references = holdingIds.joinToString(",") { holdingId -> """{"kind":"STOCKS","id":"$holdingId"}""" }
            val targets = holdingIds.drop(1).joinToString(",") { holdingId ->
                """{"kind":"STOCKS","holdingId":"$holdingId","targetPercentage":1}"""
            }

            val assigning = statementCounter.statementsDuring {
                post("/private/v1/strategy-classes/$classId/holdings", """{"holdings":[$references]}""")
                    .expectStatus().isNoContent()
            }.size
            val targeting = statementCounter.statementsDuring {
                put("/private/v1/strategy-classes/$classId/targets", """{"targets":[$targets]}""")
                    .expectStatus().isOk()
            }.size

            return assigning to targeting
        }

        assertEquals(statementsFor(2), statementsFor(20))
    }

    @Test
    fun `replacing more classes runs no more statements`() {
        fun statementsFor(classCount: Int): Int {
            val strategy = createClasses(List(classCount) { nextName() })
            val renamed = strategy.classes.filterNot { strategyClass -> strategyClass.default }
                .mapIndexed { index, strategyClass ->
                    val id = if (index % 2 == 0) """"id":"${strategyClass.id}",""" else ""
                    """{$id"name":"${nextName()}","targetPercentage":${100 / classCount}}"""
                }
                .joinToString(",")

            return statementCounter.statementsDuring {
                put("/private/v1/strategies/${strategy.id}/classes", """{"classes":[$renamed]}""").expectStatus().isOk()
            }.size
        }

        assertEquals(statementsFor(2), statementsFor(10))
    }

    @Test
    fun `a snapshot capture runs one statement for the wallets and one for the holdings`() {
        repeat(3) { createStock(createWallet("stocks"), nextName()) }

        val statements = statementCounter.statementsDuring {
            walletSnapshotService.captureSnapshots(LocalDate.of(2026, 9, 19))
        }

        assertEquals(2, statements.size, statements.joinToString("\n"))
    }

    @Test
    fun `the reconciliation list replays every wallet in one statement`() {
        repeat(3) {
            val walletId = createWallet("stocks")
            val holdingId = createStock(walletId, nextName())
            post(
                "/private/v1/wallets/$walletId/stock-holdings/$holdingId/withdrawals",
                """{"resultDate":"2024-06-01","quantity":5,"unitPrice":50}""",
            ).expectStatus().isCreated()
        }

        val statements = statementCounter.statementsDuring {
            restTestClient.get().uri("/private/v1/cash-reconciliation").exchange().expectStatus().isOk()
        }

        assertEquals(1, statements.count { statement -> "wallet_cash_replay" in statement })
    }

    @Test
    fun `listing users reads the caller once`() {
        val statements = statementCounter.statementsDuring {
            restTestClient.get().uri("/private/v1/users").exchange().expectStatus().isOk()
        }

        assertEquals(3, statements.count { statement -> "\"users\"" in statement }, statements.joinToString("\n"))
    }

    @Test
    fun `checking credentials reads the user row once`() {
        val statements = statementCounter.statementsDuring {
            post("/private/v1/auth/totp/enroll", """{"email":"admin@admin.com","password":"senha-errada"}""")
                .expectStatus().isUnauthorized()
        }

        assertEquals(1, statements.count { statement -> "\"users\"" in statement }, statements.joinToString("\n"))
    }

    @Test
    fun `a blocked user is refused on the next request of an open session`() {
        val email = "contagem-bloqueio@example.com"
        post("/private/v1/auth/register", """{"name":"Bloqueio","email":"$email","password":"Senha123"}""")
            .expectStatus().isCreated()
        val userId = userRepository.findByEmail(email)!!.externalId
        restTestClient.patch().uri("/private/v1/users/$userId/approve").exchange().expectStatus().isOk()
        val cookie = signIn(email)

        restTestClient.get().uri("/private/v1/profile").header("Cookie", cookie).exchange().expectStatus().isOk()
        restTestClient.patch().uri("/private/v1/users/$userId/block").exchange().expectStatus().isOk()
        restTestClient.get().uri("/private/v1/profile").header("Cookie", cookie).exchange().expectStatus().isForbidden()
    }

    private fun statementsToMoveStocks(groups: Int): Int {
        val origin = createWallet("stocks")
        val destination = createWallet("stocks")

        val items = (1..groups).flatMap {
            val reassigned = createStock(origin, nextName())
            val copied = createStock(origin, nextName())

            val merged = nextName()
            val absorbed = createStock(origin, merged)
            createStock(destination, merged)

            val withdrawn = nextName()
            val absorbedWithHistory = createStock(origin, withdrawn)
            post(
                "/private/v1/wallets/$origin/stock-holdings/$absorbedWithHistory/withdrawals",
                """{"resultDate":"2024-06-01","quantity":4,"unitPrice":50}""",
            ).expectStatus().isCreated()
            createStock(destination, withdrawn)

            listOf(
                """{"holdingId":"$reassigned"}""",
                """{"holdingId":"$copied","quantity":3}""",
                """{"holdingId":"$absorbed"}""",
                """{"holdingId":"$absorbedWithHistory"}""",
            )
        }

        return statementsToMove(origin, destination, items)
    }

    private fun statementsToMoveFunds(groups: Int): Int {
        val origin = createWallet("funds")
        val destination = createWallet("funds")

        val items = (1..groups).flatMap {
            val reassigned = createFund(origin, nextName())

            val merged = nextName()
            val absorbed = createFund(origin, merged)
            createFund(destination, merged)

            val withdrawn = nextName()
            val absorbedWithHistory = createFund(origin, withdrawn)
            post(
                "/private/v1/wallets/$origin/fund-holdings/$absorbedWithHistory/withdrawals",
                """{"resultDate":"2024-06-01","amount":100}""",
            ).expectStatus().isCreated()
            createFund(destination, withdrawn)

            listOf(reassigned, absorbed, absorbedWithHistory).map { holdingId -> """{"holdingId":"$holdingId"}""" }
        }

        return statementsToMove(origin, destination, items)
    }

    private fun statementsToMove(origin: UUID, destination: UUID, items: List<String>): Int =
        statementCounter.statementsDuring {
            post(
                "/private/v1/wallets/$origin/moves",
                """{"destinationWalletId":"$destination","items":[${items.joinToString(",")}]}""",
            ).expectStatus().isCreated()
        }.size

    private fun nextName(): String = "CNT${++sequence}"

    private fun post(uri: String, body: String) = restTestClient.post()
        .uri(uri)
        .contentType(MediaType.APPLICATION_JSON)
        .body(body)
        .exchange()

    private fun put(uri: String, body: String) = restTestClient.put()
        .uri(uri)
        .contentType(MediaType.APPLICATION_JSON)
        .body(body)
        .exchange()

    private fun createHoldingType(name: String, kind: String): UUID =
        post("/private/v1/holding-types", """{"name":"$name","kinds":["$kind"]}""")
            .returnResult<TypeResponse>()
            .responseBody!!
            .id

    private fun createWallet(kind: String): UUID =
        post("/private/v1/wallets", """{"name":"${nextName()}","kind":"$kind","currency":"BRL"}""")
            .returnResult<WalletResponse>()
            .responseBody!!
            .id

    private fun createStock(walletId: UUID, ticker: String): UUID =
        post(
            "/private/v1/wallets/$walletId/stock-holdings",
            """{"typeId":"$stockTypeId","ticker":"$ticker","currentPrice":40,"lot":{"lotDate":"2024-01-15","quantity":10,"price":30}}""",
        )
            .expectStatus().isCreated()
            .returnResult<StockHoldingResponse>()
            .responseBody!!
            .id

    private fun createFund(walletId: UUID, name: String): UUID =
        post(
            "/private/v1/wallets/$walletId/fund-holdings",
            """{"typeId":"$fundTypeId","name":"$name","currentValue":1100,"contribution":{"contributionDate":"2024-01-10","amount":1000}}""",
        )
            .expectStatus().isCreated()
            .returnResult<FundHoldingResponse>()
            .responseBody!!
            .id

    private fun createClasses(names: List<String>): StrategyResponse {
        val strategyId = post("/private/v1/strategies", """{"name":"${nextName()}"}""")
            .expectStatus().isCreated()
            .returnResult<StrategyResponse>()
            .responseBody!!
            .id
        val classes = names.joinToString(",") { name -> """{"name":"$name","targetPercentage":${100 / names.size}}""" }

        return put("/private/v1/strategies/$strategyId/classes", """{"classes":[$classes]}""")
            .expectStatus().isOk()
            .returnResult<StrategyResponse>()
            .responseBody!!
    }

    private fun signIn(email: String): String {
        val secret = post("/private/v1/auth/totp/enroll", """{"email":"$email","password":"Senha123"}""")
            .expectStatus().isOk()
            .returnResult<TotpEnrollResponse>()
            .responseBody!!
            .secretKey
        val code = DefaultCodeGenerator().generate(secret, System.currentTimeMillis() / 1000L / 30L)

        return post("/private/v1/auth/totp/verify", """{"email":"$email","password":"Senha123","code":"$code"}""")
            .expectStatus().isOk()
            .returnResult<SessionResponse>()
            .responseHeaders
            .getFirst("Set-Cookie")!!
            .substringBefore(";")
    }
}
