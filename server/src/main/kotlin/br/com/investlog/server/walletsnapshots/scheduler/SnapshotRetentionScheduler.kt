package br.com.investlog.server.walletsnapshots.scheduler

import br.com.investlog.server.shared.utils.SAO_PAULO_ZONE_ID
import br.com.investlog.server.shared.utils.SAO_PAULO
import br.com.investlog.server.configurations.services.ConfigurationService
import br.com.investlog.server.shared.security.DemoModeGuard
import br.com.investlog.server.walletsnapshots.services.WalletSnapshotService
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.LocalDate

private val logger = KotlinLogging.logger {}

@Component
class SnapshotRetentionScheduler(
    private val walletSnapshotService: WalletSnapshotService,
    private val configurationService: ConfigurationService,
    private val demoModeGuard: DemoModeGuard,
    private val clock: Clock,
) {

    @Scheduled(cron = "0 0 3 1 * *", zone = SAO_PAULO_ZONE_ID)
    fun deleteExpiredSnapshots() {

        if (demoModeGuard.isDemoMode()) {
            logger.info { "Snapshot retention skipped: demo mode" }
            return
        }

        try {
            val today = LocalDate.now(clock.withZone(SAO_PAULO))
            val cutoff = configurationService.snapshotRetention().cutoffOn(today)

            if (cutoff == null) {
                logger.info { "Snapshot retention skipped: the daily history is kept forever" }
                return
            }

            walletSnapshotService.deleteSnapshotsBefore(cutoff)
        } catch (exception: Exception) {
            logger.error(exception) { "Snapshot retention failed, next scheduled run will retry" }
        }
    }
}
