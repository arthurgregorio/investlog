package br.com.investlog.server.walletdetail

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.jooq.finances.tables.references.RESULTS
import br.com.investlog.server.jooq.finances.tables.references.STOCK_HOLDINGS
import br.com.investlog.server.shared.security.MutableClock
import br.com.investlog.server.stockholdings.rest.payloads.StockHoldingResponse
import br.com.investlog.server.typelists.rest.payloads.TypeResponse
import br.com.investlog.server.wallets.rest.payloads.WalletResponse
import br.com.investlog.server.walletsnapshots.services.WalletSnapshotService
import org.jooq.DSLContext
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Order
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlin.test.Test

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class WalletDetailControllerTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    @Autowired
    lateinit var walletSnapshotService: WalletSnapshotService

    @Autowired
    lateinit var dsl: DSLContext

    lateinit var walletId: UUID
    lateinit var emptyWalletId: UUID
    lateinit var stockTypeId: UUID

    @BeforeAll
    fun setup() {
        walletId = createWallet("Detail Wallet")
        emptyWalletId = createWallet("Empty Wallet")

        stockTypeId = restTestClient.post()
            .uri("/private/v1/holding-types")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Ação ON","kinds":["STOCKS"]}""")
            .exchange()
            .returnResult<TypeResponse>()
            .responseBody!!
            .id

        // PETR4 gains: 100 × 35 invested, worth 100 × 38.50 → +10%.
        createStockHolding("PETR4", "100", "35.00", "38.50", "2024-01-15")
        // VALE3 loses: 50 × 20 invested, worth 50 × 18 → -10%.
        createStockHolding("VALE3", "50", "20.00", "18.00", "2024-03-20")
    }

    private fun createWallet(name: String): UUID = restTestClient.post()
        .uri("/private/v1/wallets")
        .contentType(MediaType.APPLICATION_JSON)
        .body("""{"name":"$name","kind":"stocks","currency":"BRL"}""")
        .exchange()
        .returnResult<WalletResponse>()
        .responseBody!!
        .id

    private fun createStockHolding(
        ticker: String,
        quantity: String,
        price: String,
        currentPrice: String?,
        lotDate: String,
        targetWalletId: UUID = walletId,
    ): UUID =
        restTestClient.post()
            .uri("/private/v1/wallets/$targetWalletId/stock-holdings")
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {
                  "typeId":"$stockTypeId",
                  "ticker":"$ticker",
                  "name":"Holding $ticker",
                  ${currentPrice?.let { "\"currentPrice\":$it," }.orEmpty()}
                  "lot":{"lotDate":"$lotDate","quantity":$quantity,"price":$price}
                }
                """.trimIndent()
            )
            .exchange()
            .expectStatus().isCreated()
            .returnResult<StockHoldingResponse>()
            .responseBody!!
            .id

    @Test
    @Order(1)
    fun `returns every section in one response for a wallet that has holdings`() {
        restTestClient.get()
            .uri("/private/v1/wallets/$walletId/detail")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.name").isEqualTo("Detail Wallet")
            .jsonPath("$.kind").isEqualTo("STOCKS")
            .jsonPath("$.currency").isEqualTo("BRL")
            .jsonPath("$.totalInvested").isEqualTo(4500.0)
            .jsonPath("$.currentValue").isEqualTo(4750.0)
            .jsonPath("$.gain").isEqualTo(250.0)
            .jsonPath("$.bestPerformer.ticker").isEqualTo("PETR4")
            .jsonPath("$.worstPerformer.ticker").isEqualTo("VALE3")
            .jsonPath("$.largestHoldingName").isEqualTo("Holding PETR4")
            .jsonPath("$.activity.transactionCount").isEqualTo(2)
            .jsonPath("$.activity.investmentCount").isEqualTo(2)
    }

    @Test
    @Order(2)
    fun `header figures match what the wallets endpoint reports for the same wallet`() {
        val wallet = restTestClient.get()
            .uri("/private/v1/wallets/$walletId")
            .exchange()
            .expectStatus().isOk()
            .returnResult<WalletResponse>()
            .responseBody!!

        restTestClient.get()
            .uri("/private/v1/wallets/$walletId/detail")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.totalInvested").isEqualTo(wallet.totalInvested.toDouble())
            .jsonPath("$.currentValue").isEqualTo(wallet.currentValue!!.toDouble())
            .jsonPath("$.gain").isEqualTo(wallet.gain!!.toDouble())
    }

    @Test
    @Order(3)
    fun `reports the largest holding's share of the wallet so the client can flag concentration`() {
        restTestClient.get()
            .uri("/private/v1/wallets/$walletId/detail")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            // PETR4 is 3850 of 4750 — above the 50% the client warns on.
            .jsonPath("$.largestHoldingShare").value<Double> { share ->
                assert(share > 50.0) { "expected PETR4 to exceed 50% of the wallet, got $share" }
            }
    }

    @Test
    @Order(4)
    fun `counts every purchase and ages the wallet from the oldest one in the activity section`() {
        restTestClient.get()
            .uri("/private/v1/wallets/$walletId/detail")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.activity.transactionCount").isEqualTo(2)
            .jsonPath("$.activity.walletAgeInDays").isEqualTo(ChronoUnit.DAYS.between(LocalDate.parse("2024-01-15"), LocalDate.of(2026, 12, 21)).toInt())
            .jsonPath("$.activity.lastTransactionDate").doesNotExist()
    }

    @Test
    @Order(5)
    fun `a wallet with no snapshots yet returns an empty series and null deltas`() {
        restTestClient.get()
            .uri("/private/v1/wallets/$walletId/detail")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.series").isEmpty()
            .jsonPath("$.dayChange").doesNotExist()
            .jsonPath("$.weekChange").doesNotExist()
            .jsonPath("$.monthChange").doesNotExist()
    }

    @Test
    @Order(6)
    fun `returns the snapshot series once the capture job has run`() {
        walletSnapshotService.captureSnapshots(LocalDate.of(2026, 9, 19))

        restTestClient.get()
            .uri("/private/v1/wallets/$walletId/detail")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.series.length()").isEqualTo(1)
            .jsonPath("$.series[0].snapshotDate").isEqualTo("2026-09-19")
            .jsonPath("$.series[0].currentValue").isEqualTo(4750.0)
    }

    @Test
    @Order(7)
    fun `computes the day change as the difference against the snapshot a day back`() {
        walletSnapshotService.captureSnapshots(LocalDate.of(2026, 9, 20))

        restTestClient.get()
            .uri("/private/v1/wallets/$walletId/detail")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.series.length()").isEqualTo(2)
            .jsonPath("$.dayChange").isEqualTo(0.0)
    }

    @Test
    @Order(8)
    fun `a wallet with no holdings returns zeroed figures rather than failing`() {
        restTestClient.get()
            .uri("/private/v1/wallets/$emptyWalletId/detail")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.totalInvested").isEqualTo(0)
            .jsonPath("$.currentValue").isEqualTo(0)
            .jsonPath("$.gain").isEqualTo(0)
            .jsonPath("$.gainPct").doesNotExist()
            .jsonPath("$.bestPerformer").doesNotExist()
            .jsonPath("$.worstPerformer").doesNotExist()
            .jsonPath("$.largestHoldingName").doesNotExist()
            .jsonPath("$.activity.transactionCount").isEqualTo(0)
            .jsonPath("$.activity.investmentCount").isEqualTo(0)
            .jsonPath("$.activity.walletAgeInDays").doesNotExist()
    }

    @Test
    @Order(9)
    fun `an unknown wallet returns 404`() {
        restTestClient.get()
            .uri("/private/v1/wallets/${UUID.randomUUID()}/detail")
            .exchange()
            .expectStatus().isNotFound()
    }

    @Test
    @Order(10)
    fun `a completed holding is left out of every figure even when it keeps a cost basis residue`() {
        val completedWalletId = createWallet("Completed Wallet")
        createStockHolding("ITUB4", "10", "30.00", "33.00", "2024-01-15", completedWalletId)
        val exitedHoldingId = createStockHolding("BBDC4", "3", "10.00", "15.00", "2024-02-15", completedWalletId)

        restTestClient.post()
            .uri("/private/v1/wallets/$completedWalletId/stock-holdings/$exitedHoldingId/withdrawals")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"resultDate":"2024-06-01","quantity":3,"unitPrice":15.00}""")
            .exchange()
            .expectStatus().isCreated()

        val exitedInternalId = dsl.select(STOCK_HOLDINGS.ID)
            .from(STOCK_HOLDINGS)
            .where(STOCK_HOLDINGS.EXTERNAL_ID.eq(exitedHoldingId))
            .fetchSingle(STOCK_HOLDINGS.ID)
        dsl.update(RESULTS)
            .set(RESULTS.COST_BASIS, RESULTS.COST_BASIS.minus(BigDecimal("0.0000000001")))
            .where(RESULTS.STOCK_HOLDING_ID.eq(exitedInternalId))
            .execute()

        restTestClient.get()
            .uri("/private/v1/wallets/$completedWalletId/detail")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.totalInvested").isEqualTo(300.0)
            .jsonPath("$.currentValue").isEqualTo(375.0)
            .jsonPath("$.cash").isEqualTo(45.0)
            .jsonPath("$.bestPerformer.ticker").isEqualTo("ITUB4")
            .jsonPath("$.worstPerformer.ticker").isEqualTo("ITUB4")
            .jsonPath("$.largestHoldingName").isEqualTo("Holding ITUB4")
            .jsonPath("$.activity.investmentCount").isEqualTo(1)
    }

    @Test
    @Order(11)
    fun `a holding without a price is left out of the gain and of the performers`() {
        val partlyPricedWalletId = createWallet("Partly Priced Wallet")
        createStockHolding("WEGE3", "10", "30.00", "33.00", "2024-01-15", partlyPricedWalletId)
        createStockHolding("MGLU3", "10", "50.00", null, "2024-01-15", partlyPricedWalletId)

        restTestClient.get()
            .uri("/private/v1/wallets/$partlyPricedWalletId/detail")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.totalInvested").isEqualTo(800.0)
            .jsonPath("$.currentValue").isEqualTo(330.0)
            .jsonPath("$.gain").isEqualTo(30.0)
            .jsonPath("$.gainPct").isEqualTo(10.0)
            .jsonPath("$.bestPerformer.ticker").isEqualTo("WEGE3")
            .jsonPath("$.worstPerformer.ticker").isEqualTo("WEGE3")
    }

    @Test
    @Order(12)
    fun `a wallet where no holding has a price has no gain`() {
        val unpricedWalletId = createWallet("Unpriced Wallet")
        createStockHolding("RENT3", "10", "50.00", null, "2024-01-15", unpricedWalletId)

        restTestClient.get()
            .uri("/private/v1/wallets/$unpricedWalletId/detail")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.gain").doesNotExist()
            .jsonPath("$.gainPct").doesNotExist()
            .jsonPath("$.worstPerformer").doesNotExist()
    }

    @Test
    @Order(13)
    fun `the wallet's age is counted up to today in Sao Paulo`() {
        val expectedAge = ChronoUnit.DAYS.between(LocalDate.of(2024, 1, 15), LocalDate.of(2026, 12, 21)).toInt()

        restTestClient.get()
            .uri("/private/v1/wallets/$walletId/detail")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.activity.walletAgeInDays").isEqualTo(expectedAge)
    }

    @TestConfiguration
    class FixedClockConfiguration {

        @Bean
        @Primary
        fun walletDetailTestClock(): Clock = MutableClock(Instant.parse("2026-12-22T01:30:00Z"))
    }
}
