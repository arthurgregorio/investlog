package br.com.investlog.server.walletsnapshots

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.config.testConfigurations
import br.com.investlog.server.configurations.SnapshotRetention
import br.com.investlog.server.configurations.services.ConfigurationService
import br.com.investlog.server.jooq.finances.enums.WalletKind
import br.com.investlog.server.jooq.finances.tables.references.HOLDING_DAILY_SNAPSHOTS
import br.com.investlog.server.jooq.finances.tables.references.WALLETS
import br.com.investlog.server.jooq.finances.tables.references.WALLET_DAILY_SNAPSHOTS
import br.com.investlog.server.jooq.system.tables.references.CONFIGURATIONS
import br.com.investlog.server.shared.security.DemoModeGuard
import br.com.investlog.server.stockholdings.rest.payloads.StockHoldingResponse
import br.com.investlog.server.typelists.rest.payloads.TypeResponse
import br.com.investlog.server.wallets.rest.payloads.WalletResponse
import br.com.investlog.server.walletsnapshots.repositories.WalletSnapshotRepository
import br.com.investlog.server.walletsnapshots.scheduler.SnapshotRetentionScheduler
import br.com.investlog.server.walletsnapshots.services.WalletSnapshotService
import org.jooq.DSLContext
import org.jooq.impl.DSL
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SnapshotRetentionSchedulerTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    @Autowired
    lateinit var dsl: DSLContext

    @Autowired
    lateinit var walletSnapshotService: WalletSnapshotService

    @Autowired
    lateinit var walletSnapshotRepository: WalletSnapshotRepository

    @Autowired
    lateinit var configurationService: ConfigurationService

    var firstWalletId = 0L
    var secondWalletId = 0L

    @BeforeAll
    fun setup() {
        firstWalletId = createWallet("Retention Stocks")
        secondWalletId = createWallet("Retention Empty")

        val stockTypeId = restTestClient.post()
            .uri("/private/v1/holding-types")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Retention Type","kinds":["STOCKS"]}""")
            .exchange()
            .returnResult<TypeResponse>()
            .responseBody!!
            .id

        restTestClient.post()
            .uri("/private/v1/wallets/${externalIdOf(firstWalletId)}/stock-holdings")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"typeId":"$stockTypeId","ticker":"KEEP3","currentPrice":12,"lot":{"lotDate":"2025-01-10","quantity":10,"price":10}}""")
            .exchange()
            .expectStatus().isCreated()
            .returnResult<StockHoldingResponse>()
    }

    @BeforeEach
    fun clearSnapshots() {
        dsl.deleteFrom(HOLDING_DAILY_SNAPSHOTS).execute()
        dsl.deleteFrom(WALLET_DAILY_SNAPSHOTS).execute()
    }

    @Test
    fun `two months keeps the last two months and the latest wallet snapshot of each older month`() {
        assertRetention(SnapshotRetention.TWO_MONTHS, cutoff = LocalDate.of(2026, 10, 1))
    }

    @Test
    fun `six months keeps the last six months and the latest wallet snapshot of each older month`() {
        assertRetention(SnapshotRetention.SIX_MONTHS, cutoff = LocalDate.of(2026, 6, 1))
    }

    @Test
    fun `one year keeps the last year and the latest wallet snapshot of each older month`() {
        assertRetention(SnapshotRetention.ONE_YEAR, cutoff = LocalDate.of(2025, 12, 1))
    }

    @Test
    fun `no table other than the two snapshot tables loses a row`() {
        choose(SnapshotRetention.TWO_MONTHS)
        recordWalletSnapshot(firstWalletId, LocalDate.of(2026, 1, 2))
        recordWalletSnapshot(firstWalletId, LocalDate.of(2026, 1, 3))
        recordHoldingSnapshot(LocalDate.of(2026, 1, 2))
        val rowCountsBefore = otherTableRowCounts()

        scheduler().deleteExpiredSnapshots()

        assertEquals(listOf(LocalDate.of(2026, 1, 3)), walletSnapshotDates(firstWalletId))
        assertEquals(emptyList(), holdingSnapshotDates())
        assertTrue(rowCountsBefore.getValue("finances.stock_lots") > 0)
        assertEquals(rowCountsBefore, otherTableRowCounts())
    }

    @Test
    fun `keeping the history forever deletes nothing`() {
        choose(SnapshotRetention.FOREVER)

        assertNothingDeleted(scheduler())
    }

    @Test
    fun `demo mode deletes nothing even with a limit chosen`() {
        choose(SnapshotRetention.TWO_MONTHS)

        assertNothingDeleted(scheduler(demoModeGuard = DemoModeGuard(testConfigurations(demoModeEnabled = true))))
    }

    @Test
    fun `an unknown stored value counts as forever`() {
        dsl.update(CONFIGURATIONS)
            .set(CONFIGURATIONS.VALUE, "ONE_WEEK")
            .where(CONFIGURATIONS.KEY.eq("snapshot_retention"))
            .execute()
        configurationService.loadCache()

        assertEquals(SnapshotRetention.FOREVER, configurationService.snapshotRetention())
        assertNothingDeleted(scheduler())
    }

    @Test
    fun `the current month is the one in Sao Paulo, not in UTC`() {
        choose(SnapshotRetention.TWO_MONTHS)
        recordHoldingSnapshot(LocalDate.of(2026, 8, 31))
        recordHoldingSnapshot(LocalDate.of(2026, 9, 1))

        scheduler(Instant.parse("2026-12-01T02:00:00Z")).deleteExpiredSnapshots()

        assertEquals(listOf(LocalDate.of(2026, 9, 1)), holdingSnapshotDates())
    }

    @Test
    fun `a failed cleanup is logged instead of breaking the scheduler`() {
        choose(SnapshotRetention.TWO_MONTHS)
        val failingService = object : WalletSnapshotService(walletSnapshotRepository) {
            override fun deleteSnapshotsBefore(cutoff: LocalDate) = error("Falha simulada")
        }

        assertNothingDeleted(scheduler(service = failingService))
    }

    private fun assertRetention(retention: SnapshotRetention, cutoff: LocalDate) {
        choose(retention)
        val oneMonthBefore = cutoff.minusMonths(1)
        val twoMonthsBefore = cutoff.minusMonths(2)
        val sameMonthOfThePreviousYear = oneMonthBefore.minusYears(1)

        val keptOfFirstWallet = listOf(
            sameMonthOfThePreviousYear.withDayOfMonth(14),
            twoMonthsBefore.withDayOfMonth(27),
            oneMonthBefore.withDayOfMonth(20),
            cutoff,
            cutoff.plusDays(1),
        )
        val deletedOfFirstWallet = listOf(
            sameMonthOfThePreviousYear.withDayOfMonth(2),
            twoMonthsBefore.withDayOfMonth(3),
            oneMonthBefore.withDayOfMonth(5),
        )
        val keptOfSecondWallet = listOf(twoMonthsBefore.withDayOfMonth(12), cutoff.minusDays(1), cutoff)
        val deletedOfSecondWallet = listOf(twoMonthsBefore.withDayOfMonth(10), cutoff.minusDays(2))
        val keptOfHolding = listOf(cutoff, cutoff.plusDays(1))
        val deletedOfHolding = listOf(twoMonthsBefore.withDayOfMonth(27), cutoff.minusDays(2), cutoff.minusDays(1))

        (keptOfFirstWallet + deletedOfFirstWallet).forEach { date -> recordWalletSnapshot(firstWalletId, date) }
        (keptOfSecondWallet + deletedOfSecondWallet).forEach { date -> recordWalletSnapshot(secondWalletId, date) }
        (keptOfHolding + deletedOfHolding).forEach { date -> recordHoldingSnapshot(date) }

        scheduler().deleteExpiredSnapshots()

        assertEquals(keptOfFirstWallet, walletSnapshotDates(firstWalletId))
        assertEquals(keptOfSecondWallet, walletSnapshotDates(secondWalletId))
        assertEquals(keptOfHolding, holdingSnapshotDates())
    }

    private fun assertNothingDeleted(scheduler: SnapshotRetentionScheduler) {
        val dates = listOf(LocalDate.of(2020, 1, 1), LocalDate.of(2020, 1, 2))
        dates.forEach { date -> recordWalletSnapshot(firstWalletId, date) }
        dates.forEach { date -> recordHoldingSnapshot(date) }

        scheduler.deleteExpiredSnapshots()

        assertEquals(dates, walletSnapshotDates(firstWalletId))
        assertEquals(dates, holdingSnapshotDates())
    }

    private fun scheduler(
        instant: Instant = Instant.parse("2026-12-01T06:00:00Z"),
        service: WalletSnapshotService = walletSnapshotService,
        demoModeGuard: DemoModeGuard = DemoModeGuard(testConfigurations(demoModeEnabled = false)),
    ) = SnapshotRetentionScheduler(service, configurationService, demoModeGuard, Clock.fixed(instant, ZoneOffset.UTC))

    private fun choose(retention: SnapshotRetention) {
        restTestClient.patch()
            .uri("/private/v1/configurations/snapshot_retention")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"value":"${retention.name}"}""")
            .exchange()
            .expectStatus().isOk()
    }

    private fun createWallet(name: String): Long {
        val externalId = restTestClient.post()
            .uri("/private/v1/wallets")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"$name","kind":"stocks","currency":"BRL"}""")
            .exchange()
            .returnResult<WalletResponse>()
            .responseBody!!
            .id

        return dsl.select(WALLETS.ID).from(WALLETS).where(WALLETS.EXTERNAL_ID.eq(externalId)).fetchSingle().value1()!!
    }

    private fun externalIdOf(walletId: Long) =
        dsl.select(WALLETS.EXTERNAL_ID).from(WALLETS).where(WALLETS.ID.eq(walletId)).fetchSingle().value1()!!

    private fun recordWalletSnapshot(walletId: Long, date: LocalDate) {
        dsl.insertInto(WALLET_DAILY_SNAPSHOTS)
            .set(WALLET_DAILY_SNAPSHOTS.WALLET_ID, walletId)
            .set(WALLET_DAILY_SNAPSHOTS.SNAPSHOT_DATE, date)
            .set(WALLET_DAILY_SNAPSHOTS.CURRENT_VALUE, BigDecimal.ZERO)
            .set(WALLET_DAILY_SNAPSHOTS.TOTAL_INVESTED, BigDecimal.ZERO)
            .set(WALLET_DAILY_SNAPSHOTS.GAIN, BigDecimal.ZERO)
            .set(WALLET_DAILY_SNAPSHOTS.GAIN_PCT, BigDecimal.ZERO)
            .execute()
    }

    private fun recordHoldingSnapshot(date: LocalDate) {
        dsl.insertInto(HOLDING_DAILY_SNAPSHOTS)
            .set(HOLDING_DAILY_SNAPSHOTS.KIND, WalletKind.STOCKS)
            .set(HOLDING_DAILY_SNAPSHOTS.HOLDING_ID, 1L)
            .set(HOLDING_DAILY_SNAPSHOTS.WALLET_ID, firstWalletId)
            .set(HOLDING_DAILY_SNAPSHOTS.SNAPSHOT_DATE, date)
            .set(HOLDING_DAILY_SNAPSHOTS.COST_BASIS, BigDecimal.ZERO)
            .execute()
    }

    private fun walletSnapshotDates(walletId: Long): List<LocalDate> =
        dsl.select(WALLET_DAILY_SNAPSHOTS.SNAPSHOT_DATE)
            .from(WALLET_DAILY_SNAPSHOTS)
            .where(WALLET_DAILY_SNAPSHOTS.WALLET_ID.eq(walletId))
            .orderBy(WALLET_DAILY_SNAPSHOTS.SNAPSHOT_DATE)
            .fetch { record -> record.value1()!! }

    private fun holdingSnapshotDates(): List<LocalDate> =
        dsl.select(HOLDING_DAILY_SNAPSHOTS.SNAPSHOT_DATE)
            .from(HOLDING_DAILY_SNAPSHOTS)
            .orderBy(HOLDING_DAILY_SNAPSHOTS.SNAPSHOT_DATE)
            .fetch { record -> record.value1()!! }

    private fun otherTableRowCounts(): Map<String, Int> =
        dsl.fetch(
            """
            SELECT table_schema || '.' || table_name FROM information_schema.tables
            WHERE table_type = 'BASE TABLE' AND table_schema IN ('finances', 'system')
              AND table_name NOT IN ('wallet_daily_snapshots', 'holding_daily_snapshots')
            """.trimIndent()
        )
            .map { record -> record.get(0, String::class.java)!! }
            .associateWith { tableName -> dsl.fetchCount(DSL.table(tableName)) }
}
