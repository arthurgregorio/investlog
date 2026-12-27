package br.com.investlog.server.walletsnapshots.scheduler

import br.com.investlog.server.configurations.services.ConfigurationService
import br.com.investlog.server.shared.security.DemoModeGuard
import br.com.investlog.server.walletsnapshots.services.WalletSnapshotService
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

private val logger = KotlinLogging.logger {}

@Component
class SnapshotRetentionScheduler(
    private val walletSnapshotService: WalletSnapshotService,
    private val configurationService: ConfigurationService,
    private val demoModeGuard: DemoModeGuard,
    private val clock: Clock,
) {

    @Scheduled(cron = "0 0 3 1 * *", zone = SCHEDULING_ZONE)
    fun deleteExpiredSnapshots() {

        if (demoModeGuard.isDemoMode()) {
            logger.info { "Snapshot retention skipped: demo mode" }
            return
        }

        try {
            val today = LocalDate.now(clock.withZone(ZoneId.of(SCHEDULING_ZONE)))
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

    companion object {
        private const val SCHEDULING_ZONE = "America/Sao_Paulo"
    }
}
