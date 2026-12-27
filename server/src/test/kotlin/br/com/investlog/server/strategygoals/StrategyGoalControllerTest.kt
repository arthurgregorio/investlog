package br.com.investlog.server.strategygoals

import br.com.investlog.server.jooq.finances.enums.GoalType
import br.com.investlog.server.jooq.finances.enums.WalletKind
import br.com.investlog.server.jooq.finances.tables.references.CURRENCY_RATES
import br.com.investlog.server.jooq.finances.tables.references.STRATEGIES
import br.com.investlog.server.jooq.finances.tables.references.STRATEGY_DAILY_SNAPSHOTS
import br.com.investlog.server.jooq.finances.tables.references.STRATEGY_GOALS
import br.com.investlog.server.jooq.system.tables.references.USERS
import br.com.investlog.server.strategygoals.rest.payloads.GoalResponse
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.context.annotation.Primary
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@Import(StrategyGoalControllerTest.FixedClockConfiguration::class)
class StrategyGoalControllerTest : StrategySnapshotTestSupport() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    @Test
    fun `a strategy without a goal answers a null goal`() {
        val strategy = portfolio.strategy()

        restTestClient.get()
            .uri(goalUri(strategy))
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .json("""{"goal":null}""")
    }

    @Test
    fun `a net worth goal is created, read, replaced and removed`() {
        val strategy = portfolio.strategy()

        val created = save(strategy, netWorth(startDate = "2026-12-26"))

        assertEquals(GoalType.NET_WORTH, created.type)
        assertDecimal("500000", created.targetAmount)
        assertDecimal("2000", created.monthlyContribution)
        assertDecimal("4", created.realReturn)
        assertNull(created.monthlyCost)

        restTestClient.get()
            .uri(goalUri(strategy))
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.goal.type").isEqualTo("NET_WORTH")
            .jsonPath("$.goal.startDate").isEqualTo("2026-12-26")

        val replaced = save(strategy, """{"type":"EMERGENCY_RESERVE","monthlyCost":8000,"coverageMonths":12,"targetAmount":1}""")

        assertEquals(GoalType.EMERGENCY_RESERVE, replaced.type)
        assertDecimal("8000", replaced.monthlyCost)
        assertEquals(12, replaced.coverageMonths)
        assertNull(replaced.targetAmount)
        assertNull(replaced.startDate)
        assertNull(replaced.anchorDate)
        assertNull(replaced.startValue)
        assertEquals(1, dsl.fetchCount(STRATEGY_GOALS, STRATEGY_GOALS.STRATEGY_ID.eq(strategy.id)))

        restTestClient.delete().uri(goalUri(strategy)).exchange().expectStatus().isNoContent()
        restTestClient.delete().uri(goalUri(strategy)).exchange().expectStatus().isNotFound()
    }

    @Test
    fun `a monthly income goal keeps its income and yield`() {
        val goal = save(portfolio.strategy(), monthlyIncome())

        assertEquals(GoalType.MONTHLY_INCOME, goal.type)
        assertDecimal("1500", goal.monthlyIncome)
        assertDecimal("6", goal.incomeYield)
        assertNull(goal.targetAmount)
    }

    @Test
    fun `every rule of each type is enforced`() {
        val strategy = portfolio.strategy()
        val refused = listOf(
            "{}",
            """{"type":"SOMETHING"}""",
            netWorth(targetAmount = "0"),
            netWorth(targetAmount = "null"),
            netWorth(contribution = "-1"),
            netWorth(contribution = "null"),
            netWorth(realReturn = "-0.1"),
            netWorth(realReturn = "30.1"),
            netWorth(realReturn = "null"),
            netWorth(startDate = "2026-12-27"),
            """{"type":"NET_WORTH","targetAmount":1,"monthlyContribution":1,"realReturn":1}""",
            monthlyIncome(income = "0"),
            monthlyIncome(incomeYield = "0"),
            monthlyIncome(incomeYield = "30.1"),
            monthlyIncome(incomeYield = "null"),
            reserve(monthlyCost = "0"),
            reserve(monthlyCost = "null"),
            reserve(coverageMonths = "0"),
            reserve(coverageMonths = "121"),
            reserve(coverageMonths = "null"),
        )

        refused.forEach { body -> assertEquals(400, statusOf(HttpMethod.PUT, goalUri(strategy), body), body) }
        assertEquals(0, dsl.fetchCount(STRATEGY_GOALS, STRATEGY_GOALS.STRATEGY_ID.eq(strategy.id)))

        listOf(
            netWorth(contribution = "0", realReturn = "0"),
            netWorth(realReturn = "30"),
            monthlyIncome(incomeYield = "30"),
            reserve(coverageMonths = "1"),
            reserve(coverageMonths = "120"),
        ).forEach { body -> assertEquals(200, statusOf(HttpMethod.PUT, goalUri(strategy), body), body) }
    }

    @Test
    fun `a goal starting today is anchored on the live value, even with a record for today`() {
        val strategy = portfolio.strategy()
        val wallet = portfolio.wallet()
        portfolio.stock(wallet, strategy, quantity = "100", price = "20")
        portfolio.stock(wallet, strategy, quantity = "10", price = null, lotPrice = "5")
        portfolio.stock(portfolio.wallet(currency = "USD"), strategy, quantity = "1", price = "100")
        record(strategy, "2026-12-26", "1")
        setUsdRate("5")

        val goal = save(strategy, netWorth(startDate = "2026-12-26"))

        assertEquals(LocalDate.parse("2026-12-26"), goal.anchorDate)
        assertDecimal("2550", goal.startValue)
    }

    @Test
    fun `an earlier start date is anchored on the last record up to it`() {
        val strategy = portfolio.strategy()
        record(strategy, "2026-10-01", "100")
        record(strategy, "2026-11-01", "200")
        record(strategy, "2026-12-01", "300")

        val goal = save(strategy, netWorth(startDate = "2026-11-15"))

        assertEquals(LocalDate.parse("2026-11-01"), goal.anchorDate)
        assertDecimal("200", goal.startValue)
    }

    @Test
    fun `a start date before every record is anchored on the first one`() {
        val strategy = portfolio.strategy()
        record(strategy, "2026-10-01", "100")
        record(strategy, "2026-11-01", "200")

        val goal = save(strategy, netWorth(startDate = "2026-01-15"))

        assertEquals(LocalDate.parse("2026-10-01"), goal.anchorDate)
        assertDecimal("100", goal.startValue)
        assertEquals(LocalDate.parse("2026-01-15"), goal.startDate)
    }

    @Test
    fun `without any record the goal is anchored today on the live value`() {
        val strategy = portfolio.strategy()
        portfolio.fund(portfolio.wallet(WalletKind.FUNDS), strategy, contributed = "900", currentValue = "1000")

        val goal = save(strategy, netWorth(startDate = "2026-01-15"))

        assertEquals(LocalDate.parse("2026-12-26"), goal.anchorDate)
        assertDecimal("1000", goal.startValue)
    }

    @Test
    fun `the anchor stays when anything but the start date changes`() {
        val strategy = portfolio.strategy()
        record(strategy, "2026-10-01", "100")
        save(strategy, netWorth(startDate = "2026-11-15"))
        record(strategy, "2026-11-10", "500")

        val edited = save(strategy, netWorth(targetAmount = "900000", startDate = "2026-11-15"))
        val retyped = save(strategy, monthlyIncome(startDate = "2026-11-15"))

        assertEquals(LocalDate.parse("2026-10-01"), edited.anchorDate)
        assertDecimal("100", edited.startValue)
        assertEquals(LocalDate.parse("2026-10-01"), retyped.anchorDate)

        val moved = save(strategy, netWorth(startDate = "2026-11-16"))

        assertEquals(LocalDate.parse("2026-11-10"), moved.anchorDate)
        assertDecimal("500", moved.startValue)
    }

    @Test
    fun `the default strategy has no goal`() {
        val defaultStrategyId = dsl.select(STRATEGIES.EXTERNAL_ID)
            .from(STRATEGIES)
            .where(STRATEGIES.USER_ID.eq(portfolio.adminId))
            .and(STRATEGIES.IS_DEFAULT.isTrue)
            .fetchSingle()
            .value1()!!

        assertEveryMethodAnswers(400, defaultStrategyId)
    }

    @Test
    fun `another user's strategy and an unknown one are not found`() {
        restTestClient.post()
            .uri("/private/v1/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Goal Owner","email":"goal-owner@example.com","password":"Senha123"}""")
            .exchange()
            .expectStatus().is2xxSuccessful
        val otherUserId = dsl.select(USERS.ID).from(USERS).where(USERS.EMAIL.eq("goal-owner@example.com")).fetchSingle().value1()!!

        assertEveryMethodAnswers(404, portfolio.strategy(otherUserId).externalId)
        assertEveryMethodAnswers(404, UUID.randomUUID())
    }

    @Test
    fun `removing a strategy removes its goal and removing a goal keeps the history`() {
        val strategy = portfolio.strategy()
        record(strategy, "2026-10-01", "100")
        save(strategy, netWorth(startDate = "2026-12-26"))
        restTestClient.delete().uri(goalUri(strategy)).exchange().expectStatus().isNoContent()
        assertEquals(1, dsl.fetchCount(STRATEGY_DAILY_SNAPSHOTS, STRATEGY_DAILY_SNAPSHOTS.STRATEGY_ID.eq(strategy.id)))

        save(strategy, netWorth(startDate = "2026-12-26"))
        restTestClient.delete().uri("/private/v1/strategies/${strategy.externalId}").exchange().expectStatus().isNoContent()

        assertEquals(0, dsl.fetchCount(STRATEGY_GOALS, STRATEGY_GOALS.STRATEGY_ID.eq(strategy.id)))
    }

    private fun assertEveryMethodAnswers(status: Int, strategyId: UUID) {
        val uri = "/private/v1/strategies/$strategyId/goal"

        assertEquals(status, statusOf(HttpMethod.GET, uri, null))
        assertEquals(status, statusOf(HttpMethod.PUT, uri, netWorth()))
        assertEquals(status, statusOf(HttpMethod.DELETE, uri, null))
    }

    private fun statusOf(method: HttpMethod, uri: String, body: String?): Int {
        val request = restTestClient.method(method).uri(uri).contentType(MediaType.APPLICATION_JSON)
        val exchange = if (body == null) request.exchange() else request.body(body).exchange()

        return exchange.returnResult(String::class.java).status.value()
    }

    private fun save(strategy: FixtureStrategy, body: String): GoalResponse =
        restTestClient.put()
            .uri(goalUri(strategy))
            .contentType(MediaType.APPLICATION_JSON)
            .body(body)
            .exchange()
            .expectStatus().isOk()
            .returnResult<GoalResponse>()
            .responseBody!!

    private fun goalUri(strategy: FixtureStrategy) = "/private/v1/strategies/${strategy.externalId}/goal"

    private fun netWorth(
        targetAmount: String = "500000",
        contribution: String = "2000",
        realReturn: String = "4",
        startDate: String = "2026-01-15",
    ) = """{"type":"NET_WORTH","targetAmount":$targetAmount,"monthlyContribution":$contribution,""" +
        """"realReturn":$realReturn,"startDate":"$startDate"}"""

    private fun monthlyIncome(income: String = "1500", incomeYield: String = "6", startDate: String = "2026-01-15") =
        """{"type":"MONTHLY_INCOME","monthlyIncome":$income,"incomeYield":$incomeYield,"monthlyContribution":1000,""" +
            """"realReturn":4,"startDate":"$startDate"}"""

    private fun reserve(monthlyCost: String = "8000", coverageMonths: String = "12") =
        """{"type":"EMERGENCY_RESERVE","monthlyCost":$monthlyCost,"coverageMonths":$coverageMonths}"""

    private fun record(strategy: FixtureStrategy, date: String, value: String) {
        dsl.insertInto(STRATEGY_DAILY_SNAPSHOTS)
            .set(STRATEGY_DAILY_SNAPSHOTS.STRATEGY_ID, strategy.id)
            .set(STRATEGY_DAILY_SNAPSHOTS.SNAPSHOT_DATE, LocalDate.parse(date))
            .set(STRATEGY_DAILY_SNAPSHOTS.VALUE, BigDecimal(value))
            .set(STRATEGY_DAILY_SNAPSHOTS.MONEY_IN, BigDecimal.ZERO)
            .set(STRATEGY_DAILY_SNAPSHOTS.MONEY_OUT, BigDecimal.ZERO)
            .set(STRATEGY_DAILY_SNAPSHOTS.RETURN_INDEX, BigDecimal.ONE)
            .execute()
    }

    private fun setUsdRate(rate: String) {
        dsl.update(CURRENCY_RATES)
            .set(CURRENCY_RATES.RATE, BigDecimal(rate))
            .where(CURRENCY_RATES.CURRENCY_CODE.eq("USD"))
            .execute()
    }

    private fun assertDecimal(expected: String, actual: BigDecimal?) {
        assertEquals(0, BigDecimal(expected).compareTo(actual!!), "expected $expected, got $actual")
    }

    @TestConfiguration(proxyBeanMethods = false)
    class FixedClockConfiguration {

        @Bean
        @Primary
        fun fixedClock(): Clock = Clock.fixed(Instant.parse("2026-12-26T15:00:00Z"), ZoneOffset.UTC)
    }
}
