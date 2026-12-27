package br.com.investlog.server.auth.scheduler

import br.com.investlog.server.shared.utils.SAO_PAULO_ZONE_ID
import br.com.investlog.server.auth.services.ExpiredAuthDataService
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

private val logger = KotlinLogging.logger {}

@Component
class ExpiredAuthDataScheduler(private val expiredAuthDataService: ExpiredAuthDataService) {

    @Scheduled(cron = "0 30 3 * * *", zone = SAO_PAULO_ZONE_ID)
    fun deleteExpired() {
        try {
            expiredAuthDataService.deleteExpired()
        } catch (exception: Exception) {
            logger.error(exception) { "Expired sign-in data cleanup failed, next scheduled run will retry" }
        }
    }
}
