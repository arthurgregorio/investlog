package br.com.investlog.server.overview

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.jooq.finances.tables.references.WALLETS
import br.com.investlog.server.jooq.finances.tables.references.WALLET_DAILY_SNAPSHOTS
import br.com.investlog.server.overview.rest.payloads.MonthSummaryResponse
import br.com.investlog.server.overview.rest.payloads.SeriesPointResponse
import br.com.investlog.server.stockholdings.rest.payloads.StockHoldingResponse
import br.com.investlog.server.typelists.rest.payloads.TypeResponse
import br.com.investlog.server.wallets.rest.payloads.WalletResponse
import org.jooq.DSLContext
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class OverviewSnapshotGapTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    @Autowired
    lateinit var dsl: DSLContext

    private val currentMonth: YearMonth = YearMonth.from(LocalDate.now(ZoneId.of("America/Sao_Paulo")))
    private val gapMonth: YearMonth = currentMonth.minusMonths(3)

    @BeforeAll
    fun setup() {
        val typeId = restTestClient.post()
            .uri("/private/v1/holding-types")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Gap Type","kinds":["STOCKS"]}""")
            .exchange()
            .returnResult<TypeResponse>()
            .responseBody!!
            .id
        val longAgoWalletId = createWallet("Gap Long Ago")
        val currentOnlyWalletId = createWallet("Gap Current Only")

        restTestClient.post()
            .uri("/private/v1/wallets/$longAgoWalletId/stock-holdings")
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """{"typeId":"$typeId","ticker":"GAPS3","currentPrice":50,
                   "lot":{"lotDate":"${gapMonth.atDay(1)}","quantity":10,"price":45}}"""
            )
            .exchange()
            .expectStatus().isCreated()
            .returnResult<StockHoldingResponse>()

        recordSnapshot(longAgoWalletId, gapMonth.atDay(5), gain = "70")
        recordSnapshot(longAgoWalletId, gapMonth.atDay(20), gain = "100")
        recordSnapshot(currentOnlyWalletId, currentMonth.atDay(1), gain = "10")
        recordSnapshot(currentOnlyWalletId, currentMonth.atDay(2), gain = "30")
    }

    @Test
    fun `the month's change uses the last snapshot before the gap and the first one of a wallet new this month`() {
        val month = restTestClient.get()
            .uri("/private/v1/overview/month")
            .exchange()
            .expectStatus().isOk()
            .returnResult<MonthSummaryResponse>()
            .responseBody!!

        assertEquals(0, BigDecimal("-60").compareTo(month.currentResultChange))
    }

    @Test
    fun `the series takes each month's last snapshot and leaves the months of the gap without one`() {
        val series = restTestClient.get()
            .uri("/private/v1/overview/series")
            .exchange()
            .expectStatus().isOk()
            .returnResult<List<SeriesPointResponse>>()
            .responseBody!!
            .associateBy { point -> point.month }

        val snapshotPoint = series.getValue(gapMonth.toString())
        assertTrue(snapshotPoint.marketValued)
        assertEquals(0, BigDecimal("100").compareTo(snapshotPoint.result))

        val emptyPoint = series.getValue(gapMonth.plusMonths(1).toString())
        assertFalse(emptyPoint.marketValued)
        assertEquals(0, BigDecimal.ZERO.compareTo(emptyPoint.result))
    }

    private fun createWallet(name: String): UUID = restTestClient.post()
        .uri("/private/v1/wallets")
        .contentType(MediaType.APPLICATION_JSON)
        .body("""{"name":"$name","kind":"STOCKS","currency":"BRL"}""")
        .exchange()
        .returnResult<WalletResponse>()
        .responseBody!!
        .id

    private fun recordSnapshot(walletExternalId: UUID, date: LocalDate, gain: String) {
        val walletId = dsl.select(WALLETS.ID).from(WALLETS).where(WALLETS.EXTERNAL_ID.eq(walletExternalId)).fetchSingle().value1()!!
        dsl.insertInto(WALLET_DAILY_SNAPSHOTS)
            .set(WALLET_DAILY_SNAPSHOTS.WALLET_ID, walletId)
            .set(WALLET_DAILY_SNAPSHOTS.SNAPSHOT_DATE, date)
            .set(WALLET_DAILY_SNAPSHOTS.CURRENT_VALUE, BigDecimal.ZERO)
            .set(WALLET_DAILY_SNAPSHOTS.TOTAL_INVESTED, BigDecimal.ZERO)
            .set(WALLET_DAILY_SNAPSHOTS.GAIN, BigDecimal(gain))
            .set(WALLET_DAILY_SNAPSHOTS.GAIN_PCT, BigDecimal.ZERO)
            .execute()
    }
}
