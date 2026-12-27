package br.com.investlog.server.ownership

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.create
import br.com.investlog.server.createWallet
import br.com.investlog.server.exchange
import br.com.investlog.server.jooq.finances.tables.references.CASH_TRANSFERS
import br.com.investlog.server.jooq.finances.tables.references.CASH_WITHDRAWALS
import br.com.investlog.server.jooq.finances.tables.references.CRYPTO_LOTS
import br.com.investlog.server.jooq.finances.tables.references.FUND_CONTRIBUTIONS
import br.com.investlog.server.jooq.finances.tables.references.STOCK_INCOME
import br.com.investlog.server.jooq.finances.tables.references.STOCK_LOTS
import br.com.investlog.server.jooq.finances.tables.references.WALLETS
import br.com.investlog.server.jooq.finances.tables.references.WALLET_DAILY_SNAPSHOTS
import br.com.investlog.server.postCryptoHolding
import br.com.investlog.server.postFundHolding
import br.com.investlog.server.postSegment
import br.com.investlog.server.postStockHolding
import br.com.investlog.server.results.rest.payloads.ResultSummaryResponse
import br.com.investlog.server.registerApproveAndLogin
import br.com.investlog.server.strategies.rest.payloads.StrategyResponse
import br.com.investlog.server.typelists.rest.payloads.TypeResponse
import br.com.investlog.server.walletdetail.rest.payloads.WalletDetailResponse
import org.jooq.TableField
import java.math.BigDecimal
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
import org.springframework.http.HttpMethod
import org.springframework.http.HttpMethod.DELETE
import org.springframework.http.HttpMethod.GET
import org.springframework.http.HttpMethod.PATCH
import org.springframework.http.HttpMethod.POST
import org.springframework.http.HttpMethod.PUT
import org.springframework.test.web.servlet.client.returnResult
import java.time.LocalDate
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class OtherUsersIdsTest : BaseIntegrationTest() {

    private lateinit var owner: Portfolio
    private lateinit var intruder: Portfolio
    private lateinit var intruderCookie: String
    private lateinit var records: OwnerRecords
    private lateinit var typeId: UUID
    private lateinit var segmentId: UUID

    @BeforeAll
    fun createBothPortfolios() {
        typeId = create<TypeResponse>("/private/v1/holding-types", """{"name":"Shared type","kinds":["stocks","funds"]}""").id
        segmentId = postSegment("Shared segment").id
        val ownerCookie = registerApproveAndLogin("owner@example.com", "Senha123")
        owner = createPortfolio("Owner", ownerCookie)
        records = createRecords(owner, ownerCookie)
        reinvest(owner, ownerCookie)
        moveAnotherHolding(ownerCookie)
        snapshot(owner.stocks.walletId)
        testDsl.update(WALLETS).set(WALLETS.CASH_RECONCILED, false).execute()
        intruderCookie = registerApproveAndLogin("intruder@example.com", "Senha123")
        intruder = createPortfolio("Intruder", intruderCookie)
        reinvest(intruder, intruderCookie)
    }

    @Test
    fun `the requests are made by the second user`() {
        val session = exchange(GET, "/private/v1/auth/session", cookie = intruderCookie)
            .expectStatus().isOk()
            .returnResult<Map<String, Any?>>()
            .responseBody

        assertEquals("intruder@example.com", session?.get("email"))
        exchange(GET, "/private/v1/wallets/${intruder.stocks.walletId}", cookie = intruderCookie)
            .expectStatus().isOk()
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("requestsWithAnotherUsersIds")
    fun `another user's id answers not found and changes nothing`(attack: Attack) {
        val request = attack.request()
        val before = databaseContents()

        val problem = exchange(request.method, "/private/v1${request.path}", request.body, intruderCookie)
            .expectStatus().isNotFound()
            .returnResult<Map<String, Any?>>()
            .responseBody

        val detail = problem?.get("detail") as String
        assertFalse(detail.startsWith("No static resource"), detail)

        assertEquals(before, databaseContents())
    }

    @Test
    fun `an income batch naming another user's holding records nothing`() {
        val before = databaseContents()

        val problem = exchange(
            POST,
            "/private/v1/income",
            """{"payments":[{"holdingId":"${owner.stocks.holdingId}","incomeDate":"2024-05-02","type":"DIVIDEND","grossAmount":1}]}""",
            intruderCookie,
        )
            .expectStatus().isBadRequest()
            .returnResult<Map<String, Any?>>()
            .responseBody

        val lineError = (problem?.get("lineErrors") as List<*>).single() as Map<*, *>
        assertEquals(UNKNOWN_HOLDING, lineError["message"])
        assertEquals(before, databaseContents())
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("lists")
    fun `a list shows nothing of another user's`(listing: Listing) {
        val body = exchange(GET, "/private/v1${listing.path()}", cookie = intruderCookie)
            .expectStatus().isOk()
            .returnResult<String>()
            .responseBody
            .orEmpty()

        owner.ids().forEach { id -> assertFalse(body.contains(id.toString()), "$id in $body") }
        assertFalse(body.contains("Owner"), body)
        listing.mine()?.let { mine -> assertTrue(body.contains(mine), "$mine not in $body") }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("pagedLists")
    fun `a page total counts only the caller's own rows`(listing: Listing) {
        val rows = page("${listing.path()}?size=100")["content"] as List<*>
        val totals = page("${listing.path()}?size=1")["page"] as Map<*, *>

        assertEquals(rows.size, totals["totalElements"])
    }

    private fun page(path: String): Map<String, Any?> = exchange(GET, "/private/v1$path", cookie = intruderCookie)
        .expectStatus().isOk()
        .returnResult<Map<String, Any?>>()
        .responseBody!!

    @Test
    fun `a wallet detail counts only that wallet's rows`() {
        val detail = exchange(GET, "/private/v1/wallets/${intruder.stocks.walletId}/detail", cookie = intruderCookie)
            .expectStatus().isOk()
            .returnResult<WalletDetailResponse>()
            .responseBody!!

        assertEquals(1, detail.activity.investmentCount)
        assertEquals(1, detail.activity.transactionCount)
        assertTrue(detail.series.isEmpty())
    }

    @Test
    fun `the results summary counts only the caller's own exits and income`() {
        val summary = exchange(GET, "/private/v1/results/summary", cookie = intruderCookie)
            .expectStatus().isOk()
            .returnResult<ResultSummaryResponse>()
            .responseBody!!

        assertEquals(1, summary.exitCount)
        assertEquals(0, summary.totalIncome.signum())
    }

    private fun pagedLists(): List<Listing> = listOf(
        listing("wallets", { "/wallets" }) { intruder.stocks.walletId.toString() },
        listing("holdings", { "/holdings" }) { intruder.stocks.holdingId.toString() },
        listing("results", { "/results" }) { intruder.stocks.walletId.toString() },
        listing("reinvestments", { "/reinvestments" }) { intruder.stocks.holdingId.toString() },
        listing("my wallet moves", { "/wallets/${intruder.stocks.walletId}/moves" }),
    ) + Kind.entries.map { kind ->
        listing("my ${kind.path}", { "/wallets/${intruder.of(kind).walletId}/${kind.path}" }) {
            intruder.of(kind).holdingId.toString()
        }
    }

    private fun lists(): List<Listing> = listOf(
        *pagedLists().toTypedArray(),
        listing("my wallet ledger", { "/wallets/${intruder.stocks.walletId}/ledger" }),
        listing("my wallet detail", { "/wallets/${intruder.stocks.walletId}/detail" }) { intruder.stocks.walletId.toString() },
        listing("holdings of their wallet", { "/holdings?walletId=${owner.stocks.walletId}" }),
        listing("holdings report", { "/holdings/report" }) { intruder.stocks.walletId.toString() },
        listing("holdings report of their wallet", { "/holdings/report?walletId=${owner.stocks.walletId}" }),
        listing("income holdings", { "/income/holdings" }) { intruder.stocks.holdingId.toString() },
        listing("income", { "/income" }),
        listing("results summary", { "/results/summary" }),
        listing("cash reconciliation", { "/cash-reconciliation" }),
        listing("strategies", { "/strategies" }) { intruder.strategyId.toString() },
        listing("goals", { "/goals" }),
    )

    private fun requestsWithAnotherUsersIds(): List<Attack> =
        walletRequests() +
            holdingRequests() +
            incomeRequests() +
            cashRequests() +
            moveRequests() +
            reinvestmentRequests() +
            strategyRequests()

    private fun walletRequests() = listOf(
        attack("read a wallet") { Request(GET, "/wallets/${owner.stocks.walletId}") },
        attack("rename a wallet") { Request(PATCH, "/wallets/${owner.stocks.walletId}", """{"name":"Taken"}""") },
        attack("delete a wallet") { Request(DELETE, "/wallets/${owner.spare}") },
        attack("read a wallet detail") { Request(GET, "/wallets/${owner.stocks.walletId}/detail") },
        attack("read a wallet ledger") { Request(GET, "/wallets/${owner.stocks.walletId}/ledger") },
        attack("read a wallet's moves") { Request(GET, "/wallets/${owner.stocks.walletId}/moves") },
    )

    private fun holdingRequests(): List<Attack> = Kind.entries.flatMap { kind ->
        val walletRequests = listOf(
            attack("list the $kind of a wallet") { Request(GET, "/wallets/${owner.of(kind).walletId}/${kind.path}") },
            attack("create ${kind.path} in a wallet") {
                Request(POST, "/wallets/${owner.of(kind).walletId}/${kind.path}", creation(kind, intruder))
            },
        )
        val holdingRequests = listOf("their wallet" to { owner }, "my wallet" to { intruder }).flatMap { (label, wallet) ->
            val path = { "/wallets/${wallet().of(kind).walletId}/${kind.path}/${owner.of(kind).holdingId}" }
            listOf(
                attack("read their $kind through $label") { Request(GET, path()) },
                attack("update their $kind through $label") { Request(PATCH, path(), """{"frozen":true}""") },
                attack("edit the details of their $kind through $label") {
                    Request(PUT, "${path()}/details", details(kind, intruder))
                },
                attack("delete their $kind through $label") { Request(DELETE, path()) },
                attack("add an entry to their $kind through $label") {
                    Request(POST, "${path()}/${kind.entries}", entry(kind))
                },
                attack("change an entry of their $kind through $label") {
                    Request(PATCH, "${path()}/${kind.entries}/${records.entry(kind)}", entry(kind))
                },
                attack("delete an entry of their $kind through $label") {
                    Request(DELETE, "${path()}/${kind.entries}/${records.entry(kind)}")
                },
                attack("read the ledger of their $kind through $label") { Request(GET, "${path()}/ledger") },
                attack("withdraw from their $kind through $label") {
                    Request(POST, "${path()}/withdrawals", withdrawal(kind))
                },
                attack("delete a withdrawal of their $kind through $label") {
                    Request(DELETE, "${path()}/withdrawals/${records.result(kind)}")
                },
            )
        }
        walletRequests + holdingRequests + bodyIdRequests(kind)
    }

    private fun bodyIdRequests(kind: Kind): List<Attack> {
        val ownPath = { "/wallets/${intruder.of(kind).walletId}/${kind.path}" }
        val foreign = { intruder.copy(classId = owner.classId) }

        return listOf(
            attack("create my ${kind.path} with their strategy class") { Request(POST, ownPath(), creation(kind, foreign())) },
            attack("give my $kind their strategy class") {
                Request(PUT, "${ownPath()}/${intruder.of(kind).holdingId}/details", details(kind, foreign()))
            },
        )
    }

    private fun incomeRequests(): List<Attack> =
        listOf("their wallet" to { owner }, "my wallet" to { intruder }).flatMap { (label, wallet) ->
            val path = { "/wallets/${wallet().stocks.walletId}/stock-holdings/${owner.stocks.holdingId}/income" }
            listOf(
                attack("record income on their holding through $label") { Request(POST, path(), INCOME) },
                attack("change their income through $label") { Request(PUT, "${path()}/${records.income}", INCOME) },
                attack("delete their income through $label") { Request(DELETE, "${path()}/${records.income}") },
            )
        }

    private fun cashRequests() = listOf(
        attack("reconcile their wallet") { Request(POST, "/wallets/${owner.stocks.walletId}/cash-reconciliation") },
        attack("transfer cash out of their wallet") {
            Request(POST, "/wallets/${owner.stocks.walletId}/cash-transfers", transfer(intruder.spare))
        },
        attack("transfer my cash into their wallet") {
            Request(POST, "/wallets/${intruder.stocks.walletId}/cash-transfers", transfer(owner.spare))
        },
        attack("delete their cash transfer") {
            Request(DELETE, "/wallets/${owner.stocks.walletId}/cash-transfers/${records.transfer}")
        },
        attack("delete their cash transfer through my wallet") {
            Request(DELETE, "/wallets/${intruder.stocks.walletId}/cash-transfers/${records.transfer}")
        },
        attack("withdraw cash from their wallet") {
            Request(POST, "/wallets/${owner.stocks.walletId}/cash-withdrawals", CASH_WITHDRAWAL)
        },
        attack("delete their cash withdrawal") {
            Request(DELETE, "/wallets/${owner.stocks.walletId}/cash-withdrawals/${records.cashWithdrawal}")
        },
        attack("delete their cash withdrawal through my wallet") {
            Request(DELETE, "/wallets/${intruder.stocks.walletId}/cash-withdrawals/${records.cashWithdrawal}")
        },
    )

    private fun moveRequests(): List<Attack> = Kind.entries.flatMap { kind ->
        listOf(
            attack("move their $kind out of their wallet") {
                Request(POST, "/wallets/${owner.of(kind).walletId}/moves", move(intruder.of(kind).walletId, owner.of(kind).holdingId))
            },
            attack("move their $kind out of my wallet") {
                Request(POST, "/wallets/${intruder.of(kind).walletId}/moves", move(emptyIntruderWallet(kind), owner.of(kind).holdingId))
            },
            attack("move my $kind into their wallet") {
                Request(POST, "/wallets/${intruder.of(kind).walletId}/moves", move(owner.of(kind).walletId, intruder.of(kind).holdingId))
            },
        )
    }

    private fun emptyIntruderWallet(kind: Kind): UUID =
        createWallet("Empty $kind ${UUID.randomUUID()}", kind.walletKind, cookie = intruderCookie)

    private fun reinvestmentRequests(): List<Attack> = Kind.entries.flatMap { kind ->
        listOf(
            attack("reinvest their $kind") {
                Request(POST, "/reinvestments", reinvestment(kind, owner.of(kind).holdingId, intruder.of(kind).holdingId))
            },
            attack("reinvest into their $kind") {
                Request(POST, "/reinvestments", reinvestment(kind, intruder.of(kind).holdingId, owner.of(kind).holdingId))
            },
        )
    }

    private fun strategyRequests() = listOf(
        attack("rename their strategy") { Request(PATCH, "/strategies/${owner.strategyId}", """{"name":"Taken"}""") },
        attack("delete their strategy") { Request(DELETE, "/strategies/${owner.strategyId}") },
        attack("replace the classes of their strategy") {
            Request(PUT, "/strategies/${owner.strategyId}/classes", classes(null))
        },
        attack("put their class into my strategy") {
            Request(PUT, "/strategies/${intruder.strategyId}/classes", classes(owner.classId))
        },
        attack("read their strategy allocation") { Request(GET, "/strategies/${owner.strategyId}/allocation") },
        attack("plan a contribution on their strategy") {
            Request(GET, "/strategies/${owner.strategyId}/contribution-plan?amount=10")
        },
        attack("read their goal") { Request(GET, "/strategies/${owner.strategyId}/goal") },
        attack("set their goal") {
            Request(PUT, "/strategies/${owner.strategyId}/goal", """{"type":"NET_WORTH","targetAmount":10,"monthlyContribution":1,"realReturn":1,"startDate":"2026-01-01"}""")
        },
        attack("delete their goal") { Request(DELETE, "/strategies/${owner.strategyId}/goal") },
        attack("read the holdings of their class") { Request(GET, "/strategy-classes/${owner.classId}/holdings") },
        attack("assign my holding to their class") {
            Request(POST, "/strategy-classes/${owner.classId}/holdings", assignment(intruder.stocks.holdingId))
        },
        attack("assign their holding to my class") {
            Request(POST, "/strategy-classes/${intruder.classId}/holdings", assignment(owner.stocks.holdingId))
        },
        attack("set targets on their class") {
            Request(PUT, "/strategy-classes/${owner.classId}/targets", targets(intruder.stocks.holdingId))
        },
        attack("set a target for their holding on my class") {
            Request(PUT, "/strategy-classes/${intruder.classId}/targets", targets(owner.stocks.holdingId))
        },
    )

    private fun createPortfolio(label: String, cookie: String): Portfolio {
        val strategyId = create<StrategyResponse>("/private/v1/strategies", """{"name":"$label strategy"}""", cookie).id
        val classId = exchange(PUT, "/private/v1/strategies/$strategyId/classes", classes(null), cookie)
            .expectStatus().isOk()
            .returnResult<StrategyResponse>()
            .responseBody!!
            .classes.first { !it.default }.id

        val stocksWallet = createWallet("$label stocks", "stocks", cookie = cookie)
        val cryptoWallet = createWallet("$label crypto", "crypto", cookie = cookie)
        val fundsWallet = createWallet("$label funds", "funds", cookie = cookie)
        val spare = createWallet("$label spare", "stocks", cookie = cookie)

        return Portfolio(
            strategyId = strategyId,
            classId = classId,
            spare = spare,
            stocks = Position(
                stocksWallet,
                postStockHolding(stocksWallet, typeId, "PETR4", "2024-01-02", "10", "20", "25", cookie = cookie).id,
            ),
            crypto = Position(
                cryptoWallet,
                postCryptoHolding(cryptoWallet, "BTC", "2024-01-02", "2", "100", "150", cookie = cookie).id,
            ),
            funds = Position(
                fundsWallet,
                postFundHolding(fundsWallet, typeId, "$label fund", "2024-01-02", "1000", "1200", cookie = cookie).id,
            ),
        )
    }

    private fun createRecords(portfolio: Portfolio, cookie: String): OwnerRecords {
        val send = { path: String, body: String ->
            exchange(POST, "/private/v1$path", body, cookie).expectStatus().isCreated()
        }
        val resultIds = Kind.entries.associateWith { kind ->
            val position = portfolio.of(kind)
            send("/wallets/${position.walletId}/${kind.path}/${position.holdingId}/withdrawals", withdrawal(kind))
            exchange(GET, "/private/v1/results?size=50", cookie = cookie)
                .expectStatus().isOk()
                .returnResult<Map<String, Any?>>()
                .responseBody!!
                .let { body -> body["content"] as List<*> }
                .map { it as Map<*, *> }
                .single { it["walletId"] == position.walletId.toString() }
                .let { UUID.fromString(it["id"] as String) }
        }
        val stocks = portfolio.stocks
        send("/wallets/${stocks.walletId}/stock-holdings/${stocks.holdingId}/income", INCOME)
        send("/wallets/${stocks.walletId}/cash-transfers", transfer(portfolio.spare))
        send("/wallets/${stocks.walletId}/cash-withdrawals", CASH_WITHDRAWAL)
        exchange(
            PUT,
            "/private/v1/strategies/${portfolio.strategyId}/goal",
            """{"type":"NET_WORTH","targetAmount":10,"monthlyContribution":1,"realReturn":1,"startDate":"2026-01-01"}""",
            cookie,
        ).expectStatus().is2xxSuccessful()

        return OwnerRecords(
            results = resultIds,
            entries = mapOf(
                Kind.STOCK to onlyId(STOCK_LOTS.EXTERNAL_ID),
                Kind.CRYPTO to onlyId(CRYPTO_LOTS.EXTERNAL_ID),
                Kind.FUND to onlyId(FUND_CONTRIBUTIONS.EXTERNAL_ID),
            ),
            income = onlyId(STOCK_INCOME.EXTERNAL_ID),
            transfer = onlyId(CASH_TRANSFERS.EXTERNAL_ID),
            cashWithdrawal = onlyId(CASH_WITHDRAWALS.EXTERNAL_ID),
        )
    }

    private fun moveAnotherHolding(cookie: String) {
        val origin = createWallet("Owner extra", "stocks", cookie = cookie)
        val holdingId = postStockHolding(origin, typeId, "VALE3", "2024-01-02", "1", "10", "11", cookie = cookie).id

        exchange(POST, "/private/v1/wallets/$origin/moves", move(owner.spare, holdingId), cookie)
            .expectStatus().is2xxSuccessful()
    }

    private fun snapshot(walletId: UUID) {
        testDsl.insertInto(WALLET_DAILY_SNAPSHOTS)
            .set(
                WALLET_DAILY_SNAPSHOTS.WALLET_ID,
                testDsl.select(WALLETS.ID).from(WALLETS).where(WALLETS.EXTERNAL_ID.eq(walletId)).fetchSingle(WALLETS.ID),
            )
            .set(WALLET_DAILY_SNAPSHOTS.SNAPSHOT_DATE, LocalDate.of(2024, 3, 1))
            .set(WALLET_DAILY_SNAPSHOTS.CURRENT_VALUE, BigDecimal.TEN)
            .set(WALLET_DAILY_SNAPSHOTS.TOTAL_INVESTED, BigDecimal.TEN)
            .set(WALLET_DAILY_SNAPSHOTS.GAIN, BigDecimal.ZERO)
            .set(WALLET_DAILY_SNAPSHOTS.GAIN_PCT, BigDecimal.ZERO)
            .execute()
    }

    private fun reinvest(portfolio: Portfolio, cookie: String) {
        val body = reinvestment(Kind.STOCK, portfolio.stocks.holdingId, portfolio.stocks.holdingId)
            .replace("\"destinationKind\":\"STOCKS\"", "\"destinationKind\":\"CRYPTO\"")
            .replace(
                "\"destinationHoldingId\":\"${portfolio.stocks.holdingId}\"",
                "\"destinationHoldingId\":\"${portfolio.crypto.holdingId}\"",
            )

        exchange(POST, "/private/v1/reinvestments", body, cookie).expectStatus().isCreated()
    }

    private fun onlyId(field: TableField<*, UUID?>): UUID = testDsl.select(field).from(field.table).fetchSingle(field)!!

    private fun databaseContents(): Map<String, String?> =
        testDsl.fetch(
            "SELECT table_name FROM information_schema.tables WHERE table_schema = 'finances' AND table_type = 'BASE TABLE'",
        )
            .map { it.get(0, String::class.java) }
            .associateWith { table ->
                testDsl.fetchSingle("SELECT string_agg(captured::text, ',' ORDER BY captured::text) FROM finances.$table captured")
                    .get(0, String::class.java)
            }

    private fun creation(kind: Kind, portfolio: Portfolio): String {
        val references = """"segmentId":"$segmentId","strategyClassId":"${portfolio.classId}""""
        val lot = """{"lotDate":"2024-02-01","quantity":1,"price":10}"""

        return when (kind) {
            Kind.STOCK -> """{"typeId":"$typeId",$references,"ticker":"VALE3","lot":$lot}"""
            Kind.CRYPTO -> """{$references,"ticker":"ETH","name":"Ether","currentPrice":10,"lot":$lot}"""
            Kind.FUND -> """{"typeId":"$typeId",$references,"name":"New fund",""" +
                """"contribution":{"contributionDate":"2024-02-01","amount":10}}"""
        }
    }

    private fun details(kind: Kind, portfolio: Portfolio): String {
        val type = if (kind == Kind.CRYPTO) "" else """"typeId":"$typeId","""

        return """{"name":"Edited",$type"segmentId":"$segmentId","strategyClassId":"${portfolio.classId}"}"""
    }

    private fun entry(kind: Kind): String =
        if (kind == Kind.FUND) {
            """{"contributionDate":"2024-02-01","amount":10}"""
        } else {
            """{"lotDate":"2024-02-01","quantity":1,"price":10}"""
        }

    private fun withdrawal(kind: Kind): String =
        if (kind == Kind.FUND) {
            """{"resultDate":"2024-03-01","amount":100}"""
        } else {
            """{"resultDate":"2024-03-01","quantity":1,"unitPrice":100}"""
        }

    private fun reinvestment(kind: Kind, source: UUID, destination: UUID): String {
        val exit = if (kind == Kind.FUND) """"amount":10""" else """"quantity":1,"unitPrice":100"""

        return """{"sourceKind":"${kind.walletKind}","sourceHoldingId":"$source","destinationKind":"${kind.walletKind}",""" +
            """"destinationHoldingId":"$destination","reinvestmentDate":"2024-04-01",$exit}"""
    }

    private fun move(destinationWalletId: UUID, holdingId: UUID) =
        """{"destinationWalletId":"$destinationWalletId","items":[{"holdingId":"$holdingId"}]}"""

    private fun transfer(destinationWalletId: UUID) =
        """{"destinationWalletId":"$destinationWalletId","transferDate":"2024-04-01","amount":10}"""

    private fun classes(classId: UUID?): String {
        val id = classId?.let { """"id":"$it",""" }.orEmpty()

        return """{"classes":[{$id"name":"Acoes","targetPercentage":100}]}"""
    }

    private fun assignment(holdingId: UUID) = """{"holdings":[{"kind":"STOCKS","id":"$holdingId"}]}"""

    private fun targets(holdingId: UUID) = """{"targets":[{"kind":"STOCKS","holdingId":"$holdingId","targetPercentage":100}]}"""

    private fun listing(name: String, path: () -> String, mine: () -> String? = { null }) = Listing(name, path, mine)

    private fun attack(name: String, request: () -> Request) = Attack(name, request)

    class Attack(private val name: String, val request: () -> Request) {
        override fun toString() = name
    }

    class Listing(private val name: String, val path: () -> String, val mine: () -> String?) {
        override fun toString() = name
    }

    data class Request(val method: HttpMethod, val path: String, val body: String? = null)

    private enum class Kind(val path: String, val entries: String, val walletKind: String) {
        STOCK("stock-holdings", "lots", "STOCKS"),
        CRYPTO("crypto-holdings", "lots", "CRYPTO"),
        FUND("fund-holdings", "contributions", "FUNDS"),
    }

    private data class Position(val walletId: UUID, val holdingId: UUID)

    private data class Portfolio(
        val strategyId: UUID,
        val classId: UUID,
        val spare: UUID,
        val stocks: Position,
        val crypto: Position,
        val funds: Position,
    ) {
        fun of(kind: Kind) = when (kind) {
            Kind.STOCK -> stocks
            Kind.CRYPTO -> crypto
            Kind.FUND -> funds
        }

        fun ids() = listOf(spare, strategyId, classId) +
            listOf(stocks, crypto, funds).flatMap { position -> listOf(position.walletId, position.holdingId) }
    }

    private class OwnerRecords(
        private val results: Map<Kind, UUID>,
        private val entries: Map<Kind, UUID>,
        val income: UUID,
        val transfer: UUID,
        val cashWithdrawal: UUID,
    ) {
        fun result(kind: Kind) = results.getValue(kind)

        fun entry(kind: Kind) = entries.getValue(kind)
    }

    companion object {
        private const val UNKNOWN_HOLDING = "Este investimento não existe mais"
        private const val INCOME = """{"incomeDate":"2024-05-02","type":"DIVIDEND","grossAmount":1}"""
        private const val CASH_WITHDRAWAL = """{"withdrawalDate":"2024-04-02","amount":10}"""
    }
}
