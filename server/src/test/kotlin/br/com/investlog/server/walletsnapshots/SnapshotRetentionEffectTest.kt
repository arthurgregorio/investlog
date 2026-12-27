package br.com.investlog.server.walletsnapshots

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.config.testConfigurations
import br.com.investlog.server.configurations.services.ConfigurationService
import br.com.investlog.server.jooq.finances.enums.WalletKind
import br.com.investlog.server.jooq.finances.tables.references.HOLDING_DAILY_SNAPSHOTS
import br.com.investlog.server.jooq.finances.tables.references.STOCK_HOLDINGS
import br.com.investlog.server.jooq.finances.tables.references.WALLETS
import br.com.investlog.server.jooq.finances.tables.references.WALLET_DAILY_SNAPSHOTS
import br.com.investlog.server.notifications.repositories.NotificationRecipientRepository
import br.com.investlog.server.notifications.services.PerformanceReport
import br.com.investlog.server.notifications.services.PerformanceReportKind
import br.com.investlog.server.notifications.services.PerformanceReportService
import br.com.investlog.server.notifications.services.ReportPeriod
import br.com.investlog.server.overview.rest.payloads.MonthSummaryResponse
import br.com.investlog.server.overview.rest.payloads.SeriesPointResponse
import br.com.investlog.server.shared.security.DemoModeGuard
import br.com.investlog.server.stockholdings.rest.payloads.StockHoldingResponse
import br.com.investlog.server.typelists.rest.payloads.TypeResponse
import br.com.investlog.server.wallets.rest.payloads.WalletResponse
import br.com.investlog.server.walletsnapshots.scheduler.SnapshotRetentionScheduler
import br.com.investlog.server.walletsnapshots.services.WalletSnapshotService
import org.jooq.DSLContext
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import java.math.BigDecimal
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SnapshotRetentionEffectTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    @Autowired
    lateinit var dsl: DSLContext

    @Autowired
    lateinit var walletSnapshotService: WalletSnapshotService

    @Autowired
    lateinit var configurationService: ConfigurationService

    @Autowired
    lateinit var performanceReportService: PerformanceReportService

    @Autowired
    lateinit var notificationRecipientRepository: NotificationRecipientRepository

    private val zone: ZoneId = ZoneId.of("America/Sao_Paulo")
    private val currentMonth: YearMonth = YearMonth.from(LocalDate.now(zone))

    @BeforeAll
    fun setup() {
        val walletExternalId = createWallet()
        val holdingExternalIds = listOf(createStock(walletExternalId, "RISE3", "12"), createStock(walletExternalId, "FALL3", "8"))
        val walletId = dsl.select(WALLETS.ID).from(WALLETS).where(WALLETS.EXTERNAL_ID.eq(walletExternalId)).fetchSingle().value1()!!
        val holdingIds = holdingExternalIds.map { holdingExternalId ->
            dsl.select(STOCK_HOLDINGS.ID).from(STOCK_HOLDINGS).where(STOCK_HOLDINGS.EXTERNAL_ID.eq(holdingExternalId)).fetchSingle().value1()!!
        }

        val snapshotDates = (6L downTo 1L).flatMap { monthsAgo ->
            val month = currentMonth.minusMonths(monthsAgo)
            listOf(month.atDay(3), month.atDay(17), month.atEndOfMonth())
                .filter { date -> monthsAgo == 1L || date != month.atEndOfMonth() }
        }

        snapshotDates.forEachIndexed { index, date ->
            recordWalletSnapshot(walletId, date, gain = BigDecimal(index + 1))
            holdingIds.forEach { holdingId -> recordHoldingSnapshot(walletId, holdingId, date, price = BigDecimal(5 + index)) }
        }
    }

    @Test
    fun `two months leaves the series, this month and the month-end report exactly as they were`() {
        restTestClient.patch()
            .uri("/private/v1/configurations/snapshot_retention")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"value":"TWO_MONTHS"}""")
            .exchange()
            .expectStatus().isOk()
        val runInstant = currentMonth.atDay(1).atTime(3, 0).atZone(zone).toInstant()
        val seriesBefore = series()
        val monthBefore = month()
        val reportBefore = assertNotNull(monthEndReport())
        val snapshotCountBefore = dsl.fetchCount(WALLET_DAILY_SNAPSHOTS)
        val holdingSnapshotCountBefore = dsl.fetchCount(HOLDING_DAILY_SNAPSHOTS)

        SnapshotRetentionScheduler(walletSnapshotService, configurationService, DemoModeGuard(testConfigurations(demoModeEnabled = false)), Clock.fixed(runInstant, zone))
            .deleteExpiredSnapshots()

        assertTrue(dsl.fetchCount(WALLET_DAILY_SNAPSHOTS) < snapshotCountBefore)
        assertTrue(dsl.fetchCount(HOLDING_DAILY_SNAPSHOTS) < holdingSnapshotCountBefore)
        assertTrue(seriesBefore.first().marketValued)
        assertNotNull(monthBefore.currentResultChange)
        assertNotNull(monthBefore.bestMover)
        assertNotNull(reportBefore.month?.bestMover)
        assertEquals(seriesBefore, series())
        assertEquals(monthBefore, month())
        assertEquals(reportBefore, monthEndReport())
    }

    private fun monthEndReport(): PerformanceReport? {
        val period = ReportPeriod.dueOn(currentMonth.atDay(1)).single { period -> period.kind == PerformanceReportKind.MONTH_END }

        return performanceReportService.build(notificationRecipientRepository.findAll().single(), period)
    }

    private fun month(): MonthSummaryResponse = restTestClient.get()
        .uri("/private/v1/overview/month")
        .exchange()
        .expectStatus().isOk()
        .returnResult<MonthSummaryResponse>()
        .responseBody!!

    private fun series(): List<SeriesPointResponse> = restTestClient.get()
        .uri("/private/v1/overview/series")
        .exchange()
        .expectStatus().isOk()
        .returnResult<List<SeriesPointResponse>>()
        .responseBody!!

    private fun createWallet(): UUID = restTestClient.post()
        .uri("/private/v1/wallets")
        .contentType(MediaType.APPLICATION_JSON)
        .body("""{"name":"Effect Stocks","kind":"stocks","currency":"BRL"}""")
        .exchange()
        .returnResult<WalletResponse>()
        .responseBody!!
        .id

    private fun createStock(walletExternalId: UUID, ticker: String, currentPrice: String): UUID {
        val typeId = restTestClient.post()
            .uri("/private/v1/holding-types")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Effect $ticker","kinds":["STOCKS"]}""")
            .exchange()
            .returnResult<TypeResponse>()
            .responseBody!!
            .id
        val lotDate = currentMonth.minusMonths(6).atDay(2)

        return restTestClient.post()
            .uri("/private/v1/wallets/$walletExternalId/stock-holdings")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"typeId":"$typeId","ticker":"$ticker","currentPrice":$currentPrice,"lot":{"lotDate":"$lotDate","quantity":10,"price":10}}""")
            .exchange()
            .expectStatus().isCreated()
            .returnResult<StockHoldingResponse>()
            .responseBody!!
            .id
    }

    private fun recordWalletSnapshot(walletId: Long, date: LocalDate, gain: BigDecimal) {
        dsl.insertInto(WALLET_DAILY_SNAPSHOTS)
            .set(WALLET_DAILY_SNAPSHOTS.WALLET_ID, walletId)
            .set(WALLET_DAILY_SNAPSHOTS.SNAPSHOT_DATE, date)
            .set(WALLET_DAILY_SNAPSHOTS.CURRENT_VALUE, BigDecimal("200"))
            .set(WALLET_DAILY_SNAPSHOTS.TOTAL_INVESTED, BigDecimal("200"))
            .set(WALLET_DAILY_SNAPSHOTS.GAIN, gain)
            .set(WALLET_DAILY_SNAPSHOTS.GAIN_PCT, BigDecimal.ZERO)
            .execute()
    }

    private fun recordHoldingSnapshot(walletId: Long, holdingId: Long, date: LocalDate, price: BigDecimal) {
        dsl.insertInto(HOLDING_DAILY_SNAPSHOTS)
            .set(HOLDING_DAILY_SNAPSHOTS.KIND, WalletKind.STOCKS)
            .set(HOLDING_DAILY_SNAPSHOTS.HOLDING_ID, holdingId)
            .set(HOLDING_DAILY_SNAPSHOTS.WALLET_ID, walletId)
            .set(HOLDING_DAILY_SNAPSHOTS.SNAPSHOT_DATE, date)
            .set(HOLDING_DAILY_SNAPSHOTS.CURRENT_PRICE, price)
            .set(HOLDING_DAILY_SNAPSHOTS.COST_BASIS, BigDecimal.ZERO)
            .execute()
    }
}
