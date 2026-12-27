package br.com.investlog.server.strategygoals

import br.com.investlog.server.jooq.finances.tables.references.CURRENCY_RATES
import br.com.investlog.server.jooq.finances.tables.references.IPCA_INDEX
import br.com.investlog.server.jooq.finances.tables.references.STRATEGY_DAILY_SNAPSHOTS
import br.com.investlog.server.jooq.system.tables.references.USERS
import org.junit.jupiter.api.BeforeEach
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.context.annotation.Primary
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test

@Import(GoalProgressControllerTest.FixedClockConfiguration::class)
class GoalProgressControllerTest : StrategySnapshotTestSupport() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    @BeforeEach
    fun resetInflationAndRecording() {
        setRecording(false)
        dsl.deleteFrom(IPCA_INDEX).execute()
        GoalSamples.variations.forEach { (month, variation) ->
            dsl.insertInto(IPCA_INDEX)
                .set(IPCA_INDEX.REFERENCE_MONTH, month.atDay(1))
                .set(IPCA_INDEX.VARIATION, variation)
                .execute()
        }
    }

    @Test
    fun `a strategy without a goal carries no figures`() {
        get(uriOf(portfolio.strategy()))
            .jsonPath("$.goal").isEmpty()
            .jsonPath("$.currentValue").doesNotExist()
            .jsonPath("$.status").doesNotExist()
    }

    @Test
    fun `answers the figures of a goal beside it`() {
        val strategy = portfolio.strategy()
        portfolio.stock(portfolio.wallet(), strategy, quantity = "3410", price = "100")
        record(strategy, "2026-01-15", "300000", "1")
        record(strategy, "2026-12-20", "340000", "1.1")
        save(strategy, netWorth)
        setRecording(true)

        get(uriOf(strategy))
            .jsonPath("$.goal.type").isEqualTo("NET_WORTH")
            .jsonPath("$.currentValue").isEqualTo(341000.00)
            .jsonPath("$.percentage").isEqualTo(68)
            .jsonPath("$.status").isEqualTo("BEHIND")
            .jsonPath("$.plannedToday").isEqualTo(346182.85)
            .jsonPath("$.forecastMonth").isEqualTo("2030-12")
            .jsonPath("$.plannedMonth").isEqualTo("2030-10")
            .jsonPath("$.nominalReturn").isEqualTo(10.0)
            .jsonPath("$.inflation").isEqualTo(4.128)
            .jsonPath("$.realReturn").isEqualTo(5.6392)
            .jsonPath("$.returnSince").isEqualTo("2026-01-15")
            .jsonPath("$.recording").isEqualTo(true)
            .jsonPath("$.firstRecordDate").isEqualTo("2026-01-15")
            .jsonPath("$.ipca.syncEnabled").isEqualTo(false)
            .jsonPath("$.ipca.lastMonth").isEqualTo("2026-11")
            .jsonPath("$.actual.length()").isEqualTo(3)
            .jsonPath("$.planned[0].nominal").isEqualTo(300000.00)
            .jsonPath("$.projection[0].date").isEqualTo("2026-12-26")
    }

    @Test
    fun `averages the income of the last twelve months in today's money and reais`() {
        val strategy = portfolio.strategy()
        val wallet = portfolio.wallet()
        val payer = portfolio.stock(wallet, strategy, quantity = "367", price = "100")
        val abroad = portfolio.stock(portfolio.wallet(currency = "USD"), strategy, quantity = "1", price = "0.000001")
        setUsdRate("5")
        income(payer, "2026-03-10", "300")
        income(payer, "2026-06-10", "420")
        income(abroad, "2026-09-10", "40")
        income(payer, "2026-12-10", "250")
        income(payer, "2025-12-26", "999")
        income(portfolio.stock(wallet, null, quantity = "1", price = "1"), "2026-12-10", "999")
        save(strategy, """{"type":"MONTHLY_INCOME","monthlyIncome":1500,"incomeYield":6,"monthlyContribution":1000,"realReturn":4,"startDate":"2026-12-26"}""")

        get(uriOf(strategy))
            .jsonPath("$.averageMonthlyIncome").isEqualTo(98.58)
            .jsonPath("$.requiredAmount").isEqualTo(300000.00)
            .jsonPath("$.percentage").isEqualTo(12)
            .jsonPath("$.forecastMonth").isEqualTo("2041-07")
    }

    @Test
    fun `answers the months a reserve covers, without forecast or plan`() {
        val strategy = portfolio.strategy()
        portfolio.stock(portfolio.wallet(), strategy, quantity = "6455", price = "10")
        save(strategy, """{"type":"EMERGENCY_RESERVE","monthlyCost":8000,"coverageMonths":12}""")

        get(uriOf(strategy))
            .jsonPath("$.status").isEqualTo("MISSING")
            .jsonPath("$.percentage").isEqualTo(67)
            .jsonPath("$.coveredMonths").isEqualTo(8.1)
            .jsonPath("$.missingMonths").isEqualTo(3.9)
            .jsonPath("$.missingAmount").isEqualTo(31450.00)
            .jsonPath("$.forecastMonth").isEmpty
            .jsonPath("$.planned").isEmpty
            .jsonPath("$.projection").isEmpty
    }

    @Test
    fun `lists the goals of the user in the order of the strategies`() {
        val reserved = portfolio.strategy()
        portfolio.strategy()
        val accumulating = portfolio.strategy()
        portfolio.stock(portfolio.wallet(), reserved, quantity = "6455", price = "10")
        save(accumulating, netWorth)
        save(reserved, """{"type":"EMERGENCY_RESERVE","monthlyCost":8000,"coverageMonths":12}""")
        saveForAnotherUser()

        get("/private/v1/goals")
            .jsonPath("$.length()").isEqualTo(2)
            .jsonPath("$[0].strategyId").isEqualTo(reserved.externalId.toString())
            .jsonPath("$[0].type").isEqualTo("EMERGENCY_RESERVE")
            .jsonPath("$[0].status").isEqualTo("MISSING")
            .jsonPath("$[0].percentage").isEqualTo(67)
            .jsonPath("$[0].currentValue").isEqualTo(64550.00)
            .jsonPath("$[0].requiredAmount").isEqualTo(96000.00)
            .jsonPath("$[0].coveredMonths").isEqualTo(8.1)
            .jsonPath("$[0].coverageMonths").isEqualTo(12)
            .jsonPath("$[0].missingMonths").isEqualTo(3.9)
            .jsonPath("$[1].strategyId").isEqualTo(accumulating.externalId.toString())
            .jsonPath("$[1].targetAmount").isEqualTo(500000)
            .jsonPath("$[1].percentage").isEqualTo(0)
    }

    private val netWorth =
        """{"type":"NET_WORTH","targetAmount":500000,"monthlyContribution":2000,"realReturn":4,"startDate":"2026-01-15"}"""

    private fun saveForAnotherUser() {
        restTestClient.post()
            .uri("/private/v1/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Progress Owner","email":"progress-owner@example.com","password":"Senha123"}""")
            .exchange()
            .expectStatus().is2xxSuccessful
        val otherUserId = dsl.select(USERS.ID).from(USERS).where(USERS.EMAIL.eq("progress-owner@example.com")).fetchSingle().value1()!!
        val strategyId = portfolio.strategy(otherUserId).id

        dsl.execute(
            "INSERT INTO finances.strategy_goals (strategy_id, goal_type, monthly_cost, coverage_months) " +
                "VALUES ($strategyId, 'EMERGENCY_RESERVE', 1, 1)",
        )
    }

    private fun setRecording(enabled: Boolean) {
        restTestClient.patch()
            .uri("/private/v1/configurations/wallet_snapshot_enabled")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"value":"$enabled"}""")
            .exchange()
            .expectStatus().isOk()
    }

    private fun get(uri: String) = restTestClient.get()
        .uri(uri)
        .exchange()
        .expectStatus().isOk()
        .expectBody()

    private fun save(strategy: FixtureStrategy, body: String) {
        restTestClient.put()
            .uri(uriOf(strategy))
            .contentType(MediaType.APPLICATION_JSON)
            .body(body)
            .exchange()
            .expectStatus().isOk()
    }

    private fun uriOf(strategy: FixtureStrategy) = "/private/v1/strategies/${strategy.externalId}/goal"

    private fun income(holding: FixtureHolding, date: String, net: String) {
        dsl.execute(
            "INSERT INTO finances.stock_income (stock_holding_id, income_type, income_date, gross_amount) " +
                "VALUES (${holding.id}, 'DIVIDEND', DATE '$date', $net)",
        )
    }

    private fun record(strategy: FixtureStrategy, date: String, value: String, index: String) {
        dsl.insertInto(STRATEGY_DAILY_SNAPSHOTS)
            .set(STRATEGY_DAILY_SNAPSHOTS.STRATEGY_ID, strategy.id)
            .set(STRATEGY_DAILY_SNAPSHOTS.SNAPSHOT_DATE, LocalDate.parse(date))
            .set(STRATEGY_DAILY_SNAPSHOTS.VALUE, BigDecimal(value))
            .set(STRATEGY_DAILY_SNAPSHOTS.MONEY_IN, BigDecimal.ZERO)
            .set(STRATEGY_DAILY_SNAPSHOTS.MONEY_OUT, BigDecimal.ZERO)
            .set(STRATEGY_DAILY_SNAPSHOTS.RETURN_INDEX, BigDecimal(index))
            .execute()
    }

    private fun setUsdRate(rate: String) {
        dsl.update(CURRENCY_RATES)
            .set(CURRENCY_RATES.RATE, BigDecimal(rate))
            .where(CURRENCY_RATES.CURRENCY_CODE.eq("USD"))
            .execute()
    }

    @TestConfiguration(proxyBeanMethods = false)
    class FixedClockConfiguration {

        @Bean
        @Primary
        fun fixedClock(): Clock = Clock.fixed(Instant.parse("2026-12-26T15:00:00Z"), ZoneOffset.UTC)
    }
}
