package br.com.investlog.server.strategygoals

import br.com.investlog.server.jooq.finances.tables.references.STRATEGIES
import br.com.investlog.server.jooq.finances.tables.references.STRATEGY_DAILY_SNAPSHOTS
import br.com.investlog.server.jooq.finances.tables.references.WALLET_DAILY_SNAPSHOTS
import br.com.investlog.server.walletsnapshots.scheduler.WalletSnapshotScheduler
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import kotlin.test.Test
import kotlin.test.assertEquals

class StrategySnapshotSchedulerTest : StrategySnapshotTestSupport() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    @Autowired
    lateinit var walletSnapshotScheduler: WalletSnapshotScheduler

    @Test
    fun `nothing is recorded while the daily snapshot is off`() {
        setSnapshotEnabled(false)
        portfolio.strategy()

        walletSnapshotScheduler.captureSnapshots()

        assertEquals(0, dsl.fetchCount(STRATEGY_DAILY_SNAPSHOTS))
    }

    @Test
    fun `a nightly run records every strategy but the default one`() {
        setSnapshotEnabled(true)
        val strategy = portfolio.strategy()
        portfolio.stock(portfolio.wallet(), null, quantity = "100", price = "20")

        walletSnapshotScheduler.captureSnapshots()

        val recorded = dsl.select(STRATEGIES.ID)
            .from(STRATEGY_DAILY_SNAPSHOTS)
            .join(STRATEGIES).on(STRATEGIES.ID.eq(STRATEGY_DAILY_SNAPSHOTS.STRATEGY_ID))
            .fetch { record -> record.value1() }
        assertEquals(listOf<Long?>(strategy.id), recorded)
    }

    @Test
    fun `a strategy capture that fails keeps the wallet snapshots`() {
        setSnapshotEnabled(true)
        portfolio.stock(portfolio.wallet(), portfolio.strategy(), quantity = "100", price = "20")
        dsl.execute("ALTER TABLE finances.strategy_daily_snapshots ADD CONSTRAINT refuse_every_row CHECK (value < 0) NOT VALID")

        try {
            walletSnapshotScheduler.captureSnapshots()
        } finally {
            dsl.execute("ALTER TABLE finances.strategy_daily_snapshots DROP CONSTRAINT refuse_every_row")
        }

        assertEquals(1, dsl.fetchCount(WALLET_DAILY_SNAPSHOTS))
        assertEquals(0, dsl.fetchCount(STRATEGY_DAILY_SNAPSHOTS))
    }

    private fun setSnapshotEnabled(enabled: Boolean) {
        restTestClient.patch()
            .uri("/private/v1/configurations/wallet_snapshot_enabled")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"value":"$enabled"}""")
            .exchange()
            .expectStatus().isOk()
    }
}
