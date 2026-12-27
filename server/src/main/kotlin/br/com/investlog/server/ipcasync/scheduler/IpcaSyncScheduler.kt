package br.com.investlog.server.ipcasync.scheduler

import br.com.investlog.server.shared.utils.SAO_PAULO_ZONE_ID
import br.com.investlog.server.configurations.ConfigurationKey
import br.com.investlog.server.configurations.services.ConfigurationService
import br.com.investlog.server.ipcasync.services.IpcaSyncService
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

private val logger = KotlinLogging.logger {}

@Component
class IpcaSyncScheduler(
    private val ipcaSyncService: IpcaSyncService,
    private val configurationService: ConfigurationService,
) {

    @Scheduled(cron = "0 30 7 * * *", zone = SAO_PAULO_ZONE_ID)
    fun syncSeries() {

        if (!configurationService.isEnabled(ConfigurationKey.IPCA_SYNC_ENABLED)) {
            logger.info { "IPCA sync skipped: disabled via configuration" }
            return
        }

        try {
            ipcaSyncService.syncSeries()
        } catch (exception: Exception) {
            logger.error(exception) { "IPCA sync run failed, next scheduled run will retry" }
        }
    }
}
